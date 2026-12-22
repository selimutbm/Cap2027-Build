package org.example.cap;

import android.app.*;
import android.content.*;
import android.os.*;
import java.util.Objects;

/** Disposable emulator. No interaction with documents, accounts or real usage histories. */
public final class LabProbe extends Instrumentation {
    // onStart runs on a separate thread before the target Application is necessarily ready.
    private final java.util.concurrent.CountDownLatch created = new java.util.concurrent.CountDownLatch(1);
    @Override public void callApplicationOnCreate(Application app) {
        super.callApplicationOnCreate(app);
        if (app instanceof Lang) created.countDown();
    }
    private String phase;
    private String evaluate(android.webkit.WebView w,String code) throws Exception {
        java.util.concurrent.ArrayBlockingQueue<String> response=new java.util.concurrent.ArrayBlockingQueue<>(1);
        runOnMainSync(()->w.evaluateJavascript(code,v->response.offer(v==null?"null":v)));
        return response.poll(10,java.util.concurrent.TimeUnit.SECONDS);
    }
    private void capture(Context c,android.webkit.WebView w,String name,String ready) throws Exception {
        for(int i=0;i<80;i++){
            if("true".equals(evaluate(w,ready))){
                SystemClock.sleep(900);
                android.graphics.Bitmap image=getUiAutomation().takeScreenshot();
                try(java.io.OutputStream stream=c.openFileOutput(name+".png",0)){
                    AlphaProbe.require(image.compress(android.graphics.Bitmap.CompressFormat.PNG,95,stream),"image");
                }
                image.recycle();
                return;
            }
            SystemClock.sleep(200);
        }
        throw new AssertionError("Missing visual state "+name);
    }
    private void screens(Context c) throws Exception {
        Activity a=startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        java.lang.reflect.Field field=MainActivity.class.getDeclaredField("webView");
        field.setAccessible(true);
        android.webkit.WebView w=(android.webkit.WebView)field.get(a);
        for(int n=0;n<100;n++){
            if("true".equals(evaluate(w,"typeof window.capReminderOpen==='function'")))break;
            SystemClock.sleep(200);
        }
        SystemClock.sleep(1800);
        evaluate(w,"window.capReminderOpen('widget/screen')");
        SystemClock.sleep(1400);
        evaluate(w,"(()=>{const m=CapModel,d=m.today(); window.capUsageResult({labels:{'zen.probe':'Demo'},days:Array.from({length:7},(_,i)=>({date:m.plusDays(d,-i),partialStart:false,partialEnd:i===0,legacyMillis:60000*(40+i*7),buckets:[{packages:['zen.probe'],millis:60000*(40+i*7)}]}))});document.querySelector('[data-act=week-day][data-id='+JSON.stringify(d)+']')?.click()})()");
        capture(c,w,"Overview","!!document.querySelector('[data-smart] .sm-status') && !!document.querySelector('[data-act=sm-app]')");
        evaluate(w,"document.querySelector('[data-act=sm-app]').click()");
        capture(c,w,"Application","!!document.querySelector('dialog[open] .sm-hero')");
        evaluate(w,"window.capBack()");
        SystemClock.sleep(800);
        for(String tab:new String[]{"limits","web"}){
            evaluate(w,"document.querySelector('[data-act=sm-tab][data-id="+tab+"]').click()");
            capture(c,w,tab,"!!document.querySelector('.sm-tabs [data-id=overview]') && !!document.querySelector('[data-smart] [data-act=sm-native]')");
            evaluate(w,"window.capBack()");
            SystemClock.sleep(350);
        }
        for(String id:new String[]{"habits","month","nutrition","goals","home","settings"}){
            evaluate(w,"document.querySelector('[data-act=go][data-id="+id+"]').click()");
            capture(c,w,id,"!!document.querySelector('#view[data-page="+id+"]')");
        }
        evaluate(w,"document.querySelector('[data-act=reset]').click()");
        capture(c,w,"decision","!!document.querySelector('dialog[open] [data-act=cancel-confirm]')");
        evaluate(w,"document.querySelector('[data-act=cancel-confirm]').click()");
        SystemClock.sleep(500);
        evaluate(w,"document.querySelector('[data-act=theme][data-id=dark]').click(); window.capBack()");
        capture(c,w,"night","!!document.querySelector('html[data-theme=dark] #view[data-page=home] .hero')");
        for(String name:new String[]{"strength","apps","strict","webFilters"}){
            Intent route=name.equals("strength")?new Intent(c,StrengthActivity.class):
                    new Intent(c,org.example.focus.MainActivity.class).putExtra("page",name.equals("webFilters")?"web":name).putExtra("dark",true);
            Activity screen=startActivitySync(route.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            SystemClock.sleep(1300);
            android.graphics.Bitmap image=getUiAutomation().takeScreenshot();
            try(java.io.OutputStream stream=c.openFileOutput(name+".png",0)){
                AlphaProbe.require(image.compress(android.graphics.Bitmap.CompressFormat.PNG,95,stream),"image");
            }
            image.recycle();
            runOnMainSync(screen::finish);
            SystemClock.sleep(500);
        }
    }
    public void onCreate(Bundle b) {super.onCreate(b); phase=b.getString("phase"); start();}
    @Override public void onStart(){
        Bundle out = new Bundle();
        int result = Activity.RESULT_CANCELED;
        try {
            if (!created.await(45,java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("Application startup timeout");
            Context c=getTargetContext();
            if(!"org.example.cap.next".equals(c.getPackageName())) throw new AssertionError("Package");
            SharedPreferences p=c.getSharedPreferences("cap2027_local",0);
            String fixture="{\"version\":1,\"weight\":[],\"screen\":[],\"notes\":{\"2020-01-02\":\"sample\"}}";
            if("seed".equals(phase)){
                AlphaProbe.require(p.edit().putString("state",fixture).commit(),"fixture");
            } else if ("upgrade".equals(phase)) {
                AlphaProbe.require(Objects.equals(fixture,p.getString("state",null)),"Preference changed on upgrade");
                Intent intent=new Intent(c,org.example.focus.MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                Activity page=startActivitySync(intent);
                SystemClock.sleep(1200);
                AlphaProbe.test(this,page);
            } else if ("receipt".equals(phase)){
                AlphaProbe.receipt(c);
            } else if("screens".equals(phase)){
                AlphaProbe.receipt(c);
                screens(c);
            } else throw new AssertionError("Unknown phase");
            result=Activity.RESULT_OK;
            out.putString("stream","LAB_OK_"+phase+"\n");
        } catch(Throwable t){
            out.putString("stream",android.util.Log.getStackTraceString(t)+"\n");
        }
        finish(result,out);
    }
}
