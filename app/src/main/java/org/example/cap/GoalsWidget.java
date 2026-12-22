package org.example.cap;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.os.*;
import android.util.SizeF;
import android.widget.RemoteViews;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static android.appwidget.AppWidgetManager.*;

public final class GoalsWidget extends AppWidgetProvider {
    static final int PATH_PIXELS=248000;
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private static final AtomicBoolean queued=new AtomicBoolean();
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("widget_layout",0);}
    static WidgetLayout.Options options(Context c,int id){
        var p=prefs(c);String k=id+".";
        return new WidgetLayout.Options(p.getInt(k+"mode",0),p.getString(k+"focus",""),p.getInt(k+"theme",0),p.getBoolean(k+"compact",false));
    }
    static void save(Context c,int id,WidgetLayout.Options value){
        String k=id+".";
        prefs(c).edit().putInt(k+"mode",value.mode()).putString(k+"focus",value.focus())
            .putInt(k+"theme",value.theme()).putBoolean(k+"compact",value.compact()).apply();
    }
    @Override public void onDeleted(Context c,int[] ids){
        var edit=prefs(c).edit();
        for(int id:ids)for(String key:new String[]{"mode","focus","theme","compact"})edit.remove(id+"."+key);
        edit.apply();
    }
    @Override public void onRestored(Context c,int[] oldIds,int[] ids){
        for(int i=0;i<ids.length;i++)save(c,ids[i],options(c,oldIds[i]));
    }
    private static int[] installed(Context c){
        return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c,GoalsWidget.class));
    }
    public static void updateAll(Context context){
        Context c=context.getApplicationContext();
        if(queued.compareAndSet(false,true))worker.execute(()->{
            queued.set(false);update(c,installed(c));
        });
    }
    private void refresh(Context context,int[] ids){
        Context c=context.getApplicationContext();
        BroadcastReceiver.PendingResult token=goAsync();
        worker.execute(()->{try{update(c,ids==null?installed(c):ids);}finally{if(token!=null)token.finish();}});
    }
    @Override public void onReceive(Context c,Intent intent){
        String action=intent.getAction();
        if(Intent.ACTION_DATE_CHANGED.equals(action)||Intent.ACTION_TIME_CHANGED.equals(action)||
                Intent.ACTION_TIMEZONE_CHANGED.equals(action)||Intent.ACTION_LOCALE_CHANGED.equals(action)||
                Intent.ACTION_MY_PACKAGE_REPLACED.equals(action))refresh(c,null);
        else super.onReceive(c,intent);
    }
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){refresh(c,ids);}
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options){refresh(c,new int[]{id});}
    private static void update(Context c,int[] ids){
        if(ids==null||ids.length==0)return;
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        boolean plans=false;
        for(int id:ids)if(options(c,id).mode()==3)plans=true;
        WidgetData d=WidgetData.read(c,plans);
        for(int id:ids)try{
            if(manager.getAppWidgetInfo(id)==null)continue;
            Bundle opts=manager.getAppWidgetOptions(id);
            // The host charges all size variants together. Its binder limit may be
            // lower than the physical screen would suggest on some Android builds.
            try{
                manager.updateAppWidget(id,responsive(c,id,d,opts,PATH_PIXELS));
            }catch(IllegalArgumentException lowMemory){
                manager.updateAppWidget(id,responsive(c,id,d,opts,96000));
            }
        }catch(RuntimeException error){android.util.Log.w("Cap2027","Widget update failed",error);}
    }
    static RemoteViews responsive(Context c,int id,WidgetData d,Bundle opts,double budget){
        WidgetLayout layout=new WidgetLayout(c,id,d,options(c,id));
        WidgetArt.Batch batch=new WidgetArt.Batch(c.getResources().getDisplayMetrics().density,budget);
        if(Build.VERSION.SDK_INT>=31){
            ArrayList<SizeF> sizes=opts.getParcelableArrayList(OPTION_APPWIDGET_SIZES);
            if(sizes!=null&&!sizes.isEmpty()&&sizes.size()<=16){
                Map<SizeF,RemoteViews> all=new LinkedHashMap<>();
                for(SizeF size:sizes){
                    int w=Math.round(size.getWidth()),h=Math.round(size.getHeight());
                    if(w<1||h<1)continue;
                    if(!all.containsKey(size))all.put(size,layout.render(w,h,batch));
                }
                if(!all.isEmpty()){batch.finish();return new RemoteViews(all);}
            }
        }
        int w=opts.getInt(OPTION_APPWIDGET_MIN_WIDTH),h=opts.getInt(OPTION_APPWIDGET_MAX_HEIGHT);
        int lw=opts.getInt(OPTION_APPWIDGET_MAX_WIDTH),lh=opts.getInt(OPTION_APPWIDGET_MIN_HEIGHT);
        if(w<=0)w=lw>0?lw:290;
        if(h<=0)h=lh>0?lh:140;
        boolean rotate=lw>0&&lh>0&&(lw!=w||lh!=h);
        var portrait=layout.render(w,h,batch);
        var landscape=rotate?layout.render(lw,lh,batch):null;
        batch.finish();
        return rotate?new RemoteViews(landscape,portrait):portrait;
    }
    static PendingIntent link(Context c,int id,String route){
        Intent i;
        if(route.equals("edit")){
            i=new Intent(c,WidgetSetup.class).putExtra(EXTRA_APPWIDGET_ID,id);
        }else if(route.equals("lift")||route.equals("start")||route.startsWith("template/")||route.equals("history")){
            i=new Intent(c,StrengthActivity.class).putExtra("widgetRoute",route).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        }else{
            String dest=route.startsWith("goal/")||route.startsWith("habit/")?route:"widget/"+route;
            i=new Intent(c,MainActivity.class).putExtra(ReminderReceiver.DEST,dest)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        }
        // Keep the explicit component's default action. Distinguish destinations without
        // relying on extras, which Android ignores when matching PendingIntents.
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c,Objects.hash(id,route),i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
