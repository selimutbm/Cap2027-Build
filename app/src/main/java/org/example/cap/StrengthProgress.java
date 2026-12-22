package org.example.cap;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import org.example.cap.strength.data.StrengthAnalytics;
import org.example.cap.strength.data.StrengthAnalytics.Day;
import org.example.cap.strength.data.StrengthAnalytics.Muscle;
import org.example.cap.strength.data.StrengthAnalytics.Record;
import org.example.cap.strength.data.StrengthAnalytics.Report;
import org.example.cap.strength.data.StrengthAnalytics.Sample;
import org.example.cap.strength.data.StrengthStore;
import org.example.cap.strength.data.StrengthStore.*;
import org.example.cap.strength.domain.Measures;
import org.example.cap.strength.domain.TrainingMetrics;
import org.example.cap.strength.domain.TrainingMetrics.Summary;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

final class StrengthProgress {
    private StrengthProgress(){}

    static java.util.Set<Integer> calendar(StrengthStore store,String exercise,YearMonth month) {
        return StrengthAnalytics.calendar(store,exercise,month);
    }
    static List<Entry> day(StrengthStore store,String exercise,LocalDate day) {
        return StrengthAnalytics.day(store,exercise,day);
    }

    static int records(StrengthStore store,Workout w){
        int count=0;
        java.util.Set<String> exercises=new java.util.HashSet<>();
        for(Item item:w.items())if(exercises.add(item.exercise().id())){
            count+=(int)StrengthAnalytics.report(store,item.exercise().id(),null,null).records().stream()
                .filter(r->r.session().equals(w.id())).map(Record::key).distinct().count();
        }
        return count;
    }
    static String volume(Workout w,boolean pounds){
        Summary total=Summary.EMPTY;
        for(Item item:w.items())for(Series line:item.series())
            total=total.plus(TrainingMetrics.summarize(line.checked(),line.kind(),item.exercise().profile(),line.actual()));
        return total.maxLoad()==null?total.sets()+" "+Lang.quantity(R.plurals.sets,total.sets()):mass(total.volume(),pounds);
    }
    static String summary(Workout workout,boolean pounds) {
        long checked=workout.items().stream().flatMap(i->i.series().stream()).filter(Series::checked).count();
        String volume=volume(workout,pounds);
        String sets=checked+" "+Lang.quantity(R.plurals.sets,checked);
        return sets+(volume.equals(sets)?"":" · "+volume);
    }
    private static String metrics(Summary stats,boolean pounds){
        if(stats.maxLoad()!=null)return mass(stats.volume(),pounds);
        if(stats.distance()>0)return stats.distance()/1000+" m";
        if(stats.duration()>0)return stats.duration()/1000+" s";
        return stats.reps()+(" "+Lang.s(R.string.msg_reps));
    }
    private static String mass(long grams,boolean pounds){
        return Measures.weight(grams,pounds)+(pounds?" lb":" kg");
    }

