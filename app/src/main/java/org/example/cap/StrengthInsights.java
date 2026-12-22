package org.example.cap;

import android.content.Context;
import android.content.SharedPreferences;
import org.example.cap.strength.data.StrengthAnalytics;
import org.example.cap.strength.data.StrengthAnalytics.Day;
import org.example.cap.strength.data.StrengthAnalytics.Sample;
import org.example.cap.strength.data.StrengthStore;
import org.example.cap.strength.domain.Measures;
import org.example.cap.strength.domain.Measures.Profile;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class StrengthInsights {
    static final String GYM="strength_gym_projection";
    private StrengthInsights(){}

    private static SharedPreferences prefs(Context context){
        return context.getSharedPreferences("cap2027_local",Context.MODE_PRIVATE);
    }

    record Goal(String id,String title,String from,String through){}
    private static JSONObject journal(Context context){
        String raw;
        synchronized(MainActivity.STORE_LOCK){raw=prefs(context).getString("state","{}");}
        try{return new JSONObject(raw);}catch(JSONException bad){return new JSONObject();}
    }

    static List<Goal> goals(Context context){return goals(journal(context));}
    private static List<Goal> goals(JSONObject journal){
        List<Goal> result=new ArrayList<>();
        JSONArray options=journal.optJSONArray("goals");
        if(options!=null)for(int i=0;i<options.length();i++){
            JSONObject row=options.optJSONObject(i);
            if(row!=null&&!row.optString("id").isEmpty()&&!Lang.predefined("goal/"+row.optString("id"),row.optString("title")).isEmpty())
                result.add(new Goal(row.optString("id"),Lang.predefined("goal/"+row.optString("id"),row.optString("title")),row.optString("startDate"),row.optString("deadline")));
        }
        return result;
    }

    record Week(int count,int target){}
    static Week week(Context context){
        JSONObject journal=journal(context);
        LocalDate monday=LocalDate.now().with(DayOfWeek.MONDAY);
        JSONObject weekly=journal.optJSONObject("habits"),daily=journal.optJSONObject("habitDaily");
        JSONObject targets=journal.optJSONObject("habitTargets");
        int legacy=gym(weekly,monday.toString()),manual=0,extra=0;
        Map<String,Integer> recorded=new HashMap<>();
        for(StrengthStore.Entry entry:StrengthStore.get(context).gymSessions())recorded.merge(entry.day(),1,Integer::sum);
        for(int i=0;i<7;i++){
            String day=monday.plusDays(i).toString();
            int count=gym(daily,day);
            manual+=count;extra+=Math.max(0,recorded.getOrDefault(day,0)-count);
        }
        return new Week(manual+Math.max(legacy,extra),targets==null?3:targets.optInt("gym",3));
    }
    private static int gym(JSONObject rows,String date){
        JSONObject r=rows==null?null:rows.optJSONObject(date);
        return r==null?0:r.optInt("gym");
    }
    static void syncHabit(Context context) {
        StrengthAnalytics.Report report=StrengthAnalytics.report(StrengthStore.get(context),null,null,null);
        Map<String,long[]> totals=new TreeMap<>();
        for(Day d:report.days()){
            long[] m=totals.computeIfAbsent(d.date().substring(0,7),key->new long[3]);
            m[0]+=d.sessions();m[1]+=d.elapsed();m[2]+=d.summary().volume();
        }
        Map<String,Map<String,Number>> months=new TreeMap<>();
        totals.forEach((key,v)->{
            Map<String,Number> row=new HashMap<>();
            row.put("sessions",v[0]);row.put("minutes",v[1]/60000);row.put("kg",v[2]/1000.0);
            months.put(key,row);
        });
        prefs(context).edit().putString("lift_months",new JSONObject(months).toString()).apply();
        synchronized(MainActivity.STORE_LOCK){
            StrengthStore store=StrengthStore.get(context);
            Map<String,Integer> counts=new TreeMap<>();
            if("1".equals(store.preference("habitLink","1")))
                for(StrengthStore.Entry entry:store.gymSessions())counts.merge(entry.day(),1,Integer::sum);
            String projection=new JSONObject(counts).toString();
            SharedPreferences preferences=prefs(context);
            if(!projection.equals(preferences.getString(GYM,"{}"))&&!preferences.edit().putString(GYM,projection).commit())
                android.util.Log.w("Cap2027","Habit projection will be refreshed at next start");
        }
        GoalsWidget.updateAll(context);
    }

    static List<String> analyze(Context context,StrengthStore store,boolean pounds) {
        LocalDate today=LocalDate.now(), recent=today.minusDays(27), prior=recent.minusDays(28);
        JSONObject journal=journal(context);
        StrengthAnalytics.Report report=StrengthAnalytics.report(store,null,prior.toString(),today.toString());
        int now=0,before=0,currentWeek=0;
        Set<LocalDate> activeWeeks=new HashSet<>();
        LocalDate monday=today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        long recentVolume=0,priorVolume=0;
        for(Day day:report.days()){
            LocalDate date=LocalDate.parse(day.date());
            if(date.isBefore(recent)){before+=day.sessions();priorVolume+=day.summary().volume();}
            else {
                now+=day.sessions();recentVolume+=day.summary().volume();
                activeWeeks.add(date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)));
            }
            if(!date.isBefore(monday))currentWeek+=day.sessions();
        }
        List<StrengthStore.Entry> history=store.gymSessions();
        int annual=0;
        for(StrengthStore.Entry session:history)
            if(session.day().startsWith(Integer.toString(today.getYear())))annual++;
        int target=Integer.parseInt(store.preference("annualTarget","0"));
        List<String> result=new ArrayList<>();
        result.add((Lang.s(R.string.msg_28_days)+" ")+now+(" "+Lang.s(R.string.msg_workouts_vs)+" ")+before+(" "+Lang.s(R.string.msg_in_the_previous_28_days)));
        if(now>0&&before>0)result.add((Lang.s(R.string.msg_training_volume)+" ")+Measures.weight(recentVolume,pounds)+(" "+Lang.s(R.string.msg_vs_contre)+" ")+
                Measures.weight(priorVolume,pounds)+(pounds?(" "+Lang.s(R.string.msg_lb_reps)):(" "+Lang.s(R.string.msg_kg_reps))));
        result.add((Lang.s(R.string.msg_consistency_regularite)+" ")+activeWeeks.size()+(" "+Lang.s(R.string.msg_weeks_with_workouts_since)+" ")+recent+Lang.s(R.string.msg_including_this_week));
        result.add((Lang.s(R.string.msg_year)+" ")+today.getYear()+" · "+annual+(target>0?" / "+target:"")+(" "+Lang.s(R.string.msg_workouts_seances_alt)));
        JSONObject targets=journal.optJSONObject("habitTargets");
        result.add((Lang.s(R.string.msg_this_week_cette_semaine)+" ")+currentWeek+(" "+Lang.s(R.string.msg_workouts_logged_workout_target)+" ")+(targets==null?3:targets.optInt("gym",3))+".");
        String goalId=store.preference("goal","");
        for(Goal goal:goals(journal))if(goal.id().equals(goalId)){
            if(goal.from().matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")){
                long sessions=history.stream().filter(s -> s.day().compareTo(goal.from())>=0)
                        .filter(s -> goal.through().isEmpty()||s.day().compareTo(goal.through())<=0).count();
                result.add(goal.title()+" · "+sessions+(" "+Lang.s(R.string.msg_workouts_during_the_goal_period)));
            }else result.add(goal.title()+(" "+Lang.s(R.string.msg_no_tracking_period_set)));
            break;
        }
        Map<String,TreeMap<String,Performance>> comparable=performance(report.samples());
        TreeMap<String,Performance> selected=null;
        for(TreeMap<String,Performance> entry:comparable.values())
            if(selected==null||entry.size()>selected.size())selected=entry;
        if(selected==null||selected.size()<4){
            result.add(Lang.s(R.string.msg_progress_log_at_least_four_comparable_days_f));
            return result;
        }
        List<Performance> window=new ArrayList<>(selected.values());
        Performance first=window.get(0),last=window.get(window.size()-1);
        result.add(last.name()+" · "+first.reps()+(" "+Lang.s(R.string.msg_reps_at)+" ")+
                Measures.weight(first.grams(),pounds)+(pounds?" lb":" kg")+" → "+last.reps()+(" "+Lang.s(R.string.msg_at)+" ")+
                Measures.weight(last.grams(),pounds)+(pounds?" lb":" kg")+(" "+Lang.s(R.string.msg_of)+" ")+window.size()+(" "+Lang.s(R.string.msg_comparable_days)));
        int n=window.size();
        Performance a=window.get(n-1),b=window.get(n-2),c=window.get(n-3);
        if(a.grams()==b.grams()&&b.grams()==c.grams()&&a.reps()==b.reps()&&b.reps()==c.reps()){
            if(a.reserve()&&b.reserve()){
                result.add(Lang.s(R.string.msg_progressive_overload_if_your_form_stays_cons));
            }else result.add(Lang.s(R.string.msg_possible_plateau_three_similar_sessions_in_a));
        }
        Map<String,Double> weights=bodyWeights(journal.optJSONArray("weight"));
        Map<String,double[]> nutrition=nutrition(journal.optJSONObject("nutrition"));
        List<Double> wx=new ArrayList<>(),wy=new ArrayList<>(), nx=new ArrayList<>(),ny=new ArrayList<>();
        double[] macros=new double[4];
        for(Performance p:window) {
            double output=(double)p.grams()*p.reps();
            Double weight=weights.get(p.date());
            if(weight!=null){wx.add(weight);wy.add(output);}
            double[] day=nutrition.get(p.date());
            if(day!=null){nx.add(day[0]);ny.add(output);for(int i=0;i<4;i++)macros[i]+=day[i];}
        }
        result.add(association(Lang.s(R.string.msg_weight_and_performance),wx,wy));
        result.add(association(Lang.s(R.string.msg_calories_and_performance),nx,ny));
        if(!nx.isEmpty())result.add(String.format(Lang.locale(),
                Lang.s(R.string.msg_daily_averages_0f_kcal_0f_g_protein_0f_g_car),
                macros[0]/nx.size(),macros[1]/nx.size(),macros[2]/nx.size(),macros[3]/nx.size(),nx.size(),window.size()));
        return result;
    }

    private record Performance(String date,String name,long grams,int reps,boolean reserve){}
    private static Map<String,TreeMap<String,Performance>> performance(List<Sample> samples) {
        Map<String,TreeMap<String,Performance>> result=new LinkedHashMap<>();
        for(Sample sample:samples) {
            if(sample.profile()!=Profile.LOADED||sample.kind()!=Measures.Kind.WORK||sample.values().grams()==null
                    ||sample.values().grams()<=0||sample.values().reps()==null||sample.values().reps()<1)continue;
            Integer rir=sample.values().rir(),rpe=sample.values().rpeTenths();
            Performance s=new Performance(sample.day(),Lang.exercise(sample.exercise(),sample.title()),sample.values().grams(),sample.values().reps(),
                    rir!=null?rir>=2:rpe!=null&&rpe<=80);
            result.computeIfAbsent(sample.exercise(),key -> new TreeMap<>()).merge(s.date(),s,
                    (a,b) -> a.grams()*a.reps()>=b.grams()*b.reps()?a:b);
        }
        return result;
    }
    private static Map<String,Double> bodyWeights(JSONArray rows){
        Map<String,Double> weights=new HashMap<>();
        if(rows!=null)for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null)continue;
            double kg=row.optDouble("value");
            if(Double.isFinite(kg)&&kg>0)weights.put(row.optString("date"),kg);
        }
        return weights;
    }
    private static Map<String,double[]> nutrition(JSONObject root) {
        Map<String,double[]> results=new HashMap<>();
        JSONArray rows=root==null?null:root.optJSONArray("entries");
        if(rows==null)return results;
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null)continue;
            JSONArray values=row.optJSONArray("values");
            double quantity=row.optDouble("quantity");
            if(values==null||values.length()!=4||!Double.isFinite(quantity)||quantity<=0)continue;
            double scale=quantity/("portion".equals(row.optString("unit"))?1:100);
            double[] total=results.computeIfAbsent(row.optString("date"),key -> new double[4]);
            for(int j=0;j<4;j++)total[j]+=values.optDouble(j,0)*scale;
        }
        return results;
    }
    private static String association(String title,List<Double> x,List<Double> y) {
        int n=x.size();
        if(n<8)return title+" · "+n+(" "+Lang.s(R.string.msg_matched_days_at_least_eight_are_needed_for_c));
        double sx=0,sy=0;
        for(int i=0;i<n;i++){sx+=x.get(i);sy+=y.get(i);}
        double dx=0,dy=0,cov=0;
        for(int i=0;i<n;i++){
            double a=x.get(i)-sx/n,b=y.get(i)-sy/n;dx+=a*a;dy+=b*b;cov+=a*b;
        }
        if(dx==0||dy==0)return title+(" "+Lang.s(R.string.msg_not_enough_variation_over)+" ")+n+(" "+Lang.s(R.string.msg_days_jours_alt));
        return String.format(Lang.locale(),Lang.s(R.string.msg_s_r_2f_across_d_matched_days_correlation_onl),title,cov/Math.sqrt(dx*dy),n);
    }
}
