package org.example.cap;

import android.content.Context;
import android.content.SharedPreferences;
import org.example.cap.strength.data.StrengthStore;
import org.json.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static org.example.cap.Lang.s;

/** One read-only projection per refresh, shared by every size and widget. */
final class WidgetData {
    record Metric(String label,String value,String hint,String route,double fraction,double[] trend,int color){}
    record Goal(String id,String title,double score,boolean done,String milestone,String due){}
    record Item(String key,String title){}
    final LocalDate today=LocalDate.now();
    final List<Goal> goals=new ArrayList<>();
    final Map<String,Metric> metrics=new LinkedHashMap<>();
    final Map<String,String> plans=new LinkedHashMap<>();
    final boolean light;
    String last="",lastDay="",active="";
    int completed;
    double average;
    private static JSONObject obj(JSONObject parent,String key){
        JSONObject x=parent.optJSONObject(key);return x==null?new JSONObject():x;
    }
    private static List<JSONObject> rows(JSONObject parent,String key){
        List<JSONObject> items=new ArrayList<>();
        JSONArray data=parent.optJSONArray(key);
        if(data!=null)for(int i=0;i<data.length();i++)if(data.optJSONObject(i)!=null)items.add(data.optJSONObject(i));
        return items;
    }
    static JSONObject json(String raw){
        try{return new JSONObject(raw);}catch(JSONException bad){return new JSONObject();}
    }
    static WidgetData read(Context c,boolean workout){
        SharedPreferences p=c.getSharedPreferences("cap2027_local",0);
        WidgetData d=new WidgetData(c,json(p.getString("state","{}")),json(p.getString(StrengthInsights.GYM,"{}")));
        d.active=p.getString(StrengthRestEffects.ACTIVE,"");
        if(workout)try{
            StrengthStore store=StrengthStore.get(c);
            for(var plan:store.routines())d.plans.put(plan.id(),plan.name());
            var entries=store.history(null,null,null);
            if(!entries.isEmpty()){d.last=entries.get(0).name();d.lastDay=entries.get(0).day();}
            d.active=Objects.toString(store.active(),"");
        }catch(RuntimeException ignored){/* A restore may be in progress. Journal metrics remain available. */}
        return d;
    }
    WidgetData(Context c,JSONObject data,JSONObject gym){
        light=CapTheme.isLight(c,data.optString("theme","system"));
        TreeMap<String,Double> weights=new TreeMap<>();
        for(JSONObject w:rows(data,"weight"))if(w.has("date")&&w.optDouble("value",0)>0)
            weights.put(w.optString("date"),w.optDouble("value"));
        double[] series=tail(weights,12);
        double kg=series.length==0?0:series[series.length-1];
        double[] hours=screen(data);
        double avg=Arrays.stream(hours).average().orElse(-1);
        double saved=0;
        for(JSONObject m:rows(data,"savings"))if(m.optString("date").compareTo(today.toString())<=0)saved+=m.optLong("cents")/100.0;
        String weightTarget="",screenTarget="";
        for(JSONObject g:rows(data,"goals")){
            String id=g.optString("id"),kind=g.optString("kind"),due="",next="";
            double target=g.optDouble("target",1),ratio;
            boolean done;
            switch(kind){
                case "weight" -> {
                    double start=g.optDouble("start",55);
                    ratio=kg==0||target==start?0:(kg-start)/(target-start);
                    done=kg>0&&(target>=start?kg>=target:kg<=target);
                    if(id.equals("weight"))weightTarget=s(R.string.w_target)+" "+fmt(target)+" kg";
                }
                case "screen" -> {
                    ratio=avg<0?0:target/Math.max(.1,avg);done=avg>=0&&avg<=target;
                    if(id.equals("screen"))screenTarget=s(R.string.w_target)+" "+duration(target);
                }
                case "savings" -> {ratio=saved/Math.max(.01,target);done=saved>=target;}
                case "count" -> {
                    JSONArray a=data.optJSONArray(id);
                    int n=("books".equals(id)||"trips".equals(id))&&a!=null?a.length():obj(data,"counts").optInt(id);
                    ratio=n/Math.max(1,target);done=n>=target;
                }
                default -> {
                    JSONObject checked=obj(obj(data,"checks"),id);
                    List<JSONObject> steps=rows(g,"milestones");int n=0;
                    for(JSONObject step:steps){
                        String key=step.optString("id"),date=step.optString("due","");
                        if(checked.optBoolean(key)){n++;continue;}
                        if(next.isEmpty()||!date.isEmpty()&&(due.isEmpty()||date.compareTo(due)<0)){
                            next=Lang.predefined("step/"+id+"/"+key,step.optString("text"));due=date;
                        }
                    }
                    ratio=(double)n/Math.max(1,steps.size());done=n>0&&n==steps.size();
                }
            }
            if(done)completed++;
            double score=Math.max(0,Math.min(100,ratio*100));
            if(!kind.equals("savings"))score=Math.round(score);
            average+=score;
            goals.add(new Goal(id,Lang.predefined("goal/"+id,g.optString("title")),score,done,next,
                    due.isEmpty()?g.optString("deadline",""):due));
        }
        average/=Math.max(1,goals.size());
        add("year",s(R.string.w_year),Math.round(average)+"%",completed+" / "+goals.size()+" "+s(R.string.w_goals),"goals",average/100,null,0);
        add("weight",s(R.string.w_weight),kg==0?"—":String.format(Lang.locale(),"%.1f kg",kg),weightTarget,"weight",-1,series,0);
        add("screen",s(R.string.w_screen),avg<0?"—":duration(avg),screenTarget,"screen",-1,hours,3);
        LocalDate monday=today.with(DayOfWeek.MONDAY);
        String[] ids={"gym","reading","practice"};
        int[] labels={R.string.msg_workout,R.string.msg_reading,R.string.msg_sample_30};
        for(int i=0;i<ids.length;i++){
            String id=ids[i];int target=obj(data,"habitTargets").optInt(id,i==2?5:3);
            int legacy=obj(obj(data,"habits"),monday.toString()).optInt(id),manual=0,extra=0;
            double[] days=new double[7];
            for(int j=0;j<7;j++){
                String key=monday.plusDays(j).toString();int n=obj(obj(data,"habitDaily"),key).optInt(id);
                int added=i==0?Math.max(0,gym.optInt(key)-n):0;
                manual+=n;extra+=added;days[j]=n+added;
            }
            int count=manual+Math.max(extra,legacy);
            add(id,s(labels[i]),count+" / "+target,s(R.string.w_week),i==0?"lift":"habit/"+id,
                (double)count/Math.max(1,target),days,0);
        }
        nutrition(obj(data,"nutrition"));
    }
    private void add(String key,String title,String value,String hint,String route,double ratio,double[] points,int color){
        metrics.put(key,new Metric(title,value,hint,route,Math.min(1,ratio),points,color));
    }
    private void nutrition(JSONObject nutrition){
        double[] totals=new double[4];int[] targets=new int[4];
        for(JSONObject row:rows(nutrition,"entries")){
            if(!today.toString().equals(row.optString("date")))continue;
            JSONArray values=row.optJSONArray("values");if(values==null)continue;
            double scale=row.optDouble("quantity",0)/("portion".equals(row.optString("unit"))?1:100);
            for(int i=0;i<4;i++)totals[i]+=values.optDouble(i,0)*scale;
        }
        JSONObject p=nutrition.optJSONObject("profile");
        if(p!=null){
            JSONArray manual=p.optJSONArray("manual");
            int sign=switch(p.optString("goal")){case "gain"->1;case "loss"->-1;default->0;};
            double energy=(10*p.optDouble("weight",0)+6.25*p.optDouble("height",0)-5*p.optInt("age")
                    +("m".equals(p.optString("sex"))?5:-161))*p.optDouble("activity",1)+sign*p.optInt("adjust");
            double[] factors={1,.20/4,.50/4,.30/9};
            for(int i=0;i<4;i++){
                int baseline=(int)Math.round(i==0?energy:targets[0]*factors[i]);
                targets[i]=manual==null?baseline:manual.optInt(i,baseline);
            }
        }
        String[] ids={"energy","protein","carbs","fat"};
        int[] labels={R.string.w_energy,R.string.w_protein,R.string.w_carbs,R.string.w_fat};
        for(int i=0;i<4;i++){
            String unit=i==0?" kcal":" g";
            add(ids[i],s(labels[i]),Math.round(totals[i])+unit,targets[i]>0?"/ "+targets[i]+unit:"",
                "nutrition",targets[i]>0?totals[i]/targets[i]:-1,null,i);
        }
    }
    private double[] screen(JSONObject data){
        TreeMap<String,Double> days=new TreeMap<>();
        for(JSONObject row:rows(data,"screen"))if(!"android".equals(row.optString("source")))
            days.put(row.optString("date"),row.optDouble("value",0));
        JSONObject usage=obj(data,"usageDays"),overrides=obj(data,"screenOverrides");
        for(Iterator<String> it=overrides.keys();it.hasNext();){String d=it.next();days.put(d,overrides.optDouble(d,0));}
        Set<String> blocked=new HashSet<>();JSONArray exclusions=data.optJSONArray("screenExclusions");
        if(exclusions!=null)for(int i=0;i<exclusions.length();i++)blocked.add(exclusions.optString(i));
        JSONObject names=obj(data,"usageLabels");
        List<String> keys=new ArrayList<>();usage.keys().forEachRemaining(keys::add);keys.sort(Comparator.reverseOrder());
        String now=today.toString();
        days.tailMap(now).clear();
        for(String day:keys){
            if(day.compareTo(now)>=0||days.containsKey(day))continue;
            if(days.size()>=7&&day.compareTo(days.descendingKeySet().stream().skip(6).findFirst().get())<0)break;
            long ms=0;
            for(JSONObject bucket:rows(obj(usage,day),"buckets")){
                JSONArray apps=bucket.optJSONArray("packages");
                if(apps!=null)for(int i=0;i<apps.length();i++){
                    String pkg=apps.optString(i);
                    if(!blocked.contains(group(pkg,names.optString(pkg)))){ms+=bucket.optLong("millis");break;}
                }
            }
            days.put(day,ms/3600000d);
        }
        return tail(days,7);
    }
    private static String group(String pkg,String label){
        return switch(pkg){
            case "com.google.android.apps.maps"->"@maps";
            case "com.samsung.android.dialer","com.google.android.dialer","com.android.dialer"->"@phone";
            case "com.sec.android.easyMover","com.sec.android.easyMover.Agent"->"@switch";
            case "com.google.android.apps.googlevoice"->"@voice";
            default->switch(label.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ")){
                case "sample media","sample player"->"@sampleplayer";case "téléphone","phone"->"@phone";
                case "smart switch"->"@switch";case "voice"->"@voice";default->pkg;
            };
        };
    }
    private static double[] tail(TreeMap<String,Double> days,int n){
        return days.values().stream().skip(Math.max(0,days.size()-n)).mapToDouble(Double::doubleValue).toArray();
    }
    private static String fmt(double n){return java.text.NumberFormat.getInstance(Lang.locale()).format(n);}
    static String duration(double h){
        long minutes=Math.round(h*60);
        return String.format(Lang.locale(),Lang.english()?"%dh %02dm":"%d h %02d",minutes/60,minutes%60);
    }
    static String date(String day){
        try{return LocalDate.parse(day).format(DateTimeFormatter.ofPattern(Lang.english()?"MMM d":"d MMM",Lang.locale()));}
        catch(RuntimeException ignored){return "";}
    }
}