    static void render(StrengthActivity ui,String exercise) {
        ui.layout(exercise==null?Lang.s(R.string.msg_progress_progression):Lang.s(R.string.msg_performance));
        ui.bar.addView(ui.button("ⓘ",Lang.s(R.string.msg_calculations),()->new android.app.AlertDialog.Builder(ui)
            .setTitle(Lang.s(R.string.msg_metrics)).setMessage(Lang.s(R.string.msg_training_volume_external_weight_reps_excludi))
            .setPositiveButton(Lang.s(R.string.msg_close),null).show()));
        if(exercise==null)ui.action(ui.body,Lang.s(R.string.msg_choose_exercise),false,
                () -> ui.open(() -> ui.catalogue(e -> ui.showExercise(e,2))));
        Spinner period=ui.choices(new String[]{Lang.s(R.string.msg_1_month),Lang.s(R.string.msg_3_months),Lang.s(R.string.msg_6_months),Lang.s(R.string.msg_all_tout),Lang.s(R.string.msg_this_week),Lang.s(R.string.msg_this_year)});
        ui.body.addView(period);
        LinearLayout result=ui.column();
        ui.body.addView(result);
        ui.action(ui.body,Lang.s(R.string.msg_export_sets_csv),false,() -> ui.exportCsv(exercise));
        if(exercise==null)ui.action(ui.body,Lang.s(R.string.msg_detailed_analysis),false,() -> ui.open(() -> {
            ui.layout(Lang.s(R.string.msg_analysis));
            ui.load(() -> StrengthInsights.analyze(ui,ui.store,ui.pounds),lines -> {
                for(String line:lines){
                    TextView text=ui.text(line,16,ui.colors.ink);
                    text.setPadding(0,ui.dp(10),0,ui.dp(10));ui.body.addView(text);
                }
            });
        }));
        int[] sequence={0};
        ui.onChoice(period,() -> {
            int current=++sequence[0];
            LocalDate now=LocalDate.now();
            int range=period.getSelectedItemPosition();
            LocalDate start=switch(range){
                case 1 -> now.minusMonths(3).plusDays(1);
                case 2 -> now.minusMonths(6).plusDays(1);
                case 3 -> LocalDate.of(1,1,1);
                case 4 -> now.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY));
                case 5 -> now.withDayOfYear(1);
                default -> now.minusMonths(1).plusDays(1);
            };
            long length=java.time.temporal.ChronoUnit.DAYS.between(start,now)+1;
            result.removeAllViews();
            ui.load(() -> {
                Report recent=StrengthAnalytics.report(ui.store,exercise,start.toString(),now.toString());
                Report past=range==3?new Report(new ArrayList<>(),new ArrayList<>(),new java.util.HashMap<>(),new ArrayList<>()):StrengthAnalytics.report(ui.store,exercise,start.minusDays(length).toString(),start.minusDays(1).toString());
                List<Record> records=exercise==null?java.util.Collections.emptyList():StrengthAnalytics.report(ui.store,exercise,null,null).records();
                return new Period(recent,past,records);
            },data -> {
                if(current!=sequence[0])return;
                draw(ui,result,data,start,exercise);
            });
        });
    }

    private record Period(Report recent,Report past,List<Record> records){}
    private static void draw(StrengthActivity ui,LinearLayout target,Period data,LocalDate from,String exercise) {
        Report report=data.recent();
        if(report.days().isEmpty())target.addView(ui.text(Lang.s(R.string.msg_no_workouts_in_this_period),16,ui.colors.muted));
        int now=report.days().stream().mapToInt(Day::sessions).sum(),before=data.past().days().stream().mapToInt(Day::sessions).sum();
        if(now>0||before>0){
            long elapsed=report.days().stream().mapToLong(Day::elapsed).sum()/60_000L;
            target.addView(ui.text(now+(" "+Lang.s(R.string.msg_workouts_seances_alt_alt)+"  ")+elapsed/60+" h "+elapsed%60,23,ui.colors.ink));
            if(now>0)target.addView(ui.text(elapsed/now+(" "+Lang.s(R.string.msg_min_workout))+(before>0?"   ·   "+(now>before?"+":"")+(now-before)+(" "+Lang.s(R.string.msg_workouts_vs_last_period)):""),14,ui.colors.muted));
        }
        Summary stats=Summary.EMPTY;
        for(Day day:report.days())stats=stats.plus(day.summary());
        if(stats.sets()>0)target.addView(ui.text(stats.sets()+(" "+Lang.s(R.string.msg_sets_series_alt)+"  ")+metrics(stats,ui.pounds),17,ui.colors.accent));
        if(!report.days().isEmpty())chart(ui,target,report,exercise!=null);
        if(exercise==null&&!report.muscles().isEmpty()){
            LinearLayout muscles=ui.card(target);
            muscles.addView(ui.text(Lang.s(R.string.msg_muscle_breakdown),19,ui.colors.ink));
            for(Map.Entry<String,Muscle> entry:report.muscles().entrySet()){
                Muscle m=entry.getValue();
                LinearLayout row=ui.row();
                row.setPadding(0,ui.dp(5),0,ui.dp(5));
                row.addView(ui.text(Lang.label(entry.getKey()),15,ui.colors.ink),new LinearLayout.LayoutParams(0,-2,1));
                String value=m.sets()>0?String.format(Lang.locale(),Lang.s(R.string.msg_1f_sets),m.sets()):"";
                if(m.secondarySets()>0)value+=(value.isEmpty()?"":"  ·  ")+m.secondarySets()+(" "+Lang.s(R.string.msg_indirect));
                row.addView(ui.text(value,14,m.sets()>0?ui.colors.accent:ui.colors.muted));
                muscles.addView(row);
            }
        }
        if(!data.records().isEmpty()){
            LinearLayout records=ui.card(target);
            records.addView(ui.text(Lang.s(R.string.msg_record_history_historique_des_r_alt),19,ui.colors.ink));
            recordPage(ui,records,data.records(),data.records().size());
        }
    }
    private static void recordPage(StrengthActivity ui,LinearLayout target,List<Record> records,int end){
        int start=Math.max(0,end-25);
        for(int i=end-1;i>=start;i--){
            Record force=records.get(i);
            ui.action(target,force.day()+" · "+recordLabel(force.key())+" · "+metricValue(force.key(),force.value(),ui.pounds),
                    false,() -> ui.open(() -> ui.workout(force.session())));
        }
        if(start>0){
            android.widget.Button more=ui.action(target,Lang.s(R.string.msg_previous_records),false,null);
            more.setOnClickListener(v -> {target.removeView(more);recordPage(ui,target,records,start);});
        }
    }
    private static String recordLabel(String key) {
        if(key.startsWith("repsAt:"))return (Lang.s(R.string.msg_reps_at_rep_a)+" ")+Measures.weight(Long.parseLong(key.substring(7)),false)+" kg";
        return switch(key){
            case "week" -> Lang.s(R.string.msg_workouts_week);
            case "month" -> Lang.s(R.string.msg_workouts_month);
            case "load" -> Lang.s(R.string.msg_weight_charge);
            case "added" -> Lang.s(R.string.msg_added_weight);
            case "addedVolume" -> Lang.s(R.string.msg_added_volume);
            case "volume" -> Lang.s(R.string.msg_training_volume_volume_charge);
            case "bodyVolume" -> Lang.s(R.string.msg_bodyweight_volume);
            case "totalVolume" -> Lang.s(R.string.msg_total_volume);
            case "actual1rm" -> Lang.s(R.string.msg_actual_1rm);
            case "epley" -> Lang.s(R.string.msg_estimated_1rm_epley);
            case "brzycki" -> Lang.s(R.string.msg_estimated_1rm_brzycki);
            case "assistance" -> Lang.s(R.string.msg_least_assistance);
            case "reps" -> Lang.s(R.string.msg_reps_repetitions);
            case "distance" -> Lang.s(R.string.msg_distance);
            case "time" -> Lang.s(R.string.msg_duration);
            default -> Lang.s(R.string.msg_workouts_seances);
        };
    }
    private static String metricValue(String key,long value,boolean pounds) {
        if(key.startsWith("repsAt:"))return Long.toString(value);
        return switch(key){
            case "reps","sessions","month","week" -> Long.toString(value);
            case "time" -> Measures.format(value,java.math.BigDecimal.valueOf(1000),2)+" s";
            case "distance" -> Measures.format(value,java.math.BigDecimal.valueOf(1000),2)+" m";
            default -> mass(value,pounds)+(key.toLowerCase(Locale.ROOT).contains("volume")?(" "+Lang.s(R.string.msg_reps_rep_alt)):"");
        };
    }

    private static void chart(StrengthActivity ui,LinearLayout target,Report report,boolean exercise) {
        Map<String,TreeMap<String,Long>> series=new java.util.LinkedHashMap<>();
        for(Day day:report.days()){
            series.computeIfAbsent("sessions",key -> new TreeMap<>()).put(day.date(),(long)day.sessions());
            if(day.summary().maxLoad()!=null)series.computeIfAbsent("volume",key -> new TreeMap<>()).put(day.date(),day.summary().volume());
        }
        if(!exercise)for(Day day:report.days()){
            LocalDate d=LocalDate.parse(day.date());
            series.computeIfAbsent("week",key->new TreeMap<>()).merge(d.with(java.time.DayOfWeek.MONDAY).toString(),(long)day.sessions(),Long::sum);
            series.computeIfAbsent("month",key->new TreeMap<>()).merge(d.withDayOfMonth(1).toString(),(long)day.sessions(),Long::sum);
        }
        if(exercise)for(Sample sample:report.samples()) {
            if(!TrainingMetrics.effective(true,sample.kind(),sample.profile(),sample.values()))continue;
            TrainingMetrics.performances(sample.profile(),sample.values()).forEach((key,value) -> {
                if(key.equals("volume"))return;
                series.computeIfAbsent(key,metric -> new TreeMap<>()).merge(sample.day(),value,
                        key.equals("assistance")?Math::min:Math::max);
            });
        }
        LinearLayout card=ui.card(target);
        // Prefer a quantitative series to a flat one-session-per-day curve.
        String first=exercise&&series.containsKey("load")?"load":series.containsKey("volume")?"volume":"sessions";
        List<String> keys=new ArrayList<>(series.keySet());
        keys.remove(first);keys.add(0,first);
        Spinner metric=ui.choices(keys.stream().map(StrengthProgress::recordLabel).toArray(String[]::new));
        card.addView(metric);
        TextView value=ui.text("",16,ui.colors.ink);
        card.addView(value);
        Plot plot=new Plot(ui);plot.setTag("workout-chart");
        card.addView(plot,new LinearLayout.LayoutParams(-1,ui.dp(156)));
        SeekBar selector=new SeekBar(ui);
        selector.setContentDescription(Lang.s(R.string.msg_select_a_chart_point));
        selector.setProgressTintList(android.content.res.ColorStateList.valueOf(ui.colors.accent));
        selector.setThumbTintList(android.content.res.ColorStateList.valueOf(ui.colors.accent));
        card.addView(selector);
        ui.onChoice(metric,() -> {
            String key=keys.get(Math.max(0,metric.getSelectedItemPosition()));
            List<Map.Entry<String,Long>> points=new ArrayList<>(series.get(key).entrySet());
            long change=points.get(points.size()-1).getValue()-points.get(0).getValue();
            String delta=points.size()<2||change==0?"":"   ·   "+(change>0?"+":"−")+metricValue(key,Math.abs(change),ui.pounds);
            Consumer<Integer> show=index -> {
                Map.Entry<String,Long> sample=points.get(index);
                value.setText(StrengthActivity.shortDate(sample.getKey())+" · "+metricValue(key,sample.getValue(),ui.pounds)+(index==points.size()-1?delta:""));
            };
            selector.setOnSeekBarChangeListener(null);
            selector.setMax(points.size()-1);
            selector.setProgress(points.size()-1);
            plot.set(points,selector::setProgress);
            selector.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                @Override public void onProgressChanged(SeekBar bar,int progress,boolean user) {plot.select(progress);show.accept(progress);}
                @Override public void onStartTrackingTouch(SeekBar bar){}
                @Override public void onStopTrackingTouch(SeekBar bar){}
            });
            show.accept(points.size()-1);
        });
    }

    private static final class Plot extends View {
        private final StrengthActivity ui;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private List<Map.Entry<String,Long>> points=java.util.Collections.emptyList();
        private long first,last,maximum;
        private long[] days;
        private int selected;
        private Consumer<Integer> action;
        Plot(StrengthActivity ui){super(ui);this.ui=ui;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void set(List<Map.Entry<String,Long>> values,Consumer<Integer> action){
            this.points=values;this.action=action;selected=points.size()-1;
            days=values.stream().mapToLong(p->LocalDate.parse(p.getKey()).toEpochDay()).toArray();
            first=date(0);last=date(selected);maximum=1;
            for(Map.Entry<String,Long> p:values)maximum=Math.max(maximum,p.getValue());
            invalidate();
        }
        void select(int point){if(selected!=point){selected=point;ui.haptics.play("tap");invalidate();}}
        private long date(int i){return days[i];}
        private float x(int i){
            int pad=ui.dp(8);
            return first==last?getWidth()/2f:pad+(getWidth()-2*pad)*(date(i)-first)/(float)(last-first);
        }
        private float y(int i){return getHeight()-ui.dp(16)-(getHeight()-ui.dp(32))*points.get(i).getValue()/(float)maximum;}
        @Override public void onDraw(Canvas canvas){
            super.onDraw(canvas);
            paint.setColor(ui.colors.line);paint.setStrokeWidth(ui.dp(1));
            canvas.drawLine(0,getHeight()-ui.dp(16),getWidth(),getHeight()-ui.dp(16),paint);
            if(!points.isEmpty()){
                paint.setTextSize(ui.dp(11));paint.setTypeface(ui.colors.body);paint.setColor(ui.colors.muted);
                paint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(StrengthActivity.shortDate(points.get(0).getKey()),0,getHeight()-1,paint);
                if(points.size()>1){
                    paint.setTextAlign(Paint.Align.RIGHT);
                    canvas.drawText(StrengthActivity.shortDate(points.get(points.size()-1).getKey()),getWidth(),getHeight()-1,paint);
                }
            }
            paint.setColor(ui.colors.accent);paint.setStrokeWidth(ui.dp(2));
            for(int i=1;i<points.size();i++)canvas.drawLine(x(i-1),y(i-1),x(i),y(i),paint);
            for(int i=0;i<points.size();i++)canvas.drawCircle(x(i),y(i),ui.dp(i==selected?5:3),paint);
        }
        @Override public boolean onTouchEvent(MotionEvent event){
            if(points.isEmpty())return false;
            if(event.getAction()==MotionEvent.ACTION_DOWN||event.getAction()==MotionEvent.ACTION_MOVE||
                    event.getAction()==MotionEvent.ACTION_UP){
                int best=0;
                for(int i=1;i<points.size();i++)if(Math.abs(x(i)-event.getX())<Math.abs(x(best)-event.getX()))best=i;
                action.accept(best);
                if(event.getAction()==MotionEvent.ACTION_UP)performClick();
                return true;
            }
            return super.onTouchEvent(event);
        }
        @Override public boolean performClick(){return super.performClick();}
    }

    static void settings(StrengthActivity ui){
        ui.load(() -> new String[]{ui.store.preference("habitLink","1"),ui.store.preference("annualTarget","0")},prefs -> {
            boolean enabled="1".equals(prefs[0]);
            ui.action(ui.body,(Lang.s(R.string.msg_link_to_workout_habit)+" ")+(enabled?Lang.s(R.string.msg_yes):Lang.s(R.string.msg_no)),false,() -> {
                ui.run(() -> {ui.store.preferenceSet("habitLink",enabled?"0":"1");StrengthInsights.syncHabit(ui);},ui::redraw,null);
            });
            ui.action(ui.body,(Lang.s(R.string.msg_annual_target)+" ")+("0".equals(prefs[1])?Lang.s(R.string.msg_none):prefs[1]+(" "+Lang.s(R.string.msg_workouts))),false,() -> {
                EditText count=ui.numeric(Lang.s(R.string.msg_workouts_per_year_0_to_disable),prefs[1],false);
                ui.dialog(Lang.s(R.string.msg_annual_target_objectif_annuel),count,() -> {
                    Integer n=Measures.integer(count.getText().toString());
                    if(n==null||n>2000)throw new IllegalArgumentException(Lang.s(R.string.msg_enter_a_target_between_0_and_2_000));
                    ui.run(() -> ui.store.preferenceSet("annualTarget",n.toString()),ui::redraw,null);
                });
            });
        });
        ui.action(ui.body,Lang.s(R.string.msg_link_a_2027_goal),false,() -> ui.load(() -> StrengthInsights.goals(ui),goals -> {
            String[] options=StrengthActivity.withAll(Lang.s(R.string.msg_none),goals.stream().map(StrengthInsights.Goal::title).toArray(String[]::new));
            new android.app.AlertDialog.Builder(ui).setTitle(Lang.s(R.string.msg_linked_goal)).setItems(options,(dialog,i) ->
                    ui.run(() -> ui.store.preferenceSet("goal",i==0?"":goals.get(i-1).id()),
                            () -> ui.message(i==0?Lang.s(R.string.msg_goal_unlinked):Lang.s(R.string.msg_goal_linked_to_analysis)),null)).show();
        }));
    }
}
