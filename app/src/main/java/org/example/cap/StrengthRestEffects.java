package org.example.cap;

import android.app.*;
import androidx.core.app.NotificationCompat;
import android.content.*;
import android.net.Uri;
import android.os.*;
import org.example.cap.strength.data.StrengthStore;
import org.example.cap.strength.data.StrengthStore.*;
import org.example.cap.strength.domain.Measures.Set;

public final class StrengthRestEffects extends BroadcastReceiver {
    private static final String ALARM="org.example.cap.strength.REST_END";
    private static final String ACTION="org.example.cap.strength.REST_ACTION";
    static final String CHANGED="org.example.cap.strength.REST_CHANGED";
    static final int LIVE=20272;
    static final String VERSION="org.example.cap.workout_version";
    static final String ACTIVE="lift_active";
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("cap2027_local",0);}

    @Override public void onReceive(Context context,Intent intent){
        PendingResult result=goAsync();
        Context app=context.getApplicationContext();
        StrengthStore.IO.execute(()->{
            try{
                StrengthBackup.recover(app);
                if(ACTION.equals(intent.getAction()))handle(app,intent);
                else reconcile(app);
            }catch(RuntimeException failure){android.util.Log.w("2027","Workout notification",failure);}
            finally{result.finish();}
        });
    }

    private static void handle(Context c,Intent intent){
        StrengthStore store=StrengthStore.get(c);
        String id=intent.getStringExtra(StrengthActivity.SESSION);
        if(id==null||!id.equals(store.active()))return;
        Rest rest=store.rest(id);
        long revision=intent.getLongExtra("revision",-1);
        if(revision!=(rest==null?0:rest.revision()))return;
        String cmd=intent.getStringExtra("command");
        if("done".equals(cmd)){
            Workout w=store.workout(id);
            if(w.revision()!=intent.getLongExtra("work",-1)||resting(rest))return;
            WorkoutFlow.Step step=WorkoutFlow.next(w.items(),null);
            if(step==null||!step.line().id().equals(intent.getStringExtra("line")))return;
            Set values=step.planned(store,id);
            if(!values.complete(step.item().exercise().profile())||!values.toString().equals(intent.getStringExtra("values")))return;
            if(store.saveSet(id,step.item().id(),step.line().id(),step.line().kind(),values,true,false,
                    intent.getDataString(),"ACTIVE")){
                deliverAfterCommit(c);
                c.sendBroadcast(new Intent(CHANGED).setPackage(c.getPackageName()).putExtra("series",true));
            }
        }else if(resting(rest))command(c,id,revision,cmd,"adjust".equals(cmd)?30:0);
    }
    static long duration(Context c,Rest r){
        SharedPreferences p=prefs(c);
        return p.getLong("lift_rev",-1)==r.revision()?p.getLong("lift_total",r.remaining()):r.remaining();
    }
    static void command(Context c,String id,long revision,String cmd,int seconds){
        StrengthStore store=StrengthStore.get(c);
        Rest prior=store.rest(id);
        if(prior!=null&&"RUNNING".equals(prior.mode())&&store.remaining(prior)==0){reconcile(c);return;}
        Rest next=store.commandRest(id,revision,cmd,seconds);
        if(next!=null&&prior!=null&&revision==prior.revision()&&next.revision()!=revision&&resting(next)&&!"start".equals(cmd)){
            long total=duration(c,prior)+("adjust".equals(cmd)?seconds*1000L:0);
            prefs(c).edit().putLong("lift_rev",next.revision()).putLong("lift_total",Math.max(total,next.remaining())).apply();
        }
        deliverAfterCommit(c);
    }
    private static boolean resting(Rest r){
        return r!=null&&("RUNNING".equals(r.mode())||"PAUSED".equals(r.mode()));
    }
    static void reconcile(Context c){
        StrengthStore store=StrengthStore.get(c);
        String id=store.active();
        Rest r=id==null?null:store.rest(id);
        if(r!=null&&"RUNNING".equals(r.mode())&&store.remaining(r)==0)
            {
                Rest done=store.commandRest(id,r.revision(),"finish",0);
                if(done!=null&&System.currentTimeMillis()-r.wallEnd()>30000)store.acknowledge(done);
            }
        deliver(c);
    }
    static void deliver(Context c){
        StrengthStore store=StrengthStore.get(c);
        String id=store.active();
        boolean changed=false;
        for(Rest r:store.pendingRest()){
            if(r==null)continue;
            store.acknowledge(r);
            changed=true;
            if(r.session().equals(id)&&"DONE".equals(r.mode())&&Math.abs(System.currentTimeMillis()-r.wallEnd())<30000)
                RestSignature.play(c);
        }
        if(id==null){cancelAll(c);return;}
        Rest r=store.rest(id);
        schedule(c,store,r);
        refresh(c);
        if(changed)c.sendBroadcast(new Intent(CHANGED).setPackage(c.getPackageName()));
    }
    static void deliverAfterCommit(Context c){
        try{deliver(c);}catch(RuntimeException e){android.util.Log.w("2027","Notification",e);}
    }
    static void clear(Context c,String session){
        if(StrengthStore.get(c).active()==null)cancelAll(c);
    }
    static void cancelAll(Context c){
        WorkoutService.stop(c);
        if(prefs(c).contains(ACTIVE)){prefs(c).edit().remove(ACTIVE).apply();GoalsWidget.updateAll(c);}
        c.getSystemService(AlarmManager.class).cancel(alarm(c));
        NotificationManager m=c.getSystemService(NotificationManager.class);
        m.cancel(20271);m.cancel(LIVE);
    }
    static boolean exact(Context c){return Build.VERSION.SDK_INT<31||c.getSystemService(AlarmManager.class).canScheduleExactAlarms();}
    private static PendingIntent alarm(Context c){
        return PendingIntent.getBroadcast(c,0,new Intent(c,StrengthRestEffects.class).setAction(ALARM),
            PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private static void schedule(Context c,StrengthStore store,Rest r){
        AlarmManager alarms=c.getSystemService(AlarmManager.class);
        PendingIntent target=alarm(c);
        if(r==null||!"RUNNING".equals(r.mode())){alarms.cancel(target);return;}
        long due=SystemClock.elapsedRealtime()+store.remaining(r);
        if(exact(c))try{alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,due,target);return;}
        catch(SecurityException ignored){}
        alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,due,target);
    }
    private static NotificationCompat.Action action(Context c,Workout w,Rest r,String cmd,String title,WorkoutFlow.Step step,Set values){
        long revision=r==null?0:r.revision();
        Uri data=new Uri.Builder().scheme("capstrength").authority("workout").appendPath(w.id())
            .appendPath(String.valueOf(w.revision())).appendPath(String.valueOf(revision)).appendPath(cmd)
            .appendPath(step==null?"rest":step.line().id()).build();
        Intent target=new Intent(c,StrengthRestEffects.class).setAction(ACTION).setData(data)
            .putExtra(StrengthActivity.SESSION,w.id()).putExtra("revision",revision).putExtra("work",w.revision())
            .putExtra("command",cmd);
        if(step!=null)target.putExtra("line",step.line().id()).putExtra("values",values.toString());
        PendingIntent pi=PendingIntent.getBroadcast(c,0,target,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new NotificationCompat.Action.Builder(0,title,pi).setAuthenticationRequired(false).build();
    }
    static void refresh(Context c){
        StrengthStore store=StrengthStore.get(c);
        String id=store.active();
        if(id==null){cancelAll(c);return;}
        Rest r=store.rest(id);
        Workout w=store.workout(id);
        if(!id.equals(prefs(c).getString(ACTIVE,""))){prefs(c).edit().putString(ACTIVE,id).apply();GoalsWidget.updateAll(c);}
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        String channel="cap2027.workout.live";
        NotificationChannel live=new NotificationChannel(channel,Lang.s(R.string.msg_workout_in_progress),NotificationManager.IMPORTANCE_LOW);
        live.setSound(null,null);live.enableVibration(false);manager.createNotificationChannel(live);
        Intent open=new Intent(c,StrengthActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .setData(Uri.parse("capstrength://session/"+id)).putExtra(StrengthActivity.SESSION,id);
        PendingIntent content=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        NotificationCompat.Builder b=new NotificationCompat.Builder(c,channel).setSmallIcon(R.drawable.ic_lift)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(content).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_STOPWATCH);
        if(Build.VERSION.SDK_INT>=36&&manager.canPostPromotedNotifications())b.setRequestPromotedOngoing(true);
        WorkoutFlow.Step next=WorkoutFlow.next(w.items(),null);
        boolean running=r!=null && "RUNNING".equals(r.mode());
        if(resting(r)){
            if(next!=null)b.setContentText(Lang.s(R.string.up_next)+next.title());
            b.addAction(action(c,w,r,"skip",Lang.s(R.string.msg_skip),null,null));
            b.addAction(action(c,w,r,running?"pause":"resume",running?Lang.s(R.string.msg_pause):Lang.s(R.string.msg_resume),null,null));
            b.addAction(action(c,w,r,"adjust",Lang.s(R.string.msg_30s),null,null));
        }else if(next!=null){
            Set values=next.planned(store,id);
            b.setSubText(w.name()).setContentTitle(next.title());
            if(Build.VERSION.SDK_INT>=36)b.setShortCriticalText((next.index()+1)+"/"+next.item().series().size());
            if(values.complete(next.item().exercise().profile())){
                b.setContentText(WorkoutFlow.describe(values,"1".equals(store.preference("pounds","0"))));
                b.addAction(action(c,w,r,"done",Lang.s(R.string.msg_done),next,values));
            }else b.setContentText(Lang.s(R.string.msg_enter_set_details)).addAction(new NotificationCompat.Action.Builder(0,Lang.s(R.string.msg_enter),content).build());
        }else{
            boolean empty=w.items().stream().allMatch(item->item.series().isEmpty());
            b.setContentTitle(empty?w.name():Lang.s(R.string.msg_workout_complete)).setContentText(empty?Lang.s(R.string.msg_add_exercise):w.name())
                .addAction(new NotificationCompat.Action.Builder(0,empty?Lang.s(R.string.msg_open):Lang.s(R.string.msg_finish),content).build());
        }
        b.getExtras().putString(VERSION,Lang.locale().getLanguage()+":"+w.id()+":"+w.revision()+":"+(r==null?0:r.revision()));
        if(resting(r)){
            long left=store.remaining(r);
            long deadline=SystemClock.elapsedRealtime()+left;
            renderRest(c,b,running,deadline,left,duration(c,r));
        }else publish(c,b,0,null);
    }

    // Only the serialized store executor touches this builder. Reuse the actions and
    // session snapshot until a command, screen transition or workout edit replaces it.
    private static void renderRest(Context c,NotificationCompat.Builder b,boolean running,
                                   long deadline,long frozen,long total){
        long left=running?Math.max(0,deadline-SystemClock.elapsedRealtime()):frozen;
        if(running && left==0){reconcile(c);return;}
        boolean nativeClock=running && !WorkoutService.canTick(c);
        String time=RestDisplay.clock(left);
        if(nativeClock){
            b.setContentTitle(Lang.s(R.string.msg_rest_recuperation)).setWhen(System.currentTimeMillis()+left)
                .setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true);
        }else{
            // One UI uses the title in both lock-screen layouts. Avoid a second clock.
            b.setContentTitle(running?time:time+" Ⅱ");
        }
        int progress=(int)(RestDisplay.MAX*RestDisplay.elapsed(left,total));
        if(Build.VERSION.SDK_INT>=36){
            b.setShortCriticalText(nativeClock?null:time);
            b.setStyle(new NotificationCompat.ProgressStyle()
                .setProgressSegments(java.util.Collections.singletonList(new NotificationCompat.ProgressStyle.Segment(RestDisplay.MAX)))
                .setProgress(progress));
        }else b.setProgress(RestDisplay.MAX,progress,false);
        Runnable tick=running && !nativeClock?()->renderRest(c,b,true,deadline,0,total):null;
        publish(c,b,running?deadline:0,tick);
    }

    private static void publish(Context c,NotificationCompat.Builder b,long deadline,Runnable tick){
        Notification candidate=b.build();
        if(Build.VERSION.SDK_INT>=36&&!candidate.hasPromotableCharacteristics()){
            // Keep the same actions even on builds without promotion support.
            candidate=b.setRequestPromotedOngoing(false).build();
        }
        WorkoutService.publish(c,candidate,deadline,tick);
    }
}
