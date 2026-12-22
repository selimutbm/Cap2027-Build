package org.example.cap.strength.data;

import java.time.*;
import java.util.*;
import org.example.cap.strength.data.StrengthStore.Exercise;
import org.example.cap.strength.domain.Measures.*;
import org.example.cap.strength.domain.Measures.Set;
import org.example.cap.strength.domain.TrainingMetrics;

/** One ordered pass over checked sets. A missing measurement never produces a zero sample. */
public final class ExerciseStats {
    public enum Metric {
        RM("1RM estimé","1RM"), LOAD("Charge maximale","Charge"), VOLUME("Volume","Vol."),
        REPS("Répétitions max.","Reps"), TIME("Durée maximale","Durée"),
        DISTANCE("Distance maximale","Dist."), ASSIST("Assistance minimale","Aide"),
        COUNT("Séries","Séries"), TOTAL_REPS("Répétitions totales","Total"),
        TOTAL_TIME("Durée totale","Total"), TOTAL_DIST("Distance totale","Distance");
        public final String title,shortName;
        Metric(String title,String shortName){this.title=title;this.shortName=shortName;}
        boolean beats(long value,Long before){return before==null||(this==ASSIST?value<before:value>before);}
    }
    public record Row(String id,String name,LocalDate day,long started,String zone,String note,
                      String item,String itemNote,Kind kind,Set set) {}
    public record Line(Row source,Long estimate,List<Metric> records){}
    public record Best(long value,Row row){}
    public static final class Session {
        public final Row first;
        public final List<Line> lines=new ArrayList<>();
        public final EnumMap<Metric,Long> points=new EnumMap<>(Metric.class);
        Session(Row row){first=row;}
    }
    public final List<Session> sessions=new ArrayList<>();
    public final EnumMap<Metric,Best> best=new EnumMap<>(Metric.class);
    public final EnumMap<Metric,Long> totals=new EnumMap<>(Metric.class);
    public final Best[] byReps=new Best[13];
    public final Profile profile;
    public final boolean pair,pounds;
    public final int rest;
    public final Exercise exercise;
    public final List<Metric> charts=new ArrayList<>();
    public static ExerciseStats load(StrengthStore store,Exercise requested,boolean imperial) {
        Exercise current=store.currentExercise(requested.id());
        Exercise e=current!=null&&requested.equipment().equals(current.equipment())&&requested.profile()==current.profile()?current:requested;
        boolean bilateral=Arrays.asList("cap:db-bench","cap:incline","cap:db-ohp","cap:arnold","cap:lateral","cap:rear",
                "cap:hammer","cap:incline-curl","cap:wrist-curl","cap:split","cap:lunge").contains(e.id());
        boolean pair=e.profile()==Profile.LOADED&&"Haltères".equals(e.equipment())
                &&"1".equals(store.preference("pair:"+e.id(),bilateral?"1":"0"));
        boolean pounds="1".equals(store.preference("detailLb:"+e.id(),imperial?"1":"0"));
        int rest=e.rest()!=null?e.rest():Integer.parseInt(store.preference("rest","90"));
        List<Row> rows=StrengthStore.query(store.read(),
            "SELECT s.id,s.name,s.day,s.started,s.zone,s.note,i.id,i.note,t.kind,t.grams,t.reps,t.millis,t.millimeters,t.body_grams,t.rpe,t.rir "
            +"FROM session_item i JOIN session s ON s.id=i.parent JOIN exercise_revision r ON r.id=i.definition "
            +"JOIN session_set t ON t.parent=i.id WHERE s.status='FINISHED' AND t.checked=1 AND i.exercise_id=? AND r.profile=? AND r.equipment=? "
            +"ORDER BY s.day,s.started,s.id,i.position,i.id,t.position,t.id",
            c->new Row(c.getString(0),c.getString(1),LocalDate.parse(c.getString(2)),c.getLong(3),
            c.getString(4),c.getString(5),c.getString(6),c.getString(7),Kind.valueOf(c.getString(8)),StrengthStore.measures(c,9)),
            e.id(),e.profile().name(),e.equipment());
        return new ExerciseStats(e,pair,pounds,rest,rows);
    }

