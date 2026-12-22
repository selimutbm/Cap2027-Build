package org.example.cap.strength.domain;

import org.example.cap.strength.domain.Measures.Kind;
import org.example.cap.strength.domain.Measures.Profile;
import org.example.cap.strength.domain.Measures.Set;
import java.util.LinkedHashMap;
import java.util.Map;

public final class TrainingMetrics {
    public record Summary(long sets,long reps,long volume,long duration,long distance,Long maxLoad) {
        public static final Summary EMPTY=new Summary(0,0,0,0,0,null);
        public Summary plus(Summary other) {
            Long maximum=maxLoad;
            if(maximum==null||other.maxLoad!=null&&other.maxLoad>maximum)maximum=other.maxLoad;
            return new Summary(sets+other.sets,reps+other.reps,volume+other.volume,
                    duration+other.duration,distance+other.distance,maximum);
        }
    }

    private TrainingMetrics(){}

    public static boolean effective(boolean checked,Kind kind,Profile profile,Set value) {
        return checked&&kind!=Kind.WARMUP&&value.compatible(profile)&&value.complete(profile);
    }

    public static Summary summarize(boolean checked,Kind kind,Profile profile,Set s) {
        if(!effective(checked,kind,profile,s))return Summary.EMPTY;
        Long external=profile==Profile.LOADED||profile==Profile.WEIGHTED?s.grams():null;
        long reps=s.reps()==null?0:s.reps();
        return new Summary(1,reps,external==null?0:external*reps,s.millis()==null?0:s.millis(),
                s.millimeters()==null?0:s.millimeters(),external);
    }

    public static Long estimate(long grams,int reps,boolean brzycki) {
        if(grams<=0||reps<2||reps>10)return null;
        return Math.round(brzycki?grams*36.0/(37-reps):grams*(1+reps/30.0));
    }

    public static Map<String,Long> performances(Profile profile,Set s) {
        Map<String,Long> values=new LinkedHashMap<>();
        if(s.reps()!=null)values.put("reps",s.reps().longValue());
        if(s.millis()!=null)values.put("time",s.millis());
        if(s.millimeters()!=null)values.put("distance",s.millimeters());
        if(profile==Profile.ASSISTED) {
            values.put("assistance",s.grams());
        }else if(profile==Profile.LOADED||profile==Profile.WEIGHTED) {
            long load=s.grams();
            values.put(profile==Profile.LOADED?"load":"added",load);
            values.put(profile==Profile.LOADED?"volume":"addedVolume",load*s.reps());
            Long total=profile==Profile.LOADED?Long.valueOf(load):
                    s.bodyGrams()==null?null:Long.valueOf(load+s.bodyGrams());
            if(total!=null){
                if(profile==Profile.WEIGHTED)values.put("totalVolume",total*s.reps());
                if(s.reps()==1&&total>0)values.put("actual1rm",total);
                else {
                    Long epley=estimate(total,s.reps(),false),brzycki=estimate(total,s.reps(),true);
                    if(epley!=null){values.put("epley",epley);values.put("brzycki",brzycki);}
                }
            }
        }else if(profile==Profile.BODY && s.bodyGrams()!=null) {
            values.put("bodyVolume",s.bodyGrams()*s.reps());
        }
        return values;
    }
}
