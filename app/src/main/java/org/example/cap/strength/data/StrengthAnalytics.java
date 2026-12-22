package org.example.cap.strength.data;

import android.database.sqlite.SQLiteDatabase;
import org.example.cap.strength.data.StrengthStore.Entry;
import org.example.cap.strength.domain.Measures.Kind;
import org.example.cap.strength.domain.Measures.Profile;
import org.example.cap.strength.domain.Measures.Set;
import org.example.cap.strength.domain.TrainingMetrics;
import org.example.cap.strength.domain.TrainingMetrics.Summary;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public final class StrengthAnalytics {
    public record Sample(String session,String day,String exercise,String title,Profile profile,
                         String primary,String secondary,Kind kind,Set values) {}
    public record Record(String key,String day,String session,Profile profile,long value) {}
    public record Day(String date,Summary summary,int sessions,long elapsed) {}
    public record Muscle(double sets,double loadedGrams,int sessions,long secondarySets) {}
    public record Report(List<Day> days,List<Record> records,Map<String,Muscle> muscles,List<Sample> samples) {}
    private record Cached(long version,Report report){}
    private static final Map<String,Cached> CACHE=new LinkedHashMap<>(8,0.75f,true);
    private static final int CACHE_ENTRIES=6;

    private StrengthAnalytics() {}
    private static final String BASE=" FROM session s WHERE s.status='FINISHED'";
    private static final String FILTER=" AND EXISTS(SELECT 1 FROM session_item i WHERE i.parent=s.id AND i.exercise_id=?)";

    public static java.util.Set<Integer> calendar(StrengthStore store,String exercise,YearMonth month) {
        List<Integer> rows=StrengthStore.query(store.read(),"SELECT DISTINCT CAST(substr(s.day,9,2) AS INTEGER)"+BASE
                        +" AND s.day BETWEEN ? AND ?"+(exercise==null?"":FILTER),
                c -> c.getInt(0),args(month.atDay(1).toString(),month.atEndOfMonth().toString(),exercise));
        return new HashSet<>(rows);
    }

    public static List<Entry> day(StrengthStore store,String exercise,LocalDate day) {
        return StrengthStore.query(store.read(),"SELECT s.id,s.name,s.day,s.started,s.ended"+BASE
                        +" AND s.day=?"+(exercise==null?"":FILTER)+" ORDER BY s.started DESC,s.id",
                c -> new Entry(c.getString(0),c.getString(1),c.getString(2),c.getLong(3),c.getLong(4)),
                args(day.toString(),exercise));
    }

    private static String[] args(String... values) {
        return java.util.Arrays.stream(values).filter(java.util.Objects::nonNull).toArray(String[]::new);
    }

    public static Report report(StrengthStore store,String exercise,String from,String through) {
        SQLiteDatabase db=store.read();
        String scope=exercise==null?"all":"exercise:"+exercise;
        Long version=StrengthStore.one(db,"SELECT version FROM dirty_scope WHERE scope=?",c -> c.getLong(0),scope);
        long current=version==null?0:version;
        String key=scope+"|"+from+"|"+through;
        Cached cached=CACHE.get(key);
        if(cached!=null&&cached.version()==current)return cached.report();
        String date=from==null?"":" AND s.day BETWEEN ? AND ?";
        String[] params=args(from,through,exercise);
        List<Sample> samples=StrengthStore.query(db,"SELECT s.id,s.day,i.exercise_id,r.name,r.profile,r.primary_muscles,"
                        +"r.secondary_muscles,t.kind,t.grams,t.reps,t.millis,t.millimeters,t.body_grams,t.rpe,t.rir "
                        +"FROM session s JOIN session_item i ON i.parent=s.id JOIN exercise_revision r ON r.id=i.definition "
                        +"JOIN session_set t ON t.parent=i.id WHERE s.status='FINISHED' AND t.checked=1 AND t.kind<>'WARMUP'"
                        +date+(exercise==null?"":" AND i.exercise_id=?")+" ORDER BY s.day,s.started,s.id,i.position,t.position,t.id",
                c -> new Sample(c.getString(0),c.getString(1),c.getString(2),c.getString(3),Profile.valueOf(c.getString(4)),
                        c.getString(5),c.getString(6),Kind.valueOf(c.getString(7)),StrengthStore.measures(c,8)),params);
        List<Day> frequency=StrengthStore.query(db,"SELECT s.day,COUNT(*),SUM(s.ended-s.started)"+BASE+date+(exercise==null?"":FILTER)
                +" GROUP BY s.day ORDER BY s.day",c -> new Day(c.getString(0),Summary.EMPTY,c.getInt(1),c.getLong(2)),params);
        Report report=aggregate(samples,frequency,exercise!=null);
        if(CACHE.size()>=CACHE_ENTRIES)CACHE.remove(CACHE.keySet().iterator().next());
        CACHE.put(key,new Cached(current,report));
        return report;
    }

    static void wipeCache(){ CACHE.clear(); }

    private static Report aggregate(List<Sample> samples,List<Day> frequency,boolean records) {
        Map<String,Summary> totals=new HashMap<>();
        Map<String,Long> best=new HashMap<>();
        Map<String,Accumulator> muscles=new LinkedHashMap<>();
        List<Record> timeline=new ArrayList<>();
        for(Sample sample:samples) {
            Summary stats=TrainingMetrics.summarize(true,sample.kind(),sample.profile(),sample.values());
            if(stats.sets()==0)continue;
            totals.merge(sample.day(),stats,Summary::plus);
            java.util.Set<String> primary=muscleNames(sample.primary()),secondary=muscleNames(sample.secondary());
            secondary.removeAll(primary);
            for(String muscle:primary){
                Accumulator data=muscles.computeIfAbsent(muscle,key -> new Accumulator());
                data.sets+=1d/primary.size();
                data.volume+=(double)stats.volume()/primary.size();
                data.sessions.add(sample.session());
            }
            for(String muscle:secondary)muscles.computeIfAbsent(muscle,key -> new Accumulator()).secondary++;
            if(!records)continue;
            Map<String,Long> metrics=TrainingMetrics.performances(sample.profile(),sample.values());
            if(sample.values().grams()!=null&&sample.values().reps()!=null)
                metrics.put("repsAt:"+sample.values().grams(),sample.values().reps().longValue());
            for(Map.Entry<String,Long> row:metrics.entrySet()){
                String key=sample.profile().name()+"|"+row.getKey();
                long v=row.getValue();
                Long old=best.get(key);
                if(old==null|| (row.getKey().equals("assistance")?v<old:v>old)){
                    best.put(key,v);timeline.add(new Record(row.getKey(),sample.day(),sample.session(),sample.profile(),v));
                }
            }
        }
        List<Day> days=new ArrayList<>();
        for(Day day:frequency)days.add(new Day(day.date(),totals.getOrDefault(day.date(),Summary.EMPTY),day.sessions(),day.elapsed()));
        Map<String,Muscle> result=new LinkedHashMap<>();
        for(Map.Entry<String,Accumulator> row:muscles.entrySet()){
            Accumulator a=row.getValue();result.put(row.getKey(),new Muscle(a.sets,a.volume,a.sessions.size(),a.secondary));
        }
        return new Report(days,timeline,result,samples);
    }

    private static final class Accumulator{
        double sets,volume;
        long secondary;
        final java.util.Set<String> sessions=new HashSet<>();
    }

    private static java.util.Set<String> muscleNames(String text){
        java.util.Set<String> values=new LinkedHashSet<>();
        for(String name:text.split(","))if(!name.isEmpty())values.add(name);
        return values;
    }

    public static String csv(StrengthStore store,String exercise) {
        StringBuilder text=new StringBuilder("jour,seance,exercice,profil,type,charge_g,repetitions,duree_ms,distance_mm,poids_corporel_g,rpe_dixieme,rir\r\n");
        for(Sample row:report(store,exercise,null,null).samples()){
            Set s=row.values();
            String title=row.title();
            String prefix=title.matches("^[=+@\\-\\t\\r].*")?"'":"";
            text.append(row.day()).append(',').append(row.session()).append(',')
                    .append('"').append(prefix).append(title.replace("\"","\"\"")).append('"').append(',')
                    .append(row.profile()).append(',').append(row.kind()).append(',')
                    .append(cell(s.grams())).append(',').append(cell(s.reps())).append(',')
                    .append(cell(s.millis())).append(',').append(cell(s.millimeters())).append(',')
                    .append(cell(s.bodyGrams())).append(',').append(cell(s.rpeTenths())).append(',').append(cell(s.rir())).append("\r\n");
        }
        return text.toString();
    }
    private static String cell(Number value){return value==null?"":value.toString();}
}