    public ExerciseStats(Exercise exercise,boolean pair,boolean pounds,int rest,List<Row> rows){
        this.exercise=exercise;this.profile=exercise.profile();this.pair=pair;this.pounds=pounds;this.rest=rest;
        Session session=null;
        for(Row r:rows){
            if(session==null||!r.id.equals(session.first.id)){session=new Session(r);sessions.add(session);}
            Set set=r.set;
            List<Metric> wins=new ArrayList<>();
            Long estimate=null;
            if(TrainingMetrics.effective(true,r.kind,profile,set)){
                Map<String,Long> v=TrainingMetrics.performances(profile,set);
                sum(session,Metric.COUNT,1);
                estimate=v.get("brzycki");
                mark(session,r,wins,Metric.RM,estimate);
                if(profile.reps){
                    mark(session,r,wins,Metric.REPS,v.get("reps"));
                    sum(session,Metric.TOTAL_REPS,set.reps());
                }
                if(profile.time){
                    mark(session,r,wins,Metric.TIME,set.millis());
                    sum(session,Metric.TOTAL_TIME,set.millis());
                }
                if(profile.distance){
                    mark(session,r,wins,Metric.DISTANCE,set.millimeters());
                    sum(session,Metric.TOTAL_DIST,set.millimeters());
                }
                if(profile==Profile.ASSISTED)mark(session,r,wins,Metric.ASSIST,set.grams());
                if(profile==Profile.LOADED||profile==Profile.WEIGHTED){
                    long load=set.grams()*(pair?2:1);
                    mark(session,r,wins,Metric.LOAD,load);
                    mark(session,r,wins,Metric.VOLUME,load*set.reps());
                }
                if(profile.load)for(int n=1;n<=Math.min(12,set.reps());n++){
                    Best prev=byReps[n];
                    if(prev==null||(profile==Profile.ASSISTED?set.grams()<prev.value:set.grams()>prev.value)
                            ||set.grams()==prev.value&&set.reps()>prev.row.set.reps())byReps[n]=new Best(set.grams(),r);
                }
            }
            session.lines.add(new Line(r,estimate,wins));
        }
        switch(profile){
            case LOADED,WEIGHTED -> Collections.addAll(charts,Metric.RM,Metric.LOAD,Metric.VOLUME,Metric.REPS);
            case ASSISTED -> Collections.addAll(charts,Metric.ASSIST,Metric.REPS,Metric.TOTAL_REPS,Metric.COUNT);
            case REPS,BODY -> Collections.addAll(charts,Metric.REPS,Metric.TOTAL_REPS,Metric.COUNT);
            case TIME -> Collections.addAll(charts,Metric.TIME,Metric.TOTAL_TIME,Metric.COUNT);
            case DISTANCE -> Collections.addAll(charts,Metric.DISTANCE,Metric.TOTAL_DIST,Metric.TIME,Metric.TOTAL_TIME);
        }
    }
    private void mark(Session session,Row r,List<Metric> wins,Metric metric,Long value){
        if(value==null)return;
        if(metric==Metric.VOLUME)sum(session,metric,value);
        else if(metric.beats(value,session.points.get(metric)))session.points.put(metric,value);
        Best prior=best.get(metric);
        if(prior==null||metric.beats(value,prior.value)){
            best.put(metric,new Best(value,r));
            wins.add(metric);
        }
    }
    private void sum(Session s,Metric metric,long value){
        s.points.merge(metric,value,Long::sum);totals.merge(metric,value,Long::sum);
    }
    public Long projected(int n){
        Best rm=best.get(Metric.RM);
        if(rm==null||n<1||n>10||profile!=Profile.LOADED)return null;
        return Math.round(rm.value*(37-n)/36.0);
    }
}
