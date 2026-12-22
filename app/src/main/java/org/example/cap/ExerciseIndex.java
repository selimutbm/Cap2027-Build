package org.example.cap;

import org.example.cap.strength.data.StrengthStore.Exercise;
import org.example.cap.strength.data.StrengthStore.LibraryRow;
import org.example.cap.strength.domain.Measures;
import org.example.cap.strength.domain.Measures.Profile;
import java.util.*;

/** One in-memory index per visit. Searches and temporary filter counts never touch SQLite. */
final class ExerciseIndex {
    static final String[] GROUPS={"Bras","Dos","Cardio","Pectoraux","Abdominaux","Corps entier","Jambes","Épaules"};
    static final String[] TYPES={"Barre","Haltères","Machine / autre","Poids du corps","Poids du corps assisté",
            "Répétitions seules","Cardio","Durée","Poulie","Élastique","Kettlebell","Poids du corps lesté"};
    static final String[] SORTS={"Nom","Fréquence","Dernière réalisation"};
    record Entry(LibraryRow row,String letter,String words,Set<String> groups,Set<String> types) {
        Exercise exercise(){return row.exercise();}
    }
    private final List<Entry> all=new ArrayList<>();

    ExerciseIndex(List<LibraryRow> rows){
        for(LibraryRow row:rows){
            Exercise e=row.exercise();
            Set<String> groups=new HashSet<>(),types=new HashSet<>();
            for(String muscle:e.primary().split(","))groups.add(switch(muscle.trim()){
                case "Biceps","Triceps","Avant-bras" -> "Bras";
                case "Quadriceps","Ischio-jambiers","Fessiers","Mollets" -> "Jambes";
                case "Lombaires" -> "Dos";
                default -> muscle.trim();
            });
            if(Arrays.asList("cap:deadlift","cap:swing","cap:rower","cap:jump-rope").contains(e.id())
                    ||groups.contains("Jambes")&&(groups.contains("Dos")||groups.contains("Pectoraux")||groups.contains("Épaules")))
                groups.add("Corps entier");
            types.add(e.equipment());
            if(!Arrays.asList("Barre","Haltères","Poids du corps").contains(e.equipment()))types.add("Machine / autre");
            types.add(e.profile().label);
            if(groups.contains("Cardio")||e.profile()==Profile.DISTANCE) types.add("Cardio");
            String name=Measures.fold(Lang.exercise(e));
            String letter=!name.isEmpty()&&Character.isLetter(name.codePointAt(0))
                    ?name.substring(0,name.offsetByCodePoints(0,1)).toUpperCase(Lang.locale()):"#";
            String words=Measures.fold(String.join(" ",Lang.exercise(e),Lang.muscles(e.primary()),Lang.muscles(e.secondary()),Lang.muscles(String.join(",",groups)),Lang.muscles(String.join(",",types)),e.name(),e.primary(),e.secondary(),String.join(" ",groups),
                    String.join(" ",types),groups.contains("Abdominaux")?"core":"",groups.contains("Corps entier")?"full body":""));
            all.add(new Entry(row,letter,words,groups,types));
        }
        all.sort(Comparator.comparing(item->Measures.fold(Lang.exercise(item.exercise()))));
    }

    List<Entry> select(String query,boolean favorites,Set<String> groups,Set<String> types,int sort){
        String[] terms=Measures.fold(query).split("\\s+");
        List<Entry> result=new ArrayList<>();
        outer:for(Entry entry:all){
            if(favorites&&!entry.exercise().favorite())continue;
            if(!groups.isEmpty()&&Collections.disjoint(groups,entry.groups()))continue;
            if(!types.isEmpty()&&Collections.disjoint(types,entry.types()))continue;
            for(String term:terms)if(!entry.words().contains(term))continue outer;
            result.add(entry);
        }
        // Stable sorts keep the original folded name order for ties.
        if(sort==1)result.sort(Comparator.comparingInt((Entry e)->e.row().sessions()).reversed());
        if(sort==2)result.sort(Comparator.comparingLong((Entry e)->e.row().last()).reversed());
        return result;
    }
}
