package org.example.cap;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import org.json.*;

/** Shared alarm, recovery job and local diagnostic journal. */
public final class ReminderAlarms extends JobService {
    static final String FIRE="org.example.cap.REMIND", BACKUP=FIRE+".BACKUP";
    static final String CHANNEL="cap2027.activities";
    private static final int RECOVERY=202704;
    static SharedPreferences log(Context c){return c.getSharedPreferences("reminder_delivery",0);}
    static boolean exact(Context c){
        return Build.VERSION.SDK_INT<31 || c.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }
    static void event(Context c,String label){
        SharedPreferences p=log(c);
        try{
            JSONArray a=new JSONArray(p.getString("events","[]"));
            while(a.length()>=20)a.remove(0);
            a.put(new JSONObject().put("time",System.currentTimeMillis()).put("label",label));
            p.edit().putString("events",a.toString()).apply();
        }catch(JSONException e){p.edit().remove("events").apply();}
    }
    static void error(Context c,String label,Exception e){
        String message=label+" · "+e.getClass().getSimpleName();
        log(c).edit().putString("errorText",message).putLong("errorTime",System.currentTimeMillis()).apply();
        event(c,message);android.util.Log.w("Cap2027",label,e);
    }
    static void recovery(Context c){
        JobScheduler jobs=c.getSystemService(JobScheduler.class);
        try{
            if(jobs.getPendingJob(RECOVERY)==null && jobs.schedule(new JobInfo.Builder(RECOVERY,
                new ComponentName(c,ReminderAlarms.class)).setMinimumLatency(5*60000L)
                .setOverrideDeadline(30*60000L).setPersisted(true).build())!=JobScheduler.RESULT_SUCCESS)
                throw new IllegalStateException(Lang.s(R.string.msg_scheduling_denied));
        }catch(RuntimeException e){error(c,Lang.s(R.string.msg_can_t_resume),e);}
    }
    @Override public boolean onStartJob(JobParameters p){return retry(p);}
    private boolean retry(JobParameters p){
        // Finish asynchronously so JobScheduler can apply backoff on another failure.
        new android.os.Handler(getMainLooper()).post(()->jobFinished(p,!ReminderReceiver.schedule(this)));
        return true;
    }
    @Override public boolean onStopJob(JobParameters p){return true;}

    private static PendingIntent alarm(Context c,boolean backup){
        return PendingIntent.getBroadcast(c,backup?13:11,new Intent(c,ReminderReceiver.class)
                .setAction(backup?BACKUP:FIRE),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static void plan(Context c,long next,String title){
        AlarmManager m=c.getSystemService(AlarmManager.class);
        PendingIntent primary=alarm(c,false),backup=alarm(c,true);
        String mode=Lang.s(R.string.msg_none);
        if(next==Long.MAX_VALUE){
            m.cancel(primary);m.cancel(backup);
        }else{
            boolean precise=false;
            if(exact(c))try{
                m.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,primary);
                precise=true;
            }catch(RuntimeException e){error(c,Lang.s(R.string.msg_exact_alarm_unavailable),e);}
            if(precise){
                mode=Lang.s(R.string.msg_exact);
                // Android removes exact alarms on revocation. An independent inexact
                // PendingIntent survives it even when the app is no longer running.
                try{m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next+15*60000L,backup);}
                catch(RuntimeException e){error(c,Lang.s(R.string.msg_fallback_alarm_unavailable),e);recovery(c);}
            }else{
                m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,primary);
                m.cancel(backup);mode=Lang.s(R.string.msg_approximate);
            }
        }
        SharedPreferences p=log(c);
        if(next!=p.getLong("planned",Long.MAX_VALUE)||!mode.equals(p.getString("mode",Lang.s(R.string.msg_none))))
            event(c,next==Long.MAX_VALUE?Lang.s(R.string.msg_no_reminders_scheduled):(Lang.s(R.string.msg_scheduled)+" ")+title+" · "+mode);
        p.edit().putLong("planned",next).putString("nextTitle",title).putString("mode",mode).apply();
    }

    static String diagnostics(Context c){
        synchronized(MainActivity.STORE_LOCK){
            NotificationManager m=c.getSystemService(NotificationManager.class);
            NotificationChannel ch=m.getNotificationChannel(CHANNEL);
            SharedPreferences p=log(c);
            long next=p.getLong("planned",Long.MAX_VALUE);
            try{return new JSONObject().put("permission",Build.VERSION.SDK_INT<33 ||
                        c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED)
                    .put("appEnabled",m.areNotificationsEnabled()).put("exact",exact(c))
                    .put("exempt",c.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName()))
                    .put("powerSave",c.getSystemService(PowerManager.class).isPowerSaveMode())
                    .put("importance",ch==null?-1:ch.getImportance()).put("next",next==Long.MAX_VALUE?0:next)
                    .put("nextTitle",p.getString("nextTitle","")).put("mode",p.getString("mode",""))
                    .put("trigger",p.getLong("trigger",0)).put("sent",p.getLong("sent",0))
                    .put("error",p.getString("errorText","")).put("errorTime",p.getLong("errorTime",0))
                    .put("events",new JSONArray(p.getString("events","[]"))).toString();
            }catch(JSONException e){return "{}";}
        }
    }

    static Intent settings(Context c,String page){
        android.net.Uri pkg=android.net.Uri.parse("package:"+c.getPackageName());
        switch(page){
            case "exact":if(Build.VERSION.SDK_INT>=31)return new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,pkg);break;
            case "channel":return new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE,c.getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,CHANNEL);
            case "notifications":return new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,c.getPackageName());
            case "battery":return new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
        }
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,pkg);
    }
}
