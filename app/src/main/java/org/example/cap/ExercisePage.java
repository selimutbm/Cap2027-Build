package org.example.cap;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import androidx.viewpager.widget.*;
import org.example.cap.strength.data.ExerciseStats;
import org.example.cap.strength.data.ExerciseStats.*;
import org.example.cap.strength.data.StrengthStore.Exercise;
import org.example.cap.strength.domain.Measures;
import org.example.cap.strength.domain.Measures.*;
import org.example.cap.strength.domain.Measures.Set;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class ExercisePage {
    private final String[] TABS={Lang.s(R.string.msg_about),Lang.s(R.string.msg_history_historique),Lang.s(R.string.msg_charts),Lang.s(R.string.msg_records)};
    private final DateTimeFormatter DATE=DateTimeFormatter.ofPattern(Lang.english()?"MMM d, yyyy":"d MMM yyyy",Lang.locale());
    private static final DateTimeFormatter HOUR=DateTimeFormatter.ofPattern("HH:mm");
    private final StrengthActivity ui;
    private Exercise entry;
    private final ScrollView[] pages=new ScrollView[4];
    private final LinearLayout[] content=new LinearLayout[4];
    private final Button[] tabs=new Button[4];
    private final int[] offsets=new int[4];
    private int current,period=4,limit=12;
    private Button favorite;
    private boolean pinned,more;
    ExerciseStats stats;
    ViewPager pager;
    ExerciseFilm film;

    ExercisePage(StrengthActivity ui,Exercise entry,int tab){this.ui=ui;this.entry=entry;current=tab;}
    private int dp(int d){return ui.dp(d);}
    private static LinearLayout.LayoutParams flex(){return new LinearLayout.LayoutParams(0,-2,1);}
    private TextView label(String name,int size,int color){
        TextView t=ui.text(name,size,color);t.setTypeface(ui.colors.body,Typeface.BOLD);return t;
    }
    private void heading(LinearLayout box,String title){
        TextView t=label(title,18,ui.colors.ink);t.setPadding(0,dp(16),0,dp(7));box.addView(t);
    }
    private void divider(LinearLayout box){
        View line=new View(ui);line.setBackgroundColor(ui.colors.line);box.addView(line,new LinearLayout.LayoutParams(-1,1));
    }
    private void pair(LinearLayout box,String title,String value,int color){
        LinearLayout row=ui.row();row.setPadding(0,dp(7),0,dp(7));
        row.addView(ui.text(title,15,ui.colors.muted),new LinearLayout.LayoutParams(0,-2,.94f));
        TextView v=ui.text(value,15,color);v.setGravity(Gravity.END);row.addView(v,flex());box.addView(row);
    }
    private record Data(ExerciseStats stats,String[] guide){}
    void show(){
        ui.layout(Lang.exercise(entry));ui.detail=this;
        TextView title=(TextView)ui.bar.getChildAt(1);
        title.setTextSize(27);
        favorite=ui.button("☆",Lang.s(R.string.msg_add_to_favorites),this::pin);
        favorite.setTextSize(25);favorite.setEnabled(false);ui.bar.addView(favorite);
        pinLabel(entry.favorite());
        ui.root.removeView(ui.scroll);
        LinearLayout nav=ui.row();ui.root.addView(nav);
        for(int i=0;i<4;i++){
            int tab=i;
            Button b=ui.button(TABS[i],TABS[i],()->pager.setCurrentItem(tab,true));
            b.setTextSize(14);b.setPadding(0,0,0,0);
            b.setMaxLines(1);b.setAutoSizeTextTypeUniformWithConfiguration(10,15,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            nav.addView(b,new LinearLayout.LayoutParams(0,dp(46),i==2?1.14f:i==3?.88f:1f));tabs[i]=b;
            ScrollView scroll=new ScrollView(ui);scroll.setFillViewport(true);pages[i]=scroll;
            LinearLayout panel=ui.column();content[i]=panel;
            panel.setPadding(dp(16),dp(10),dp(16),dp(26));scroll.addView(panel);
            scroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->offsets[tab]=y);
        }
        FrameLayout rail=new FrameLayout(ui);
        View marker=new View(ui);marker.setBackground(ui.shape(ui.colors.accent,2));
        rail.addView(marker,new FrameLayout.LayoutParams(dp(54),dp(3)));
        ui.root.addView(rail,new LinearLayout.LayoutParams(-1,dp(3)));divider(ui.root);
        pager=new ViewPager(ui);pager.setOffscreenPageLimit(3);
        pager.setAdapter(new PagerAdapter(){
            public int getCount(){return 4;}
            public boolean isViewFromObject(View view,Object item){return view==item;}
            public Object instantiateItem(ViewGroup parent,int i){parent.addView(pages[i]);return pages[i];}
            public void destroyItem(ViewGroup parent,int i,Object item){parent.removeView((View)item);}
        });
        pager.setCurrentItem(current,false);
        pager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener(){
            @Override public void onPageScrolled(int i,float progress,int pixels){
                Button left=tabs[i],right=tabs[Math.min(i+1,3)];
                float x=left.getLeft()+left.getWidth()*.5f;
                marker.setTranslationX(x+(right.getLeft()+right.getWidth()*.5f-x)*progress-dp(27));
            }
            @Override public void onPageSelected(int i){select(i);}
        });
        ui.root.addView(pager,new LinearLayout.LayoutParams(-1,0,1));
        film=null;stats=null;select(current);
        ui.load(()->{
            ExerciseStats data=ExerciseStats.load(ui.store,entry,ui.pounds);
            String key=entry.own()||!entry.id().startsWith("cap:")?null:entry.id().substring(4);
            return new Data(data,key==null?null:ExerciseFilm.guide(ui,key));
        },data->{
            stats=data.stats;entry=stats.exercise;title.setText(Lang.exercise(entry));
            favorite.setEnabled(true);pinLabel(entry.favorite());
            about(data.guide);history(0);charts();records();
            for(int i=0;i<4;i++)if(offsets[i]>0){
                int y=offsets[i];ScrollView target=pages[i];target.post(()->target.scrollTo(0,y));
            }
        });
    }
    private void select(int i){
        if(current!=i)ui.haptics.play("tap");
        current=i;ui.scroll=pages[i];ui.body=content[i];
        for(int j=0;j<4;j++){
            tabs[j].setTextColor(i==j?ui.colors.accent:ui.colors.muted);
            tabs[j].setTypeface(ui.colors.body,i==j?Typeface.BOLD:Typeface.NORMAL);
            tabs[j].setSelected(i==j);
        }
        if(film!=null)film.active(i==0);
    }
    private void pinLabel(boolean value){
        pinned=value;favorite.setText(value?"★":"☆");favorite.setTextColor(value?ui.colors.accent:ui.colors.ink);
        favorite.setContentDescription(value?Lang.s(R.string.msg_remove_from_favorites):Lang.s(R.string.msg_add_to_favorites));
    }
    private void pin(){
        Exercise item=new Exercise(entry.id(),entry.definition(),entry.name(),entry.equipment(),
                entry.primary(),entry.secondary(),entry.profile(),entry.rest(),entry.own(),pinned);
        ui.run(()->ui.store.favorite(item),()->{pinLabel(!pinned);ui.haptics.play("tap");},favorite);
    }
    private void preference(String key,boolean next){
        ui.run(()->ui.store.preferenceSet(key+entry.id(),next?"1":"0"),this::show,null);
    }
    private void about(String[] guide){
        LinearLayout panel=content[0];
        if(guide!=null){
            film=new ExerciseFilm(ui,guide[0],false);panel.addView(film);film.active(current==0);
            TextView step=ui.text(guide[1],16,ui.colors.ink);
            step.setPadding(0,dp(14),0,0);step.setLineSpacing(dp(2),1);panel.addView(step);
            TextView extra=ui.text(guide[2],16,ui.colors.ink);
            extra.setPadding(0,dp(6),0,0);panel.addView(extra);extra.setVisibility(more?View.VISIBLE:View.GONE);
            Button moreButton=ui.button(more?Lang.s(R.string.msg_show_less):Lang.s(R.string.msg_show_more),Lang.s(R.string.msg_instructions),null);
            moreButton.setClickable(true);moreButton.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);moreButton.setPadding(0,0,0,0);
            moreButton.setTextColor(ui.colors.accent);moreButton.setOnClickListener(v->{
                more=!more;extra.setVisibility(more?View.VISIBLE:View.GONE);moreButton.setText(more?Lang.s(R.string.msg_show_less):Lang.s(R.string.msg_show_more));
            });
            panel.addView(moreButton);divider(panel);
        }
        pair(panel,Lang.s(R.string.msg_target),Lang.muscles(entry.primary()),ui.colors.accent);
        if(!entry.secondary().isEmpty())pair(panel,Lang.s(R.string.msg_secondary_muscles),Lang.muscles(entry.secondary()),ui.colors.ink);
        pair(panel,Lang.s(R.string.msg_equipment),Lang.label(entry.equipment()),ui.colors.ink);
        pair(panel,Lang.s(R.string.msg_tracking),Lang.label(entry.profile().label),ui.colors.ink);
        divider(panel);
        ui.line(panel,Lang.s(R.string.msg_rest),"",stats.rest==0?Lang.s(R.string.msg_off_desactive):clock(stats.rest*1000L)+"  ›",()->ui.exerciseForm(entry,()->{
            ui.load(()->ui.store.currentExercise(entry.id()),updated->{entry=updated;show();});
        }));
        if(entry.profile().load)ui.line(panel,Lang.s(R.string.msg_display_unit),"",unit()+"  ⇄",()->preference("detailLb:",!stats.pounds));
        if(entry.profile()==Profile.LOADED&&"Haltères".equals(entry.equipment()))
            ui.line(panel,Lang.s(R.string.msg_weight_entered),"",stats.pair?Lang.s(R.string.msg_per_dumbbell_2):Lang.s(R.string.msg_total),()->preference("pair:",!stats.pair));
        if(entry.own()){
            ui.action(panel,Lang.s(R.string.msg_edit_exercise),false,()->ui.exerciseForm(entry,()->ui.load(
                    ()->ui.store.currentExercise(entry.id()),updated->{entry=updated;show();})));
            ui.action(panel,Lang.s(R.string.msg_archive),false,()->ui.confirm(Lang.s(R.string.msg_archive_exercise),Lang.s(R.string.msg_your_sets_will_be_kept),
                    ()->ui.run(()->ui.store.archiveExercise(entry.id()),ui::back,null)));
        }
    }

    private String unit(){return stats.pounds?"lb":"kg";}
    private String weight(long value){return Measures.weight(value,stats.pounds)+" "+unit();}
    private static String clock(long millis){
        return String.format(Lang.locale(),"%d:%02d",millis/60000,millis/1000%60)
                +(millis%1000==0?"":String.format(Lang.locale(),Lang.english()?".%03d":",%03d",millis%1000));
    }
    String format(Metric metric,long value){
        return switch(metric){
            case TIME,TOTAL_TIME -> clock(value);
            case DISTANCE,TOTAL_DIST -> Measures.format(value,java.math.BigDecimal.valueOf(1000),3)+" m";
            case REPS,COUNT,TOTAL_REPS -> Long.toString(value);
            default -> weight(value);
        };
    }
    private String performance(Set s){
        StringJoiner values=new StringJoiner(" × ");
        if(s.grams()!=null)values.add((stats.profile==Profile.ASSISTED?"−":stats.profile==Profile.WEIGHTED?"+":"")+weight(s.grams()));
        if(s.reps()!=null)values.add(s.reps()+(s.grams()==null?(" "+Lang.s(R.string.msg_reps)):""));
        if(s.millimeters()!=null)values.add(format(Metric.DISTANCE,s.millimeters()));
        if(s.millis()!=null)values.add(clock(s.millis()));
        return values.toString();
    }

    private boolean usesRm(){return stats.profile==Profile.LOADED||stats.profile==Profile.WEIGHTED;}
    private String detail(Metric m){
        if(m==Metric.VOLUME)return stats.profile==Profile.WEIGHTED?Lang.s(R.string.msg_added_weight_volume):Lang.s(R.string.msg_total_volume);
        if(m==Metric.LOAD&&stats.profile==Profile.WEIGHTED)return Lang.s(R.string.msg_max_added_weight);
        if(m==Metric.RM&&stats.profile==Profile.WEIGHTED)return Lang.s(R.string.msg_estimated_1rm_bodyweight_load);
        if(m==Metric.RM&&stats.pair)return Lang.s(R.string.msg_estimated_1rm_per_hand);
        return Lang.label(m.title);
    }
    private void openSession(Row r){ui.open(()->ui.workout(r.id()));}
    private void history(int start){
        LinearLayout box=content[1];
        if(stats.sessions.isEmpty()){box.addView(ui.text(Lang.s(R.string.msg_no_workouts_logged),16,ui.colors.muted));return;}
        int n=stats.sessions.size(),end=Math.min(n,limit);
        for(int i=start;i<end;i++){
            Session session=stats.sessions.get(n-1-i);Row r=session.first;
            LinearLayout block=ui.card(box);
            block.setOnClickListener(v->openSession(r));
            block.setBackground(ui.buttonBackground(ui.colors.surface));
            LinearLayout top=ui.row();
            top.addView(label(r.name(),18,ui.colors.ink),flex());top.addView(ui.text("›",22,ui.colors.accent));block.addView(top);
            String time=Instant.ofEpochMilli(r.started()).atZone(ZoneId.of(r.zone())).format(HOUR);
            block.addView(ui.text(r.day().format(DATE)+"  ·  "+time,14,ui.colors.muted));
            if(!r.note().isEmpty())block.addView(ui.text(r.note(),14,ui.colors.ink));
            LinearLayout header=ui.row();header.setPadding(0,dp(9),0,dp(4));
            header.addView(label(stats.pair?Lang.s(R.string.msg_sets_per_hand):Lang.s(R.string.msg_sets),13,ui.colors.muted),flex());
            if(usesRm())header.addView(label(Lang.s(R.string.msg_est_1rm)+unit()+")",13,ui.colors.muted));
            block.addView(header);divider(block);
            int index=0;String lastItem="";
            for(Line line:session.lines){
                Row row=line.source();
                if(!row.item().equals(lastItem)){
                    if(!row.itemNote().isEmpty())block.addView(ui.text(row.itemNote(),14,ui.colors.muted));
                    lastItem=row.item();index=0;
                }
                LinearLayout table=ui.row();table.setMinimumHeight(dp(31));
                table.addView(ui.text(String.valueOf(++index),14,ui.colors.muted),new LinearLayout.LayoutParams(dp(23),-2));
                String value=performance(row.set());
                if(row.kind()!=Kind.WORK)value+=" · "+Lang.label(row.kind().toString());
                table.addView(ui.text(value,15,ui.colors.ink),flex());
                if(usesRm())table.addView(ui.text(line.estimate()==null?"—":Measures.weight(line.estimate(),stats.pounds),15,ui.colors.ink));
                block.addView(table);
                if(!line.records().isEmpty()){
                    StringJoiner names=new StringJoiner(" · ");for(Metric m:line.records())names.add(Lang.label(m.shortName));
                    TextView mark=label("★  "+names,12,ui.colors.accent);mark.setPadding(dp(23),0,0,dp(4));block.addView(mark);
                }
            }
        }
        if(end<n){
            Button b=ui.action(box,Lang.s(R.string.msg_show_more_voir_plus),false,null);
            b.setOnClickListener(v->{box.removeView(b);limit+=12;history(end);});
        }
    }
    private void charts(){
        LinearLayout box=content[2];box.removeAllViews();
        LinearLayout filters=ui.row();filters.setBackground(ui.shape(ui.colors.surface,14));
        String[] times={Lang.s(R.string.msg_1m),Lang.s(R.string.msg_3m),Lang.s(R.string.msg_6m),Lang.s(R.string.msg_1y),Lang.s(R.string.msg_all_tout)};
        for(int i=0;i<times.length;i++){
            int index=i;
            Button b=ui.button(times[i],times[i],()->{
                if(period==index)return;
                ui.haptics.play("tap");period=index;charts();
            });
            b.setTextSize(14);b.setSelected(i==period);
            if(i==period){b.setTextColor(ui.colors.accent);b.setBackground(ui.shape(ui.colors.tint,14));}
            filters.addView(b,flex());
        }
        box.addView(filters);
        LocalDate since=period==4?LocalDate.MIN:LocalDate.now().minusMonths(new int[]{1,3,6,12}[period]);
        for(Metric m:stats.charts){
            LinearLayout row=ui.row();row.setPadding(0,dp(13),0,dp(4));
            row.addView(label(detail(m),15,ui.colors.ink),flex());
            TextView value=label("",15,ui.colors.accent);row.addView(value);box.addView(row);
            ExercisePlot plot=new ExercisePlot(ui,stats.sessions,since,m,v->format(m,v),value);
            if(plot.empty())box.addView(ui.text(Lang.s(R.string.msg_no_data),14,ui.colors.muted));
            else box.addView(plot,new LinearLayout.LayoutParams(-1,dp(122)));
            divider(box);
        }
    }
    private void performanceRow(LinearLayout box,String index,String actual,String predicted,boolean header){
        LinearLayout row=ui.row();row.setPadding(0,dp(6),0,dp(6));
        row.addView(ui.text(index,14,ui.colors.muted),new LinearLayout.LayoutParams(dp(48),-2));
        row.addView(ui.text(actual,header?13:15,header?ui.colors.muted:ui.colors.ink),flex());
        row.addView(ui.text(predicted,header?13:15,header?ui.colors.muted:ui.colors.accent));box.addView(row);
    }
    private void records(){
        LinearLayout box=content[3];
        for(Metric m:stats.charts){
            if(m==Metric.COUNT||m.name().startsWith("TOTAL"))continue;
            Best b=stats.best.get(m);
            pair(box,m==Metric.VOLUME?Lang.s(R.string.msg_max_set_volume):detail(m),b==null?"—":format(m,b.value()),ui.colors.accent);
        }
        if(!stats.best.isEmpty()){
            LinearLayout log=ui.column();
            Button expand=ui.action(box,Lang.s(R.string.msg_record_history),false,null);box.addView(log);
            expand.setOnClickListener(v->{
                if(log.getChildCount()>0){log.removeAllViews();expand.setText(Lang.s(R.string.msg_record_history));return;}
                expand.setText(Lang.s(R.string.msg_record_history_historique_des_r));
                for(int i=stats.sessions.size()-1;i>=0;i--){
                    Session session=stats.sessions.get(i);
                    for(Line line:session.lines)if(!line.records().isEmpty()){
                        StringJoiner names=new StringJoiner(" · ");for(Metric m:line.records())names.add(Lang.label(m.shortName));
                        Row r=line.source();
                        ui.line(log,performance(r.set()),r.day().format(DATE)+" · "+names,"›",()->openSession(r));
                    }
                }
            });
        }
        divider(box);
        if(stats.profile.load){
            LinearLayout row=ui.row();
            row.addView(label(stats.pair?Lang.s(R.string.msg_per_dumbbell):stats.profile==Profile.ASSISTED?Lang.s(R.string.msg_assistance):Lang.s(R.string.msg_performance),18,ui.colors.ink),flex());
            row.addView(ui.button("ⓘ",Lang.s(R.string.msg_how_performance_is_calculated),()->new AlertDialog.Builder(ui)
                    .setTitle(Lang.s(R.string.msg_performance))
                    .setMessage(Lang.s(R.string.msg_actual_best_set_with_at_least_this_many_reps)
                        +(usesRm()?Lang.s(R.string.msg_n_nbrzycki_weight_36_37_reps_for_210_reps_es):"")
                        +(stats.pair?Lang.s(R.string.msg_n_nsets_and_1rm_per_hand_max_weight_and_volu):"")
                        +(stats.profile==Profile.WEIGHTED?Lang.s(R.string.msg_n_nvolume_includes_added_weight_only_1rm_use):""))
                    .setPositiveButton(Lang.s(R.string.msg_close),null).show()));
            box.addView(row);
            boolean predict=stats.profile==Profile.LOADED;
            performanceRow(box,Lang.s(R.string.msg_reps_rep),Lang.s(R.string.msg_actual),predict?Lang.s(R.string.msg_estimate):"",true);
            for(int i=1;i<=12;i++){
                Best b=stats.byReps[i];Long projection=stats.projected(i);
                String actual=b==null?"—":weight(b.value())+" × "+b.row().set().reps();
                if(b!=null)actual+="\n"+b.row().day().format(DATE);
                performanceRow(box,""+i,actual,predict?(projection==null?"—":weight(projection)):"",false);
            }
            divider(box);
        }
        heading(box,Lang.s(R.string.msg_totals));
        for(Metric m:new Metric[]{Metric.TOTAL_REPS,Metric.VOLUME,Metric.TOTAL_TIME,Metric.TOTAL_DIST,Metric.COUNT}){
            Long value=stats.totals.get(m);
            if(value!=null)pair(box,detail(m),format(m,value),ui.colors.ink);
        }
        pair(box,Lang.s(R.string.msg_workouts_seances),String.valueOf(stats.sessions.size()),ui.colors.ink);
    }
}
