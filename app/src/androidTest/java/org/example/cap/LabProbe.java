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
    private void shot(Context c,String name) throws Exception {
        android.graphics.Bitmap image=getUiAutomation().takeScreenshot();
        try(java.io.OutputStream stream=c.openFileOutput(name+".png",0)){
            AlphaProbe.require(image.compress(android.graphics.Bitmap.CompressFormat.PNG,95,stream),"image");
        }finally{image.recycle();}
    }
    // Compose exposes virtual descendants. Walk them, including merged labels, and tap the
    // actual bounds. Text search alone cannot reliably query a virtual provider.
    private android.graphics.Rect target(android.view.accessibility.AccessibilityNodeInfo node,String[] labels,StringBuilder trace){
        if(node==null)return null;
        String t=Objects.toString(node.getText(),"");
        String desc=Objects.toString(node.getContentDescription(),"");
        boolean match=false;
        for(String label:labels){
            if(t.equals(label)||desc.equals(label)||t.startsWith(label+"\n")||desc.startsWith(label+"\n"))match=true;
        }
        if(trace.length()<500)trace.append(t).append('|').append(desc).append(' ');
        if(match && node.isVisibleToUser() && !(labels[0].equals("Media") && node.isCheckable())){
            android.graphics.Rect bounds=new android.graphics.Rect();
            node.getBoundsInScreen(bounds);
            if(!bounds.isEmpty())return bounds;
        }
        for(int i=0;i<node.getChildCount();i++){
            android.graphics.Rect child=target(node.getChild(i),labels,trace);
            if(child!=null)return child;
        }
        return null;
    }
    private void tap(String... labels) throws Exception{
        StringBuilder trace=new StringBuilder();
        for(int n=0;n<20;n++){
            trace.setLength(0);
            android.graphics.Rect hit=target(getUiAutomation().getRootInActiveWindow(),labels,trace);
            if(hit!=null){
                int x=hit.centerX(),y=hit.centerY();
                long at=SystemClock.uptimeMillis();
                for(int act:new int[]{android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_UP}){
                    android.view.MotionEvent event=android.view.MotionEvent.obtain(at,SystemClock.uptimeMillis(),act,x,y,0);
                    event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                    getUiAutomation().injectInputEvent(event,true);
                    event.recycle();SystemClock.sleep(60);
                }
                SystemClock.sleep(1000);return;
            }
            SystemClock.sleep(200);
        }
        throw new AssertionError("Control not found "+labels[0]+" "+trace);
    }
    private boolean search(android.view.accessibility.AccessibilityNodeInfo node){
        if(node==null)return false;
        if(node.isEditable()){
            Bundle args=new Bundle();
            args.putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"Network Lab");
            return node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT,args);
        }
        for(int i=0;i<node.getChildCount();i++)if(search(node.getChild(i)))return true;
        return false;
    }
    private void back() throws Exception{
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        SystemClock.sleep(750);
    }
    private void screens(Context c) throws Exception {
        org.example.focus.Coordinator owner=AlphaProbe.owner(c);
        java.util.List<zen.Rule> sample=new java.util.ArrayList<>(owner.getUi().getValue().getConfig().getRules());
        java.util.Set<String> packages=new java.util.LinkedHashSet<>(java.util.Arrays.asList("zen.probe"));
        for(org.example.focus.Installed app:org.example.focus.SystemAccessKt.apps(c)){
            if(!app.getProtected())packages.add(app.getPkg());
            if(packages.size()==2)break;
        }
        sample.add(new zen.Rule("ee2f3319-2172-4581-8c28-8313a246f196","Media",packages,false,10,300,0,45,127,0,0,false,java.util.Collections.emptyList()));
        runOnMainSync(()->owner.change(new zen.Config(sample,false)));
        AlphaProbe.await(()->owner.getUi().getValue().getConfig().getRules().size()==sample.size(),"Preview groups");
        Activity a=startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        java.lang.reflect.Field field=MainActivity.class.getDeclaredField("webView");
        field.setAccessible(true);
        android.webkit.WebView w=(android.webkit.WebView)field.get(a);
        for(int n=0;n<100;n++){
            if("true".equals(evaluate(w,"typeof window.capReminderOpen==='function'")))break;
            SystemClock.sleep(200);
        }
        SystemClock.sleep(3000);
        evaluate(w,"window.capReminderOpen('widget/screen')");
        SystemClock.sleep(1400);
        evaluate(w,"(()=>{const m=CapModel,d=m.today(); window.capUsageResult({labels:{'zen.probe':'Demo'},days:Array.from({length:7},(_,i)=>({date:m.plusDays(d,-i),partialStart:false,partialEnd:i===0,legacyMillis:60000*(40+i*7),buckets:[{packages:['zen.probe'],millis:60000*(40+i*7)}]}))});document.querySelector('[data-act=week-day][data-id='+JSON.stringify(d)+']')?.click()})()");
        capture(c,w,"Overview","!!document.querySelector('[data-smart] .sm-status') && !!document.querySelector('[data-act=sm-app]')");
        evaluate(w,"document.querySelector('[data-act=sm-app]').click()");
        capture(c,w,"Application","!!document.querySelector('dialog[open] .sm-hero')");
        evaluate(w,"window.capBack()");
        SystemClock.sleep(800);
        // A complete, synthetic week through the production analysis and sheet renderers.
        evaluate(w,"(()=>{const m=CapModel,s=m.fresh(),week=m.weekFor(m.plusDays(m.today(),-8)),r={profiles:{},edits:[],attempts:[],rules:[],cats:[],effective:{}},u={page:'screen',screenWeek:week,smartKey:week+'/7',smart:r};s.usageLabels['zen.probe']='Demo';for(let i=0;i<7;i++){const d=m.plusDays(week,i),ms=1800000,h=Array(24).fill(0);h[20]=ms;r.profiles[d]={clean:true,apps:{'zen.probe':[25,90000,h]}};s.usageDays[d]={date:d,partialStart:false,partialEnd:false,legacyMillis:ms,buckets:[{millis:ms,packages:['zen.probe']}]}}const dialog=document.querySelector('#sheet');document.querySelector('#sheet-body').innerHTML=CapForms.content(s,u,{type:'sm-insights',id:''},[]);dialog.showModal();document.querySelector('#sheet-shade').hidden=false;document.querySelector('#sheet-shade').style.opacity=1})()");
        capture(c,w,"insights","!!document.querySelector('dialog[open] .sm-hint')");
        evaluate(w,"document.querySelector('#sheet').close();document.querySelector('#sheet-shade').hidden=true");
        SystemClock.sleep(550);
        for(String dest:new String[]{"apps","web","new"}){
            ActivityMonitor monitor=addMonitor(org.example.focus.MainActivity.class.getName(),null,false);
            evaluate(w,"document.querySelector('#view [data-id=\""+dest+":\"]').click()");
            Activity screen=waitForMonitorWithTimeout(monitor,12000);
            removeMonitor(monitor);
            AlphaProbe.require(screen!=null&&dest.equals(screen.getIntent().getStringExtra("page")),"One tap "+dest);
            SystemClock.sleep(1800);
            if(dest.equals("new")){
                shot(c,"direct");
                back();
                AlphaProbe.require(screen.isFinishing()||screen.isDestroyed(),"Return from direct creation");
                continue;
            }
            shot(c,dest.equals("apps")?"limits":"web");
            if(dest.equals("apps")){
                tap("Media");shot(c,"edit");
                tap("Waiting time","Délai");shot(c,"duration");back();back();
                tap("New rule","Nouvelle règle");shot(c,"picker");
                search(getUiAutomation().getRootInActiveWindow());SystemClock.sleep(500);tap("Network Lab");tap("Next  ·  1","Suivant  ·  1","Next · 1","Suivant · 1");shot(c,"newRule");back();
                tap("Strict Mode");shot(c,"commitment");back();
                tap("Settings","Réglages");shot(c,"access");back();
            }else{
                tap("Domains & updates","Domaines et mises à jour");shot(c,"domains");back();
            }
            tap("Tracking","Suivi");
            capture(c,w,"return"+dest,"!!document.querySelector('[data-smart] .sm-status')");
        }
        for(String id:new String[]{"habits","month","nutrition","goals","home","settings"}){
            evaluate(w,"document.querySelector('[data-act=go][data-id="+id+"]').click()");
            capture(c,w,id,"!!document.querySelector('#view[data-page="+id+"]')");
            if(id.equals("home")){
                evaluate(w,"window.capHomeReturn()");
                SystemClock.sleep(200);
                shot(c,"start");
                SystemClock.sleep(525);
                shot(c,"progress");
                SystemClock.sleep(2150);
                shot(c,"complete");
                AlphaProbe.require("true".equals(evaluate(w,"(()=>{const el=document.querySelector('[data-annual]');return !!el && +el.dataset.annual>0 && el.dataset.annual===el.querySelector('[data-number]').textContent && Math.abs(+el.dataset.annual-100*parseFloat(el.querySelector('[data-arc]').style.transform.slice(7)))<0.001})()")),"Annual target");
            }
        }
        evaluate(w,"document.querySelector('[data-act=reset]').click()");
        capture(c,w,"decision","!!document.querySelector('dialog[open] [data-act=cancel-confirm]')");
        evaluate(w,"document.querySelector('[data-act=cancel-confirm]').click()");
        SystemClock.sleep(500);
        evaluate(w,"document.querySelector('[data-act=theme][data-id=dark]').click(); window.capBack()");
        capture(c,w,"night","!!document.querySelector('html[data-theme=dark] #view[data-page=home] .hero')");
        evaluate(w,"window.capReminderOpen('widget/screen')");
        capture(c,w,"OverviewDark","!!document.querySelector('html[data-theme=dark] [data-smart] .sm-status')");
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
