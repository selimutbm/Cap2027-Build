package org.example.cap;

import android.app.*;
import android.content.*;
import android.os.*;
import org.example.cap.strength.data.StrengthStore;

/** Started only from the visible editor. The alarm remains independent of this process. */
public final class WorkoutService extends Service {
    private static volatile WorkoutService current;
    private boolean started;
    private String lastVersion;
    private Runnable verify;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private Runnable tick;
    private volatile long deadline;
    private final BroadcastReceiver screen=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            if(deadline!=0)StrengthStore.IO.execute(()->{
                if(current==WorkoutService.this && deadline!=0)StrengthRestEffects.refresh(WorkoutService.this);
            });
        }
    };
    @Override public void onCreate(){
        super.onCreate();
        IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screen,filter);
    }
    static boolean canTick(Context c){
        return current!=null && c.getSystemService(PowerManager.class).isInteractive();
    }
    static void attach(StrengthActivity activity){
        if(current!=null)return;
        try{activity.startForegroundService(new Intent(activity,WorkoutService.class));}
        catch(IllegalStateException|SecurityException denied){android.util.Log.w("2027","Activity notification only",denied);}
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){
        current=this;
        StrengthStore.IO.execute(()->StrengthRestEffects.reconcile(this));
        return START_NOT_STICKY;
    }
    static void publish(Context context,Notification notification,long deadline,Runnable render){
        WorkoutService service=current;
        if(service==null){
            NotificationManager manager=context.getSystemService(NotificationManager.class);
            if(manager.areNotificationsEnabled())manager.notify(StrengthRestEffects.LIVE,notification);
            return;
        }
        if(!service.started){
            service.startForeground(StrengthRestEffects.LIVE,notification);
            service.started=true;
        }else context.getSystemService(NotificationManager.class).notify(StrengthRestEffects.LIVE,notification);
        // NotificationManager may coalesce rapid updates. Only check state
        // changes, never progress ticks. Rebuild once from the current database.
        String version=notification.extras.getString(StrengthRestEffects.VERSION);
        if(version!=null&&!version.equals(service.lastVersion)){
            service.lastVersion=version;
            if(service.verify!=null)service.handler.removeCallbacks(service.verify);
            service.verify=()->StrengthStore.IO.execute(()->{
                if(current!=service||!version.equals(service.lastVersion))return;
                NotificationManager manager=service.getSystemService(NotificationManager.class);
                for(android.service.notification.StatusBarNotification entry:manager.getActiveNotifications()){
                    if(entry.getId()!=StrengthRestEffects.LIVE)continue;
                    if(!version.equals(entry.getNotification().extras.getString(StrengthRestEffects.VERSION)))
                        StrengthRestEffects.refresh(service);
                    break;
                }
            });
            service.handler.postDelayed(service.verify,1400);
        }
        if(service.tick!=null)service.handler.removeCallbacks(service.tick);
        service.deadline=deadline;
        service.tick=null;
        if(deadline>0){
            service.tick=new Runnable(){
                public void run(){
                    StrengthStore.IO.execute(()->{
                        if(current!=service || service.tick!=this)return;
                        if(render!=null && canTick(service))render.run();
                        else StrengthRestEffects.refresh(service);
                    });
                }
            };
            long left=Math.max(0,deadline-SystemClock.elapsedRealtime());
            service.handler.postDelayed(service.tick,render==null?left:RestDisplay.nextTick(left));
        }
    }
    static void stop(Context context){
        WorkoutService service=current;
        if(service!=null){
            current=null;
            if(service.tick!=null)service.handler.removeCallbacks(service.tick);
            service.stopForeground(STOP_FOREGROUND_REMOVE);
            service.stopSelf();
        }
    }
    @Override public void onDestroy(){
        if(current==this)current=null;
        handler.removeCallbacksAndMessages(null);
        unregisterReceiver(screen);
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}
}
