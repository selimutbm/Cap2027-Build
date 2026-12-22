package org.example.cap;

import android.app.*;
import android.content.*;
import android.os.*;
import android.app.usage.UsageEvents;
import java.time.LocalDate;
import java.util.*;
import java.util.function.BooleanSupplier;
import org.example.focus.*;
import zen.*;
import zen.web.*;
import java.io.*;

/** Disposable emulator only. Not packaged in the shipping app. */
final class AlphaProbe {
    static void require(boolean value,String what){
        if(!value)throw new AssertionError(what);
    }
    static void await(BooleanSupplier test,String what){
        for(int i=0;i<240;i++){if(test.getAsBoolean())return;SystemClock.sleep(100);}
        throw new AssertionError(what);
    }
    static Coordinator owner(Context ctx){
        Coordinator c=((Lang)ctx.getApplicationContext()).getCoordinator();
        await(()->c.getUi().getValue().getReady(),"Storage");
        return c;
    }
    static void receipt(Context ctx){
        Coordinator c=owner(ctx);
        Dashboard state=c.getUi().getValue();
        require(state.getCutover()!=null && state.getHistory().getRows().stream().anyMatch(x->x.getMillis()==60000),"History after restart");
        require(!state.getConfig().getEnabled(),"Explicit stop persisted");
        require(state.getHistory().getProjections().size()==1,"Projection retained");
        require(c.getInsights().getReadableDatabase().compileStatement("SELECT count(*) FROM edits").simpleQueryForLong()>=2,"No rule history");
    }
    static void test(Instrumentation i,Activity screen) throws Exception {
        Coordinator c=owner(screen);
        String pkg="zen.probe";
        require(!SystemAccessKt.isSelectable(screen,screen.getPackageName()),"Self blocking");
        require(SystemAccessKt.isSelectable(screen,pkg),"Missing probe");
        require(!screen.getSystemService(NotificationManager.class).areNotificationsEnabled(),"Notifications enabled");
        ProjectionTimeline exclusion=new ProjectionTimeline(Arrays.asList(new ProjectionSpan(10,95),new ProjectionSpan(80,100)));
        ScreenUsage.Timeline timeline=new ScreenUsage.Timeline(new long[]{0,55,110},Collections.emptySet(),exclusion);
        timeline.event(1,UsageEvents.Event.SCREEN_INTERACTIVE,null,null);
        timeline.event(1,UsageEvents.Event.ACTIVITY_RESUMED,pkg,"a");
        timeline.event(2,UsageEvents.Event.ACTIVITY_RESUMED,"video","b");
        timeline.advance(110);
        require(timeline.days.get(0).screenMillis==9 && timeline.days.get(1).screenMillis==10 &&
            timeline.days.get(1).buckets.size()==1,"Projection overlap");
        String id="70004dc6-0657-4423-8602-ff5c838ea92e";
        Rule rule=new Rule(id,"Lab",Collections.singleton(pkg),true,1,null,3,1,127,0,0,false,Collections.emptyList());
        Policy policy=new Policy(Collections.singleton(Category.CUSTOM),Collections.singleton("ads.cap-alpha.example"),Collections.emptySet());
        Backup b=new Backup(Collections.singletonList(rule),policy);
        ByteArrayOutputStream archive=new ByteArrayOutputStream();
        b.write(archive);
        Backup decoded=Backup.Companion.read(new ByteArrayInputStream(archive.toByteArray()));
        i.runOnMainSync(()->{
            require(c.restoreRules(decoded,Collections.singleton(pkg)),"Import rules");
            require(!c.restoreRules(decoded,Collections.singleton(pkg)),"Duplicate rules");
            require(Web.INSTANCE.restore(decoded) && !Web.INSTANCE.restore(decoded),"Duplicate web import");
        });
        await(()->Strict.INSTANCE.getPendingRules()==0,"Rules still saving");
        Transfer data=new Transfer("Zen2027",System.currentTimeMillis(),decoded,Arrays.asList(3L,3L,2L,1L),
            Collections.singletonList(new Daily(LocalDate.now(),"group/"+id,60000,2,1,10000)),
            exclusion.getIntervals(),Collections.emptyList());
        ByteArrayOutputStream sealed=new ByteArrayOutputStream();
        char[] testPass="disposable synthetic test".toCharArray();
        data.seal(sealed,testPass);
        Transfer t=Transfer.Companion.open(new ByteArrayInputStream(sealed.toByteArray()),testPass);
        i.runOnMainSync(()->require(c.importHistory(t),"Import history"));
        await(()->c.getUi().getValue().getCutover()!=null,"Receipt");
        i.runOnMainSync(()->{
            require(!c.importHistory(t) && !c.getUi().getValue().getRunning(),"Duplicate history or auto enable");
            require(android.net.VpnService.prepare(screen)==null,"Lab VPN grant");
            require(Web.INSTANCE.edit(v->new WebPrefs(v.getPolicy(),true,false,0L,0L)),"Enable web");
            screen.startForegroundService(new Intent(screen,WebVpn.class));
        });
        await(()->Web.INSTANCE.getLive()!=null,"DNS tables or VPN");
        require(!c.getUi().getValue().getRunning(),"Unexpected app service");
        i.runOnMainSync(()->c.change(new Config(b.getRules(),true)));
        await(()->c.getUi().getValue().getRunning(),"App protection start");
        SystemClock.sleep(1500);
        i.runOnMainSync(()->screen.startActivity(new Intent().setClassName(pkg,pkg+".Probe").putExtra("count",24).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        await(()->c.getUi().getValue().getEvents().stream().anyMatch(x->"shown".equals(x.getKind())),"First blocking frame");
        long shown=c.getUi().getValue().getEvents().stream().filter(x->"shown".equals(x.getKind())).findFirst().get().getLatency();
        android.util.Log.i("AlphaLab","frame_ms="+shown+" pss_kb="+Debug.getPss());
        SystemClock.sleep(7500);
        require(c.getInsights().getReadableDatabase().compileStatement("SELECT count(*) FROM attempts WHERE outcome='BLOCKED'").simpleQueryForLong()>0,"Final quota decision");
        i.runOnMainSync(()->c.change(new Config(b.getRules(),false)));
        await(()->!c.getUi().getValue().getRunning(),"App protection stop");
        require(Web.INSTANCE.getLive()!=null,"DNS stopped with app protection");
        SystemClock.sleep(1500);
        i.runOnMainSync(()->{
            Web.INSTANCE.edit(v->new WebPrefs(v.getPolicy(),false,false,0L,0L));
            screen.startService(new Intent(screen,WebVpn.class).setAction("web.stop"));
        });
        await(()->Web.INSTANCE.getLive()==null,"VPN stop");
        await(()->Strict.INSTANCE.getPendingRules()==0,"Persist off");
        SystemClock.sleep(800);
    }
}
