package org.example.cap;

import org.example.cap.strength.data.StrengthStore;
import org.example.cap.strength.data.StrengthStore.*;
import org.example.cap.strength.domain.Measures;
import org.example.cap.strength.domain.Measures.Set;
import java.util.*;

final class WorkoutFlow {
    record Step(Item item,Series line,int index) {
        String title(){
            return Lang.exercise(item.exercise())+(" "+Lang.s(R.string.msg_set_serie)+" ")+(index+1)+"/"+item.series().size();
        }
        Set planned(StrengthStore store,String session){
            if(!line.actual().equals(Measures.EMPTY))return line.actual();
            if(!line.target().equals(Measures.EMPTY))return line.target();
            int rank=0;
            for(int i=0;i<index;i++)if(item.series().get(i).kind()==line.kind())rank++;
            List<Set> prior=store.previous(item.exercise().id(),item.exercise().definition(),session,line.kind());
            if(rank>=prior.size())return Measures.EMPTY;
            Set s=prior.get(rank);
            return new Set(s.grams(),s.reps(),s.millis(),s.millimeters(),null,null,null);
        }
    }

    // Each group plays one round at a time, in current exercise order.
    static Step next(List<Item> items,java.util.Set<String> checked){
        Map<String,List<Item>> groups=new LinkedHashMap<>();
        for(Item item:items){
            String key=item.group()==null||item.group().isEmpty()?"item:"+item.id():"group:"+item.group();
            groups.computeIfAbsent(key,k->new ArrayList<>()).add(item);
        }
        for(List<Item> group:groups.values()){
            int rounds=group.stream().mapToInt(i->i.series().size()).max().orElse(0);
            for(int round=0;round<rounds;round++)for(Item item:group){
                if(round>=item.series().size())continue;
                Series line=item.series().get(round);
                if(checked==null?!line.checked():!checked.contains(line.id()))return new Step(item,line,round);
            }
        }
        return null;
    }

    static String describe(Set s,boolean pounds){
        List<String> values=new ArrayList<>();
        if(s.grams()!=null)values.add(Measures.weight(s.grams(),pounds)+(pounds?" lb":" kg"));
        if(s.reps()!=null)values.add(s.reps()+(" "+Lang.quantity(R.plurals.repetitions,s.reps())));
        if(s.millis()!=null)values.add(Measures.format(s.millis(),java.math.BigDecimal.valueOf(1000),2)+" s");
        if(s.millimeters()!=null)values.add(Measures.format(s.millimeters(),java.math.BigDecimal.valueOf(1000),2)+" m");
        return String.join(" × ",values);
    }
}
