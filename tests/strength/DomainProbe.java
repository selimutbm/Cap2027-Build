import org.example.cap.strength.domain.Measures;
import org.example.cap.strength.domain.Measures.Kind;
import org.example.cap.strength.domain.Measures.Profile;
import org.example.cap.strength.domain.Measures.Set;
import org.example.cap.strength.domain.TrainingMetrics;
import org.example.cap.strength.domain.RestTiming;

public final class DomainProbe {
    public static void main(String[] args) {
        require("elevation a la poulie".equals(Measures.fold("Élévation à la POULIE")), "accent folding");
        require(Measures.grams("100",true)==45_359L, "pounds to canonical integer");
        require(Measures.grams("40,125",false)==40_125L, "decimal comma");
        require(Measures.grams("",false)==null&&Measures.grams("0",false)==0, "missing vs zero");
        Set loaded=new Set(100_000L,5,null,null,null,null,null);
        require(loaded.complete(Profile.LOADED)&&loaded.compatible(Profile.LOADED), "typed loaded set");
        require(!loaded.compatible(Profile.TIME)&&!Measures.EMPTY.complete(Profile.REPS), "profile guard");
        require(TrainingMetrics.summarize(true,Kind.WARMUP,Profile.LOADED,loaded).sets()==0, "warm-up excluded");
        require(TrainingMetrics.summarize(false,Kind.WORK,Profile.LOADED,loaded).volume()==0, "unchecked excluded");
        require(TrainingMetrics.summarize(true,Kind.DROP,Profile.LOADED,loaded).volume()==500_000, "loaded volume");
        require(TrainingMetrics.estimate(100_000,5,false)==116_667L, "Epley");
        require(TrainingMetrics.estimate(100_000,5,true)==112_500L, "Brzycki");
        require(TrainingMetrics.estimate(100_000,1,false)==null&&TrainingMetrics.estimate(100_000,11,true)==null,"e1RM domain");
        require(TrainingMetrics.performances(Profile.LOADED,new Set(110_000L,1,null,null,null,null,null)).get("actual1rm")
                ==110_000L,"observed single");
        require(!TrainingMetrics.performances(Profile.WEIGHTED,loaded).containsKey("totalVolume"),"missing body mass");
        Set weighted=new Set(20_000L,4,null,null,70_000L,80,2);
        require(TrainingMetrics.performances(Profile.WEIGHTED,weighted).get("totalVolume")==360_000L,"body plus added");
        require(TrainingMetrics.summarize(true,Kind.WORK,Profile.ASSISTED,weighted).volume()==0,"assistance excluded");
        Set timed=new Set(null,null,9000L,12_000L,null,null,null);
        require(TrainingMetrics.summarize(true,Kind.WORK,Profile.DISTANCE,timed).distance()==12_000L,"distance independent");
        require(RestTiming.remaining("RUNNING",10_000,20_000,100_000,1,1,13_000,0)==7000,"monotone ignores wall change");
        require(RestTiming.remaining("RUNNING",10_000,20_000,100_000,1,2,100,95_000)==5000,"wall fallback after reboot");
        require(RestTiming.remaining("RUNNING",10_000,20_000,100_000,1,2,100,1000)==10_000,"rest bounded after wall rollback");
        require(RestTiming.remaining("PAUSED",6000,20_000,100_000,1,2,50000,500000)==6000,"pause preserves interval");
        require(RestTiming.remaining("RUNNING",10_000,20_000,100_000,1,1,22_000,0)==0,"elapsed expiry clamps at zero");
        try { new Set(-1L,5,null,null,null,null,null);throw new AssertionError("negative load accepted"); }
        catch(IllegalArgumentException expected) { }
    }

    private static void require(boolean valid,String check) {
        if(!valid)throw new AssertionError(check);
    }
}
