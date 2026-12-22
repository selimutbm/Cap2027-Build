package org.example.cap;

import android.net.Uri;
import android.app.*;
import android.content.*;


import org.json.*;
import java.time.*;
import java.util.*;

/** Reconciles local calendar rules and their outstanding actions under the journal lock. */
public final class ReminderReceiver extends BroadcastReceiver {
    static final String DEST="cap2027.reminder";
    private static final String DONE="org.example.cap.DONE", LATER="org.example.cap.LATER";
    private static final String ACTIVE="notification_tickets", SNOOZES="notification_snoozes";
    private static final int TEST_ID=2028;
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("cap2027_local",0);}
    static boolean enabled(Context c){
        NotificationManager m=c.getSystemService(NotificationManager.class);
        NotificationChannel ch=m.getNotificationChannel(ReminderAlarms.CHANNEL);
        return m.areNotificationsEnabled() && (ch==null || ch.getImportance()!=NotificationManager.IMPORTANCE_NONE);
    }
    static void channel(Context c){
        NotificationManager m=c.getSystemService(NotificationManager.class);
        if(m.getNotificationChannel(ReminderAlarms.CHANNEL)!=null)return;
        NotificationChannel ch=new NotificationChannel(ReminderAlarms.CHANNEL,Lang.s(R.string.msg_activity_reminders),NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription(Lang.s(R.string.msg_reading_workouts_and_personal_goals));m.createNotificationChannel(ch);
    }
    static boolean schedule(Context c){return reconcile(c,null);}
    @Override public void onReceive(Context c,Intent intent){reconcile(c,intent);}
    private static boolean reconcile(Context c,Intent intent){
        synchronized(MainActivity.STORE_LOCK){
            try{
                channel(c);
                String act=intent==null?"":intent.getAction();
                if(ReminderAlarms.FIRE.equals(act)||ReminderAlarms.BACKUP.equals(act)){
                    ReminderAlarms.log(c).edit().putLong("trigger",System.currentTimeMillis()).apply();
                    ReminderAlarms.event(c,Lang.s(R.string.msg_triggered));
                }else if(act!=null&&intent!=null&&!DONE.equals(act)&&!LATER.equals(act)){
                    if(Intent.ACTION_TIME_CHANGED.equals(act))prefs(c).edit().remove("rem_drain").remove("rem_last_alert").apply();
                    ReminderAlarms.event(c,(Lang.s(R.string.msg_rescheduled)+" ")+act.substring(act.lastIndexOf('.')+1));
                }
                Engine engine=new Engine(c);
                if(DONE.equals(act)||LATER.equals(act))engine.consume(intent);
                engine.run();return true;
            }catch(RuntimeException|JSONException e){
                ReminderAlarms.error(c,Lang.s(R.string.msg_resuming_schedule),e);
                ReminderAlarms.log(c).edit().remove("planned").remove("nextTitle").apply();
                ReminderAlarms.recovery(c);return false;
            }
        }
    }
    static String test(Context c,boolean delayed){
        synchronized(MainActivity.STORE_LOCK){
            channel(c);
            if(!enabled(c))return Lang.s(R.string.msg_enable_notifications_and_their_channel);
            try{
                if(delayed){
                    prefs(c).edit().putLong("reminder_test_due",System.currentTimeMillis()+60000).commit();
                    return schedule(c)?Lang.s(R.string.msg_test_scheduled_in_60s):Lang.s(R.string.msg_scheduling_needs_to_resume);
                }
                sendTest(c);return Lang.s(R.string.msg_test_notification_sent);
            }catch(RuntimeException e){ReminderAlarms.error(c,Lang.s(R.string.msg_test_unavailable),e);return Lang.s(R.string.msg_test_unavailable_test_indisponibl);}
        }
    }
    private static void sendTest(Context c){
        c.getSystemService(NotificationManager.class).notify(TEST_ID,new Notification.Builder(c,ReminderAlarms.CHANNEL)
            .setSmallIcon(R.drawable.ic_reminder).setColor(0xff63783c).setContentTitle(Lang.s(R.string.msg_2027_reminder_test))
            .setContentText(Lang.s(R.string.msg_notifications_are_on)).setAutoCancel(true).setTimeoutAfter(3600000).build());
        sent(c,Lang.s(R.string.msg_test_sent));
    }
    private static void sent(Context c,String label){
        ReminderAlarms.log(c).edit().putLong("sent",System.currentTimeMillis()).apply();ReminderAlarms.event(c,label);
    }
    private static PendingIntent action(Context c,String action,String token){
        Intent intent=new Intent(c,ReminderReceiver.class).setAction(action)
            .setData(new Uri.Builder().scheme("cap2027").authority("reminder").appendPath(token).build());
        return PendingIntent.getBroadcast(c,0,intent,PendingIntent.FLAG_IMMUTABLE);
    }
    // Package replacement can run before the first WebView migration.
    private static boolean retired(JSONObject rule){
        String key=rule.optString("target");
        return "habit/legacyItem".equals(key)||"goal/legacyItem".equals(key);
    }
    private static String displayTitle(JSONObject r){
        return Lang.predefined(r.optString("target"),r.optString("title"));
    }
    private static JSONObject rule(JSONObject state,String id){
        JSONArray rules=state.optJSONArray("reminders");
        if(rules!=null)for(int i=0;i<rules.length();i++){
            JSONObject r=rules.optJSONObject(i);
            if(r!=null&&id.equals(r.optString("id"))&&r.optBoolean("enabled"))return r;
        }
        return null;
    }
    static void stateChanged(Context c,String original,String updated) throws JSONException {
        JSONObject before=new JSONObject(original.isEmpty()?"{}":original),after=new JSONObject(updated);
        String[] fields={"reminders","habitDaily","reminderActivityDates","reminderGoalStatus"};
        boolean changed=false;
        for(String field:fields)if(!before.optString(field).equals(after.optString(field)))changed=true;
        if(!changed)return;
        // A newly enabled or rescheduled rule starts now. Older occurrences belong to its old schedule.
        JSONArray rows=after.optJSONArray("reminders");
        SharedPreferences.Editor edit=prefs(c).edit();
        if(rows!=null&&!before.optString("reminders").equals(after.optString("reminders")))
            for(int i=0;i<rows.length();i++){
                JSONObject r=rows.optJSONObject(i);if(r==null||retired(r)||!r.optBoolean("enabled"))continue;
                String id=r.optString("id");JSONObject old=rule(before,id);
                boolean rescheduled=old==null;
                for(String f:new String[]{"target","time","days","weeks","anchor"})
                    if(old!=null&&!old.optString(f).equals(r.optString(f)))rescheduled=true;
                if(rescheduled)edit.putLong("rem_since_"+id,System.currentTimeMillis()/60000*60000)
                    .putString("rem_day_"+id,"");
            }
        edit.apply();schedule(c);
    }

    private static final class Occurrence {
        final JSONObject row;final long due;final boolean snoozed;
        Occurrence(JSONObject row,long due,boolean snoozed){this.row=row;this.due=due;this.snoozed=snoozed;}
    }
    private static final class Engine {
        final Context c;final SharedPreferences store,history;final NotificationManager manager;
        final ZonedDateTime now=ZonedDateTime.now();
        final LocalDate today=now.toLocalDate();
        final long millis=now.toInstant().toEpochMilli();
        final JSONObject state,active,snoozes;
        final List<Occurrence> due=new ArrayList<>();
        long next=Long.MAX_VALUE;String nextTitle="";
        Engine(Context context)throws JSONException{
            c=context;store=prefs(c);history=ReminderAlarms.log(c);manager=c.getSystemService(NotificationManager.class);
            state=new JSONObject(store.getString("state","{}"));
            active=new JSONObject(store.getString(ACTIVE,"{}"));snoozes=new JSONObject(store.getString(SNOOZES,"{}"));
            if(store.contains("notification_ticket")){
                JSONObject old=new JSONObject(store.getString("notification_ticket","{}"));
                if(old.has("token"))active.put(old.getString("id"),old.put("nid",2027));
                store.edit().putString(ACTIVE,active.toString()).remove("notification_ticket").commit();
            }
        }
        void plan(long at,String title){if(at<next){next=at;nextTitle=title;}}
        boolean current(JSONObject ticket){
            if(ticket==null)return false;
            LocalDate original;
            try{original=LocalDate.parse(ticket.optString("date"));}catch(DateTimeException e){return false;}
            boolean carried=ticket.has("due")&&original.equals(today.minusDays(1))&&
                Instant.ofEpochMilli(ticket.optLong("due")).atZone(now.getZone()).toLocalDate().equals(today);
            if(!original.equals(today)&&!carried)return false;
            JSONObject r=rule(state,ticket.optString("id"));
            return r!=null && !retired(r) && r.toString().equals(ticket.optString("rule")) && !completed(state,r.optString("target"),original) && !completed(state,r.optString("target"),today);
        }
        void consume(Intent intent)throws JSONException{
            String token=intent.getData()==null?null:intent.getData().getLastPathSegment();
            if(token==null)return;
            for(Iterator<String> it=active.keys();it.hasNext();){
                String id=it.next();JSONObject t=active.optJSONObject(id);
                if(t==null||!token.equals(t.optString("token")))continue;
                SharedPreferences.Editor edit=store.edit();
                if(current(t)&&millis<t.optLong("expires")){
                    String target=t.getString("target");
                    if(DONE.equals(intent.getAction())&&target.startsWith("habit/")){
                        JSONObject daily=state.optJSONObject("habitDaily");
                        if(daily==null){daily=new JSONObject();state.put("habitDaily",daily);}
                        String date=t.getString("date");JSONObject day=daily.optJSONObject(date);
                        if(day==null){day=new JSONObject();daily.put(date,day);}
                        day.put(target.substring(6),1);state.put("updatedAt",Instant.now().toString());
                        edit.putString("state",state.toString());
                    }else if(LATER.equals(intent.getAction())){
                        snoozes.put(id,t.put("due",millis+1800000));edit.putString(SNOOZES,snoozes.toString());
                    }
                }
                it.remove();if(!edit.putString(ACTIVE,active.toString()).commit())throw new IllegalStateException(Lang.s(R.string.msg_ticket));
                manager.cancel(t.getInt("nid"));ReminderAlarms.event(c,DONE.equals(intent.getAction())?Lang.s(R.string.msg_action_done):Lang.s(R.string.msg_action_in_30_min));
                if(DONE.equals(intent.getAction()))GoalsWidget.updateAll(c);
                return;
            }
        }
        void run()throws JSONException{
            for(Iterator<String> it=active.keys();it.hasNext();){
                JSONObject t=active.optJSONObject(it.next());
                if(!current(t)||t.optLong("expires")<=millis){
                    if(t!=null)manager.cancel(t.optInt("nid",2027));it.remove();
                }else if(t.optBoolean("posting")&&enabled(c)){
                    if(t.optLong("retryAt")>millis)plan(t.getLong("retryAt"),displayTitle(rule(state,t.getString("id"))));
                    else tryPost(t,false);
                }
            }
            for(Iterator<String> it=snoozes.keys();it.hasNext();){
                String id=it.next();JSONObject t=snoozes.optJSONObject(id);
                if(!current(t)||t.optLong("due")<=0){it.remove();continue;}
                if(!enabled(c))continue;
                JSONObject r=rule(state,id);long at=t.getLong("due");
                if(at<=millis)due.add(new Occurrence(r,at,true));else plan(at,displayTitle(r));
            }
            store.edit().putString(ACTIVE,active.toString()).putString(SNOOZES,snoozes.toString()).apply();
            JSONArray rows=state.optJSONArray("reminders");
            if(enabled(c)&&rows!=null)for(int i=0;i<rows.length();i++){
                JSONObject r=rows.optJSONObject(i);
                if(r==null||retired(r)||!r.optBoolean("enabled"))continue;
                try{collect(r);}catch(RuntimeException|JSONException e){ReminderAlarms.error(c,(Lang.s(R.string.msg_rule_skipped)+" ")+r.optString("title"),e);}
            }
            dispatch();
            long test=store.getLong("reminder_test_due",0);
            if(test>millis)plan(test,Lang.s(R.string.msg_test_in_60s_test_dans_60_s));
            else if(test>0){
                if(enabled(c)&&Instant.ofEpochMilli(test).atZone(now.getZone()).toLocalDate().equals(today))sendTest(c);
                store.edit().remove("reminder_test_due").apply();
            }
            ReminderAlarms.plan(c,next,nextTitle);
        }
        long endOfDay(){return today.plusDays(1).atStartOfDay(now.getZone()).toInstant().toEpochMilli();}
        void collect(JSONObject r)throws JSONException{
            String id=r.getString("id"),title=displayTitle(r),target=r.getString("target");
            JSONObject status=state.optJSONObject("reminderGoalStatus");
            if(target.startsWith("goal/")&&status!=null&&status.optBoolean(target.substring(5)))return;
            int weeks=r.getInt("weeks");if(weeks!=1&&weeks!=2)throw new IllegalArgumentException(Lang.s(R.string.msg_frequency));
            LocalDate anchor=LocalDate.parse(r.getString("anchor"));
            LocalTime time=LocalTime.parse(r.getString("time"));JSONArray days=r.getJSONArray("days");
            if(id.isEmpty()||days.length()==0)throw new IllegalArgumentException(Lang.s(R.string.msg_empty_rule));
            for(int i=0;i<days.length();i++)if(days.getInt(i)<1||days.getInt(i)>7)throw new IllegalArgumentException(Lang.s(R.string.msg_day_jour_alt));
            LocalDate start=today.isBefore(anchor)?anchor:today;
            for(int d=0;d<=weeks*7;d++){
                LocalDate day=start.plusDays(d);
                if(!matches(days,day.getDayOfWeek().getValue()))continue;
                long w=java.time.temporal.ChronoUnit.WEEKS.between(anchor.with(DayOfWeek.MONDAY),day.with(DayOfWeek.MONDAY));
                if(w%weeks!=0)continue;
                long at=day.atTime(time).atZone(now.getZone()).toInstant().toEpochMilli();
                if(day.equals(today)&&(day.toString().compareTo(store.getString("rem_day_"+id,history.getString(id,"")))<=0||
                        completed(state,target,day)||(snoozes.has(id)&&day.toString().equals(snoozes.getJSONObject(id).optString("date")))))continue;
                if(at>millis){plan(at,title);break;}
                if(at>=store.getLong("rem_since_"+id,0))due.add(new Occurrence(r,at,false));
            }
        }
        void dispatch()throws JSONException{
            // Keep the latest missed occurrence per activity. Normal simultaneous reminders coexist.
            due.sort((a,b)->Long.compare(b.due,a.due));
            Set<String> seen=new HashSet<>(),handled=new HashSet<>();int posted=0;
            long gap=5*60000L,quietUntil=store.getLong("rem_last_alert",0)+gap;
            for(Occurrence o:due){
                JSONObject r=o.row;String id=r.getString("id"),target=r.getString("target");
                if(!handled.add(id))continue;
                if(!seen.add(target)&&millis-o.due>=gap){
                    snoozes.remove(id);store.edit().putString("rem_day_"+id,today.toString()).putString(SNOOZES,snoozes.toString()).apply();continue;
                }
                long retry=store.getLong("rem_drain",0);
                if(posted>=3 || retry>millis){plan(Math.max(retry,millis+1),displayTitle(r));continue;}
                int nid=store.getInt("rem_nid_"+id,0),index=store.getInt("rem_index_"+id,history.getInt("index_"+id,0));
                SharedPreferences.Editor edit=store.edit();
                if(nid==0){nid=store.getInt("rem_last_id",3000)+1;edit.putInt("rem_last_id",nid).putInt("rem_nid_"+id,nid);}
                JSONObject snoozed=o.snoozed?snoozes.optJSONObject(id):null;
                String date=snoozed==null?today.toString():snoozed.getString("date");
                JSONObject t=new JSONObject().put("id",id).put("nid",nid).put("target",target).put("date",date)
                    .put("rule",r.toString()).put("token",UUID.randomUUID().toString()).put("expires",endOfDay())
                    .put("index",index).put("posting",true);
                if(snoozed!=null)t.put("due",o.due);
                active.put(id,t);snoozes.remove(id);
                if(!edit.putString(ACTIVE,active.toString()).putString(SNOOZES,snoozes.toString())
                    .putString("rem_day_"+id,date).putInt("rem_index_"+id,index+1).commit())throw new IllegalStateException(Lang.s(R.string.msg_write));
                boolean audible=posted==0&&millis>=quietUntil;
                if(!tryPost(t,audible))continue;
                posted++;
                if(audible)store.edit().putLong("rem_last_alert",millis).apply();
                if(posted==3)store.edit().putLong("rem_drain",millis+gap).apply();
            }
        }
        boolean tryPost(JSONObject t,boolean audible)throws JSONException{
            try{post(t,audible);return true;}
            catch(RuntimeException|JSONException e){
                long delay=Math.min(7200000L,Math.max(900000L,t.optLong("retryDelay")*2));
                t.put("retryAt",millis+delay).put("retryDelay",delay);
                store.edit().putString(ACTIVE,active.toString()).apply();
                ReminderAlarms.error(c,(Lang.s(R.string.msg_delivery_delayed)+" ")+t.optString("target"),e);
                plan(millis+delay,Lang.s(R.string.msg_retry));return false;
            }
        }
        void post(JSONObject t,boolean audible)throws JSONException{
            String key=t.getString("target"),id=t.getString("id"),token=t.getString("token");
            String title=displayTitle(rule(state,id)),message=copy(key,t.getInt("index"));
            int nid=t.getInt("nid");
            Intent open=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(DEST,key);
            PendingIntent tap=PendingIntent.getActivity(c,nid,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b=new Notification.Builder(c,ReminderAlarms.CHANNEL).setSmallIcon(R.drawable.ic_reminder)
                .setColor(0xff63783c).setContentTitle(title).setContentText(message).setStyle(new Notification.BigTextStyle().bigText(message))
                .setContentIntent(tap).setCategory(Notification.CATEGORY_REMINDER).setAutoCancel(true).setOnlyAlertOnce(true)
                .setTimeoutAfter(Math.max(1,t.getLong("expires")-millis));
            if(!audible)b.setGroup("cap2027.quiet").setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY);
            if(key.startsWith("habit/"))b.addAction(new Notification.Action.Builder(null,Lang.s(R.string.msg_done),action(c,DONE,token)).build());
            b.addAction(new Notification.Action.Builder(null,Lang.s(R.string.msg_in_30_min),action(c,LATER,token)).build());
            manager.notify(nid,b.build());t.remove("posting");store.edit().putString(ACTIVE,active.toString()).apply();
            sent(c,(Lang.s(R.string.msg_sent)+" ")+title);
        }
    }
    private static boolean matches(JSONArray days,int day){
        for(int i=0;i<days.length();i++)if(days.optInt(i)==day)return true;
        return false;
    }
    private static boolean completed(JSONObject s,String key,LocalDate date){
        JSONObject daily=s.optJSONObject("habitDaily");
        JSONObject row=daily==null?null:daily.optJSONObject(date.toString());
        if(key.startsWith("habit/"))return row!=null&&row.optInt(key.substring(6))>0;
        if(key.startsWith("goal/")){
            String id=key.substring(5);
            JSONObject done=s.optJSONObject("reminderGoalStatus");
            if(done!=null && done.optBoolean(id))return true;
            JSONObject stamps=s.optJSONObject("reminderActivityDates");
            if(stamps!=null && date.toString().equals(stamps.optString(id)))return true;
        }
        return false;
    }
    private static String copy(String key,int index){
        String[] variants;
        switch(key){
        case "habit/reading":variants=new String[]{Lang.s(R.string.msg_your_book_is_waiting_ready_for_another_page),Lang.s(R.string.msg_a_chapter_or_a_few_lines_your_call),Lang.s(R.string.msg_what_will_you_read_today)};break;
        case "habit/gym":variants=new String[]{Lang.s(R.string.msg_time_for_a_workout),Lang.s(R.string.msg_ready_to_get_back_to_training),Lang.s(R.string.msg_start_your_next_set_when_you_re_ready)};break;
        case "habit/practice":variants=new String[]{Lang.s(R.string.msg_sample_32),Lang.s(R.string.msg_try_saying_a_sentence_out_loud),Lang.s(R.string.msg_sample_31)};break;
        default:variants=new String[]{Lang.s(R.string.msg_take_a_moment_to_work_toward_your_goal),Lang.s(R.string.msg_what_s_one_small_step_you_could_take_today),Lang.s(R.string.msg_start_whenever_you_re_ready)};
        }
        return variants[Math.floorMod(index,variants.length)];
    }
}
