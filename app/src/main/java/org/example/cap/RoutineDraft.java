package org.example.cap;

import org.example.cap.strength.data.StrengthStore.*;
import org.example.cap.strength.domain.Measures;
import org.example.cap.strength.domain.Measures.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class RoutineDraft {
    final String id;
    final List<Folder> folders;
    final List<Item> items=new ArrayList<>();
    String folder, name, note;
    boolean dirty;
    RoutineDraft(String id,String folder,Workout source,List<Folder> folders,boolean performed){
        this.id=id;this.folder=folder;this.folders=folders;
        name=source==null?"":source.name();note=source==null?"":source.note();
        if(source==null)return;
        for(Item item:source.items()){
            List<Series> series=new ArrayList<>();
            for(Series set:item.series()) if(!performed||set.checked())
                series.add(new Series(key(),set.kind(),false,set.actual(),Measures.EMPTY));
            if(!performed||!series.isEmpty()) items.add(new Item(key(),item.exercise(),item.note(),item.rest(),item.group(),series));
        }
    }
    void add(Exercise exercise){
        List<Series> sets=new ArrayList<>();
        sets.add(new Series(key(),Kind.WORK,false,Measures.EMPTY,Measures.EMPTY));
        items.add(new Item(key(),exercise,"",exercise.rest(),null,sets));dirty=true;
    }
    static String key(){return UUID.randomUUID().toString();}
}
