package org.example.cap;

import android.content.Context;
import android.widget.RemoteViews;
import android.view.View;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static org.example.cap.Lang.s;
import static org.example.cap.WidgetData.*;

/** Each cell is a separately accessible, tappable chart. No WebView or launcher-side code. */
final class WidgetLayout {
    static final int[] MODES={R.string.w_dashboard,R.string.w_objectives,R.string.w_habits,R.string.msg_workout,R.string.w_nutrition};
    static final String[][] KEYS={{"year","weight","gym","screen"},{},{"gym","reading","practice"},{},{"energy","protein","carbs","fat"}};
    record Options(int mode,String focus,int theme,boolean compact){
        boolean light(WidgetData d){return theme==0?d.light:theme==1;}
    }
    static List<Item> choices(WidgetData data,int mode){
        List<Item> list=new ArrayList<>();
        if(mode==1||mode==3)list.add(new Item("",s(R.string.w_automatic)));
        if(mode==1)for(Goal g:data.goals)list.add(new Item(g.id(),g.title()));
        if(mode==3)data.plans.forEach((key,name)->list.add(new Item(key,name)));
        for(String key:KEYS[mode])list.add(new Item(key,data.metrics.get(key).label()));
        return list;
    }
    private final Context c;
    private final int id;
    private final WidgetData data;
    private final Options opt;
    private final List<Metric> tiles=new ArrayList<>();
    private final List<Item> actions=new ArrayList<>();
    private String home;
    private WidgetArt art;
    private RemoteViews views;
    WidgetLayout(Context c,int id,WidgetData d,Options options){
        this.c=c;this.id=id;this.data=d;this.opt=options;
        home=switch(opt.mode){case 1->"goals";case 2->"habits";case 3->"lift";case 4->"nutrition";default->"home";};
        if(opt.mode==1)goals();
        else if(opt.mode==3)workout();
        else{
            List<String> keys=new ArrayList<>(Arrays.asList(KEYS[opt.mode]));
            if(keys.remove(opt.focus))keys.add(0,opt.focus);
            for(String key:keys)tiles.add(d.metrics.get(key));
            if(opt.mode==2){
                int done=(int)tiles.stream().filter(t->t.fraction()>=1).count();
                tiles.add(new Metric(s(R.string.w_habits),done+" / 3",s(R.string.w_week),"habits",done/3.0,null,0));
                actions.add(new Item("habits",s(R.string.w_week)));
            }else if(opt.mode==4){
                actions.add(new Item("food-entry",s(R.string.w_meal)));
                actions.add(new Item("nutrition",s(R.string.w_log)));
            }else{
                actions.add(new Item("weigh",s(R.string.w_weigh)));
                workoutAction();
            }
        }
        if(opt.mode==2&&tiles.get(0).route().startsWith("habit/"))home=tiles.get(0).route();
    }
    private void workoutAction(){
        actions.add(new Item("start",s(data.active.isEmpty()?R.string.w_start:R.string.msg_resume)));
    }
    private void workout(){
        String plan=data.plans.containsKey(opt.focus)?opt.focus:data.plans.keySet().stream().findFirst().orElse("");
        String route=plan.isEmpty()?"lift":"template/"+plan;
        Metric m=data.metrics.get("gym");
        tiles.add(new Metric(m.label(),m.value(),m.hint(),"lift",m.fraction(),m.trend(),0));
        tiles.add(new Metric(s(R.string.w_template),data.plans.getOrDefault(plan,"—"),"",route,-1,null,0));
        tiles.add(new Metric(s(R.string.w_last),data.last.isEmpty()?"—":data.last,date(data.lastDay),"history",-1,null,0));
        tiles.add(data.metrics.get("weight"));
        workoutAction();actions.add(new Item(route,s(R.string.w_template)));
    }
    private void goals(){
        Goal chosen=data.goals.stream().filter(g->g.id().equals(opt.focus)).findFirst().orElse(null);
        Comparator<Goal> order=Comparator.comparing(g->g.due().isEmpty()?"9999":g.due());
        if(chosen==null)chosen=data.goals.stream().filter(g->!g.done()).min(order).orElse(null);
        Metric year=data.metrics.get("year");
        if(chosen!=null){
            String route="goal/"+chosen.id();
            Metric focus=new Metric(chosen.title(),Math.round(chosen.score())+"%",date(chosen.due()),route,chosen.score()/100,null,0);
            if(opt.focus.equals(chosen.id())){tiles.add(focus);tiles.add(year);}
            else{tiles.add(year);tiles.add(focus);}
            Goal milestone=!chosen.milestone().isEmpty()?chosen:data.goals.stream().filter(g->!g.milestone().isEmpty()).min(order).orElse(null);
            if(milestone!=null)tiles.add(new Metric(s(R.string.w_next),milestone.milestone(),date(milestone.due()),"goal/"+milestone.id(),-1,null,0));
            else tiles.add(new Metric(s(R.string.w_deadline),chosen.due().isEmpty()?"—":date(chosen.due()),chosen.title(),route,-1,null,0));
        }else tiles.add(year);
        tiles.add(new Metric(s(R.string.w_complete),data.completed+" / "+data.goals.size(),"","goals",
            data.completed/(double)Math.max(1,data.goals.size()),null,0));
        while(tiles.size()<4)tiles.add(data.metrics.get(tiles.size()==2?"weight":"gym"));
        actions.add(new Item("goals",s(R.string.w_all)));
    }
    private void visible(int view,boolean show){views.setViewVisibility(view,show?View.VISIBLE:View.GONE);}
    private void link(int view,String route,String label){
        views.setContentDescription(view,label);
        views.setOnClickPendingIntent(view,GoalsWidget.link(c,id,route));
    }
    private void cell(int view,int index,int width,int height){
        Metric m=tiles.get(index);
        art.chart(view,m,width,height,index==0,opt.compact);
        link(view,m.route(),m.label()+" · "+m.value()+" "+m.hint());
    }
    RemoteViews render(int width,int height,float density){
        WidgetArt.Batch batch=new WidgetArt.Batch(density,GoalsWidget.PATH_PIXELS);
        RemoteViews result=render(width,height,batch);
        batch.finish();
        return result;
    }
    RemoteViews render(int width,int height,WidgetArt.Batch batch){
        views=new RemoteViews(c.getPackageName(),R.layout.widget_2027);
        boolean wide=width>=225,tall=height>=224;
        boolean large=wide&&tall;
        boolean light=opt.light(data);
        art=new WidgetArt(c,light,views,batch);
        int w=Math.max(80,width-16),h=Math.max(50,height-48-(tall?44:0));
        int cw=wide?w/2:w,ch=tall?h/2:h;
        views.setInt(R.id.widget_container,"setBackgroundResource",light?R.drawable.widget_light:R.drawable.widget_dark);
        String date=data.today.format(DateTimeFormatter.ofPattern(Lang.english()?"EEE, MMM d":"EEE d MMM",Lang.locale()));
        String tag=wide?(opt.mode==0?date:s(MODES[opt.mode])):"";
        art.header(w-38,tag);
        link(R.id.widget_container,home,s(MODES[opt.mode]));
        link(R.id.w_brand,home,s(MODES[opt.mode]));
        link(R.id.w_options,"edit",s(R.string.w_edit));
        visible(R.id.w_pair,wide&&!tall);
        visible(R.id.w_side,large);
        visible(R.id.w_bottom,tall);
        visible(R.id.w_stack,tall&&!wide);
        visible(R.id.w_below,large);
        visible(R.id.w_below2,large);
        visible(R.id.w_actions,tall);
        cell(R.id.w_main,0,cw,ch);
        if(large){
            cell(R.id.w_side,1,cw,ch);
            cell(R.id.w_below,2,cw,ch);
            cell(R.id.w_below2,3,cw,ch);
        }else if(tall||wide){
            cell(wide?R.id.w_side1:R.id.w_lower1,1,cw,ch/2);
            cell(wide?R.id.w_side2:R.id.w_lower2,2,cw,ch/2);
        }
        if(tall){
            boolean pair=wide&&actions.size()>1;
            visible(R.id.w_action2,pair);
            for(int i=0;i<(pair?2:1);i++){
                Item action=actions.get(i);
                int view=i==0?R.id.w_action1:R.id.w_action2;
                art.action(view,action,pair?w/2:w,i==0);
                link(view,action.key(),action.title());
            }
        }
        return views;
    }
}
