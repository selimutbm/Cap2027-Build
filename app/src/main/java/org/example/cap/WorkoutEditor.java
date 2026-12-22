package org.example.cap;

import android.app.AlertDialog;
import android.content.ClipData;
import android.view.DragEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import org.example.cap.strength.data.StrengthStore.*;
import org.example.cap.strength.domain.Measures;
import org.example.cap.strength.domain.Measures.Kind;
import org.example.cap.strength.domain.Measures.Profile;
import org.example.cap.strength.domain.Measures.Set;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;

final class WorkoutEditor {
    private static final BigDecimal THOUSAND=BigDecimal.valueOf(1000);
    final StrengthActivity ui;
    final Workout workout;
    final RoutineDraft draft;
    private final List<EditText> inputs=new ArrayList<>();
    private final List<SetLine> lines=new ArrayList<>();
    private LinearLayout itemsView;
    private final List<Item> items;
    private boolean active;

    WorkoutEditor(StrengthActivity ui,Workout workout,RoutineDraft draft){
        this.ui=ui;this.workout=workout;this.draft=draft;
        items=draft==null?workout.items():draft.items;
        active=workout!=null&&"ACTIVE".equals(workout.status());
    }
    boolean hasUnsavedRoutine(){return draft!=null&&draft.dirty;}
    void flushEdits(){if(draft==null)for(SetLine line:lines)line.saveCurrent();}

    private TextView counter;
    private void updateProgress(){
        if(!active)return;
        java.util.Set<String> done=new java.util.HashSet<>();
        int count=0;
        for(Item item:items)for(Series line:item.series()){
            count++;if(line.checked())done.add(line.id());
        }
        for(SetLine line:lines){
            if(line.checked)done.add(line.series.id());else done.remove(line.series.id());
        }
        counter.setText(done.size()+" / "+count+(" "+Lang.quantity(R.plurals.sets,count)));
        WorkoutFlow.Step next=WorkoutFlow.next(items,done);
        for(SetLine line:lines){
            boolean current=next!=null&&next.line().id().equals(line.series.id());
            line.label.setTextColor(current?ui.colors.accent:ui.colors.muted);
            line.label.setBackground(ui.shape(current?ui.colors.tint:0,12));
        }
    }
    void syncChecks(){
        if(!active)return;
        ui.load(()->ui.store.workout(workout.id()),fresh->{
            if(fresh==null||!"ACTIVE".equals(fresh.status())){ui.redraw();return;}
            java.util.Map<String,Series> saved=new java.util.HashMap<>();
            for(Item item:fresh.items())for(Series line:item.series())saved.put(line.id(),line);
            for(SetLine line:lines){
                Series row=saved.get(line.series.id());
                if(row==null||row.checked()==line.checked)continue;
                line.checked=row.checked();line.value=row.actual();line.fill(row.actual());line.updateChecked();
            }
            updateProgress();
        });
    }
    private void recap(){
        flushEdits();
        ui.load(()->ui.store.workout(workout.id()),current->{
            if(current.items().stream().flatMap(i->i.series().stream()).noneMatch(Series::checked)){
                ui.message(Lang.s(R.string.msg_complete_at_least_one_set));return;
            }
            LinearLayout form=ui.form();
            long exercises=current.items().stream().filter(i->i.series().stream().anyMatch(Series::checked)).count();
            form.addView(ui.text((System.currentTimeMillis()-current.started())/60000+(" "+Lang.s(R.string.msg_min_min)+" ")+exercises+(" "+Lang.s(R.string.msg_exercises_exercices)),17,ui.colors.muted));
            form.addView(ui.text(StrengthProgress.summary(current,ui.pounds),19,ui.colors.ink));
            EditText note=ui.field(Lang.s(R.string.msg_optional_note),current.note());form.addView(note);
            ui.dialog(Lang.s(R.string.msg_finish_workout),form,()->{
                String value=note.getText().toString();
                ui.run(()->ui.store.describe(current.id(),current.name(),value),()->close(true,null),null);
            });
        });
    }
    void render() {
        if(draft!=null) routineMetadata();
        else {
            long end=workout.ended()==null?System.currentTimeMillis():workout.ended();
            Duration elapsed=Duration.ofMillis(Math.max(0,end-workout.started()));
            TextView title=(TextView)ui.bar.getChildAt(1);
            title.setText(workout.name());title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if(active) {
                Button finish=ui.button(Lang.s(R.string.msg_finish_terminer),Lang.s(R.string.msg_finish_workout),this::recap);
                finish.setTextColor(ui.colors.onAccent);finish.setBackground(ui.buttonBackground(ui.colors.accent));
                ui.bar.addView(finish);
                ui.bar.addView(ui.button("•••",Lang.s(R.string.msg_workout_options),()->new AlertDialog.Builder(ui)
                    .setItems(new String[]{Lang.s(R.string.msg_name_and_notes),Lang.s(R.string.msg_discard_workout)},(d,i)->{
                        if(i==0)editDescription();
                        else ui.confirm(Lang.s(R.string.msg_discard_workout_abandonner_la_se),Lang.s(R.string.msg_this_workout_will_be_removed_from_your_log),()->close(false,null));
                    }).show()));
                LinearLayout stats=ui.row();stats.setPadding(ui.dp(20),0,ui.dp(20),ui.dp(10));
                android.widget.Chronometer elapsedView=new android.widget.Chronometer(ui);
                elapsedView.setBase(android.os.SystemClock.elapsedRealtime()-elapsed.toMillis());
                elapsedView.setTextSize(17);elapsedView.setTypeface(ui.colors.body);elapsedView.setTextColor(ui.colors.accent);
                stats.addView(elapsedView,new LinearLayout.LayoutParams(0,-2,1));elapsedView.start();
                counter=ui.text("",15,ui.colors.muted);stats.addView(counter);ui.root.addView(stats,1);
            }else{
                ui.body.addView(ui.text(StrengthActivity.shortDate(workout.day())+" · "+elapsed.toMinutes()+" min",15,ui.colors.muted));
                ui.body.addView(ui.text(StrengthProgress.summary(workout,ui.pounds),20,ui.colors.ink));
                if(java.time.LocalDate.parse(workout.day()).with(java.time.DayOfWeek.MONDAY).equals(java.time.LocalDate.now().with(java.time.DayOfWeek.MONDAY)))
                    ui.load(()->StrengthInsights.week(ui),week->ui.body.addView(ui.text(week.count()+" / "+week.target()+(" "+Lang.s(R.string.msg_workouts_this_week)),15,ui.colors.accent),2));
                ui.load(()->StrengthProgress.records(ui.store,workout),n->{
                    if(n>0){
                        TextView pr=ui.text("★  "+n+(" "+Lang.s(R.string.msg_records_records)),16,ui.colors.accent);
                        ui.body.addView(pr,2);pr.setAlpha(0f);pr.animate().alpha(1f).setDuration(240);
                    }
                });
                ui.action(ui.body,Lang.s(R.string.msg_repeat_workout),true,()->ui.load(()->ui.store.repeat(workout.id()),id->ui.open(()->ui.workout(id))));
                ui.action(ui.body,Lang.s(R.string.msg_name_and_notes),false,this::editDescription);
            }
            if(!workout.note().isEmpty())ui.body.addView(ui.text(workout.note(),15,ui.colors.muted));
        }
        itemsView=ui.column();
        ui.body.addView(itemsView);
        renderItems(0);
        ui.action(ui.body,Lang.s(R.string.msg_add_exercise),true,() -> choose(null));
        if(draft!=null){
            Button save=ui.action(ui.body,Lang.s(R.string.msg_save_template),true,null);
            save.setOnClickListener(v -> save(planCopy(),save));
        }else if(!active){
            ui.action(ui.body,Lang.s(R.string.msg_date_and_duration),false,this::editTiming);
            ui.action(ui.body,Lang.s(R.string.msg_create_template_creer_un_program),false,() -> ui.editRoutine(null,workout));
            ui.action(ui.body,Lang.s(R.string.msg_update_template),false,() -> ui.chooseRoutineFrom(workout));
            ui.action(ui.body,Lang.s(R.string.msg_delete_workout),false,() -> ui.confirm(Lang.s(R.string.msg_delete_workout_supprimer_cette_),
                    Lang.s(R.string.msg_its_results_will_be_removed_from_your_stats),
                    () -> ui.run(() -> {ui.store.deleteWorkout(workout.id());StrengthRestEffects.clear(ui,workout.id());
                        StrengthInsights.syncHabit(ui);},ui::back,null)));
        }
    }

    private void routineMetadata() {
        EditText name=ui.field(Lang.s(R.string.msg_template_name),draft.name);
        name.addTextChangedListener(new StrengthActivity.TextChange(() -> {draft.name=name.getText().toString();draft.dirty=true;}));
        EditText note=ui.field(Lang.s(R.string.msg_notes),draft.note);
        note.addTextChangedListener(new StrengthActivity.TextChange(() -> {draft.note=note.getText().toString();draft.dirty=true;}));
        ui.body.addView(name);ui.body.addView(note);
        Spinner folders=ui.choices(StrengthActivity.withAll(Lang.s(R.string.msg_no_folder),
                draft.folders.stream().map(Folder::name).toArray(String[]::new)));
        for(int i=0;i<draft.folders.size();i++) if(draft.folders.get(i).id().equals(draft.folder)) folders.setSelection(i+1);
        ui.onChoice(folders,() -> {
            int position=folders.getSelectedItemPosition();
            String next=position<=0?null:draft.folders.get(position-1).id();
            if(!java.util.Objects.equals(draft.folder,next)){draft.folder=next;draft.dirty=true;}
        });
        ui.body.addView(folders);
    }

    private List<Item> planCopy() {
        if(draft.name.trim().isEmpty()){ui.message(Lang.s(R.string.msg_enter_a_template_name));return null;}
        for(SetLine line:lines) if(!line.saveDraft()) return null;
        List<Item> copy=new ArrayList<>();
        for(Item i:items) copy.add(new Item(i.id(),i.exercise(),i.note(),i.rest(),i.group(),new ArrayList<>(i.series())));
        return copy;
    }

    private void save(List<Item> items,Button save) {
        if(items==null)return;
        String title=draft.name,note=draft.note,folder=draft.folder;
        ui.run(() -> ui.store.saveRoutine(draft.id,folder,title,note,items,false),ui::routineSaved,save);
    }

    private void renderItems(int start) {
        int end=Math.min(items.size(),start+12);
        for(int index=start;index<end;index++) itemCard(items.get(index),index);
        for(int i=0;i<inputs.size();i++) {
            EditText field=inputs.get(i);
            EditText next=i+1<inputs.size()?inputs.get(i+1):null;
            field.setImeOptions(next==null?android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                    :android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
            if(next!=null) field.setNextFocusForwardId(next.getId());
        }
        updateProgress();
        if(end<items.size()){
            Button more=ui.action(itemsView,Lang.s(R.string.msg_show_more_exercises),false,null);
            more.setOnClickListener(v -> {itemsView.removeView(more);renderItems(end);});
        }
    }

    private void itemCard(Item item,int index) {
        LinearLayout card=ui.column();itemsView.addView(card);
        card.setPadding(0,ui.dp(10),0,ui.dp(8));
        LinearLayout header=ui.row();
        String title=(item.group()==null||item.group().isEmpty()?"":item.group()+" · ")+Lang.exercise(item.exercise());
        TextView name=ui.text(title,18,ui.colors.accent);
        name.setTypeface(ui.colors.body,android.graphics.Typeface.BOLD);
        name.setOnClickListener(v->ui.showExercise(item.exercise(),0));
        Integer seconds=item.rest()==null?item.exercise().rest():item.rest();
        Button rest=ui.button(seconds==null?Lang.s(R.string.msg_rest):StrengthRestPanel.format(seconds*1000L),Lang.s(R.string.msg_rest_and_notes),()->configure(item,index));
        rest.setTextColor(ui.colors.muted);
        header.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        header.addView(rest);
        header.addView(ui.button("⋯",(Lang.s(R.string.msg_options_for)+" ")+Lang.exercise(item.exercise()),() -> itemMenu(item,index)));
        card.addView(header);
        name.setOnLongClickListener(v -> name.startDragAndDrop(ClipData.newPlainText(Lang.s(R.string.msg_exercise),""),
                new View.DragShadowBuilder(name),item.id(),0));
        header.setOnDragListener((v,event) -> {
            if(!(event.getLocalState() instanceof String))return false;
            if(event.getAction()==DragEvent.ACTION_DROP) {
                String origin=(String)event.getLocalState();
                for(int i=0;i<items.size();i++) if(items.get(i).id().equals(origin)) {
                    if(i!=index){ui.haptics.play("tap");move(items.get(i),null,index-i);}
                    break;
                }
            }
            return true;
        });
        if(!item.note().isEmpty())card.addView(ui.text(item.note(),14,ui.colors.muted));
        LinearLayout captions=ui.row();card.addView(captions);
        Profile profile=item.exercise().profile();
        caption(captions,Lang.s(R.string.msg_set),44);
        if(draft==null)caption(captions,Lang.s(R.string.msg_previous),88);
        if(profile.load)caption(captions,(profile==Profile.ASSISTED?"− ":"")+(ui.pounds?"lb":"kg"),0);
        if(profile.reps)caption(captions,Lang.s(R.string.msg_reps_reps),0);
        if(profile.time)caption(captions,Lang.s(R.string.msg_sec),0);
        if(profile.distance)caption(captions,"m",0);
        if(draft==null)caption(captions,"✓",46);
        EnumMap<Kind,List<SetLine>> groups=new EnumMap<>(Kind.class);
        for(Series series:item.series()) {
            SetLine line=new SetLine(item,series);
            lines.add(line);card.addView(line.box);
            groups.computeIfAbsent(series.kind(),kind -> new ArrayList<>()).add(line);
        }
        if(draft==null) for(java.util.Map.Entry<Kind,List<SetLine>> group:groups.entrySet()){
            Kind kind=group.getKey();
            ui.load(() -> ui.store.previous(item.exercise().id(),item.exercise().definition(),workout.id(),kind),prior -> {
                for(int rank=0;rank<group.getValue().size();rank++){
                    SetLine line=group.getValue().get(rank);
                    if(rank<prior.size()&&line.kind==kind)line.previous=prior.get(rank);
                    line.updateCompare();
                }
            });
        }
        ui.action(card,Lang.s(R.string.msg_add_set),false,() -> {
            if(draft!=null) {
                item.series().add(new Series(RoutineDraft.key(),Kind.WORK,false,Measures.EMPTY,Measures.EMPTY));
                draft.dirty=true;ui.redraw();
            } else mutate(() -> ui.store.addSet(workout.id(),item.id(),Kind.WORK));
        });
    }

    private void caption(LinearLayout row,String text,int width){
        TextView t=ui.text(text,13,ui.colors.muted);t.setGravity(android.view.Gravity.CENTER);
        row.addView(t,new LinearLayout.LayoutParams(ui.dp(width),ui.dp(30),width==0?1:0));
    }
    private void choose(Item old) {
        ui.catalogue(exercise -> {
            if(draft!=null) {
                if(old==null) draft.add(exercise);
                else {
                    int index=draft.items.indexOf(old);
                    List<Series> series=new ArrayList<>();
                    for(Series s:old.series()) series.add(new Series(s.id(),s.kind(),false,
                            s.actual().compatible(exercise.profile())?s.actual():Measures.EMPTY,Measures.EMPTY));
                    draft.items.set(index,new Item(old.id(),exercise,old.note(),exercise.rest(),old.group(),series));
                    draft.dirty=true;
                }
                ui.redraw();
            } else if(old==null) mutate(() -> ui.store.addItem(workout.id(),exercise));
            else mutate(() -> ui.store.replaceItem(workout.id(),old.id(),exercise));
        });
    }

    private void itemMenu(Item item,int index) {
        String[] options=draft==null?new String[]{"Historique","Records","Notes, repos et superset","Remplacer",
                "Monter","Descendre","Retirer"}:new String[]{"Notes, repos et superset","Remplacer","Monter","Descendre","Retirer"};
        new AlertDialog.Builder(ui).setTitle(Lang.exercise(item.exercise())).setItems(Lang.labels(options),(dialog,i) -> {
            switch(options[i]){
                case "Historique": ui.showExercise(item.exercise(),1);break;
                case "Records": ui.showExercise(item.exercise(),3);break;
                case "Notes, repos et superset": configure(item,index);break;
                case "Remplacer": choose(item);break;
                case "Monter": move(item,null,-1);break;
                case "Descendre": move(item,null,1);break;
                case "Retirer": ui.confirm(Lang.s(R.string.msg_remove_exercise),Lang.s(R.string.msg_its_sets_will_be_removed_from_this_workout_o),() -> remove(item,null));break;
            }
        }).show();
    }

    private void configure(Item item,int index) {
        LinearLayout form=ui.form();
        EditText note=ui.field(Lang.s(R.string.msg_notes),item.note());
        EditText rest=ui.numeric(Lang.s(R.string.msg_rest_s),item.rest()==null?"":item.rest().toString(),false);
        EditText group=ui.field(Lang.s(R.string.msg_superset_group_e_g_a),item.group()==null?"":item.group());
        form.addView(note);form.addView(rest);form.addView(group);
        ui.dialog(Lang.s(R.string.msg_exercise_options),form,() -> {
            String text=note.getText().toString(),tag=group.getText().toString().trim().toUpperCase(java.util.Locale.ROOT);
            if(tag.length()>32)throw new IllegalArgumentException(Lang.s(R.string.msg_superset_group_name_is_too_long));
            Integer seconds=Measures.integer(rest.getText().toString());
            if(seconds!=null&&(seconds<1||seconds>3600)) throw new IllegalArgumentException(Lang.s(R.string.msg_enter_1_to_3_600_seconds));
            if(draft!=null){draft.items.set(index,new Item(item.id(),item.exercise(),text,seconds,tag,item.series()));draft.dirty=true;ui.redraw();}
            else mutate(() -> ui.store.configureItem(workout.id(),item.id(),text,seconds,tag));
        });
    }

    private void editDescription() {
        LinearLayout form=ui.form();
        EditText name=ui.field(Lang.s(R.string.msg_name),workout.name()),note=ui.field(Lang.s(R.string.msg_notes),workout.note());
        form.addView(name);form.addView(note);
        ui.dialog(Lang.s(R.string.msg_name_and_notes),form,() -> {
            String title=name.getText().toString(),text=note.getText().toString();
            mutate(() -> ui.store.describe(workout.id(),title,text));
        });
    }
    private void editTiming(){
        LinearLayout form=ui.form();
        EditText day=ui.field(Lang.s(R.string.msg_date_yyyy_mm_dd),workout.day());
        EditText minutes=ui.numeric(Lang.s(R.string.msg_duration_min),Long.toString((workout.ended()-workout.started())/60_000),false);
        form.addView(day);form.addView(minutes);
        ui.dialog(Lang.s(R.string.msg_date_and_duration),form,() -> {
            java.time.LocalDate date;
            try{date=java.time.LocalDate.parse(day.getText().toString());}
            catch(java.time.DateTimeException invalid){throw new IllegalArgumentException(Lang.s(R.string.msg_use_yyyy_mm_dd));}
            Integer duration=Measures.integer(minutes.getText().toString());
            if(duration==null)throw new IllegalArgumentException(Lang.s(R.string.msg_enter_the_duration_in_minutes));
            mutate(() -> ui.store.correctTiming(workout.id(),date,duration));
        });
    }

    private void move(Item item,String series,int direction) {
        if(draft==null){mutate(() -> ui.store.move(workout.id(),item.id(),series,direction));return;}
        if(series==null) reorder(items,items.indexOf(item),direction);
        else {
            for(int i=0;i<item.series().size();i++) if(item.series().get(i).id().equals(series)){
                reorder(item.series(),i,direction);break;
            }
        }
        draft.dirty=true;ui.redraw();
    }
    private static <T> void reorder(List<T> list,int from,int delta){
        int to=from+delta;
        if(from>=0&&to>=0&&to<list.size())list.add(to,list.remove(from));
    }
    private void remove(Item item,String series) {
        if(draft==null){mutate(() -> ui.store.remove(workout.id(),item.id(),series));return;}
        if(series==null)items.remove(item);else item.series().removeIf(s -> s.id().equals(series));
        draft.dirty=true;ui.redraw();
    }

    private void mutate(Runnable task) {
        ui.run(() -> {task.run();if(!active)StrengthInsights.syncHabit(ui);StrengthRestEffects.deliverAfterCommit(ui);},ui::redraw,null);
    }
    private void close(boolean finish,Button control) {
        for(SetLine line:lines) if(line.checked && !line.flushBeforeFinish()) return;
        ui.run(() -> {
            ui.store.closeWorkout(workout.id(),finish);
            StrengthRestEffects.deliverAfterCommit(ui);
            if(finish) StrengthInsights.syncHabit(ui);
        },() -> {
            if(finish){ui.haptics.play("success");ui.redraw();}
            else ui.back();
        },control);
    }

    private final class SetLine {
        final Item item;
        final Series series;
        final int position;
        final Profile profile;
        final LinearLayout box, fields;
        final EditText grams,reps,seconds,distance;
        final Button indicator;
        final TextView label, compare;
        boolean checked, updating, edited;
        Kind kind;
        Set value, previous, queued;
        private final Runnable autosave=this::saveCurrent;

        SetLine(Item item,Series line) {
            this.item=item;series=line;position=item.series().indexOf(line);profile=item.exercise().profile();kind=line.kind();value=line.actual();checked=line.checked();
            box=ui.column();fields=ui.row();box.addView(fields);
            box.setPadding(0,ui.dp(2),0,ui.dp(2));
            label=ui.text(indexLabel(),15,ui.colors.muted);
            label.setContentDescription((Lang.s(R.string.msg_set_options)+" ")+(position+1));
            label.setGravity(android.view.Gravity.CENTER);label.setOnClickListener(v->menu());
            fields.addView(label,ui.dp(44),ui.dp(44));
            compare=ui.text("—",13,ui.colors.muted);compare.setGravity(android.view.Gravity.CENTER);
            if(draft==null)fields.addView(compare,ui.dp(88),ui.dp(48));
            grams=profile.load?number(profile==Profile.ASSISTED?Lang.s(R.string.msg_assistance):ui.pounds?"lb":"kg",
                    Measures.weight(value.grams(),ui.pounds),true):null;
            reps=profile.reps?number(Lang.s(R.string.msg_reps_rep),value.reps()==null?"":value.reps().toString(),false):null;
            seconds=profile.time?number(Lang.s(R.string.msg_seconds),Measures.format(value.millis(),THOUSAND,3),true):null;
            distance=profile.distance?number(Lang.s(R.string.msg_meters),Measures.format(value.millimeters(),THOUSAND,3),true):null;
            indicator=draft==null?ui.button("✓",Lang.s(R.string.msg_complete_set),this::toggle):null;
            if(indicator!=null)fields.addView(indicator,ui.dp(46),ui.dp(46));
            updateChecked();
            for(EditText field:new EditText[]{grams,reps,seconds,distance}){
                if(field==null)continue;
                field.addTextChangedListener(new StrengthActivity.TextChange(() -> {
                    if(updating)return;
                    edited=true;
                    if(draft!=null){draft.dirty=true;saveDraftQuiet();return;}
                    ui.handler.removeCallbacks(autosave);ui.handler.postDelayed(autosave,180);
                }));
                field.setOnFocusChangeListener((v,focus) -> {if(!focus&&draft==null&&!updating)saveCurrent();});
            }
            if(draft==null)updateCompare();
        }

        EditText number(String hint,String text,boolean decimal) {
            EditText field=ui.numeric(hint,text,decimal);
            field.setContentDescription(hint+" · "+Lang.exercise(item.exercise()));
            field.setGravity(android.view.Gravity.CENTER);
            field.setPadding(0,0,0,0);field.setSelectAllOnFocus(true);
            field.setBackground(ui.shape(ui.colors.surface,10));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,ui.dp(46),1);
            lp.setMargins(ui.dp(3),0,ui.dp(3),0);fields.addView(field,lp);inputs.add(field);return field;
        }

        Set read() {
            return new Set(grams==null?null:mass(grams,value.grams()),reps==null?null:Measures.integer(string(reps)),
                    seconds==null?null:Measures.scaled(string(seconds),THOUSAND),
                    distance==null?null:Measures.scaled(string(distance),THOUSAND),value.bodyGrams(),value.rpeTenths(),value.rir());
        }
        private Long mass(EditText field,Long original) {
            String text=string(field);
            if(text.equals(Measures.weight(original,ui.pounds)))return original;
            return Measures.grams(text,ui.pounds);
        }
        private String string(EditText e){return e.getText().toString();}
        private boolean saveDraft() {
            try{draftValue(read());return true;}catch(IllegalArgumentException ex){ui.message(ex.getMessage());return false;}
        }
        private void saveDraftQuiet(){try{draftValue(read());}catch(IllegalArgumentException ignored){}}
        private void draftValue(Set proposed) {
            value=proposed;
            for(int i=0;i<item.series().size();i++) if(item.series().get(i).id().equals(series.id())){
                item.series().set(i,new Series(series.id(),kind,false,value,Measures.EMPTY));return;
            }
        }

        private void saveCurrent() {
            if(!edited)return;
            ui.handler.removeCallbacks(autosave);
            try {
                Set next=read();
                if(!next.equals(queued==null?value:queued) && (!checked||next.complete(profile))) persist(next,null,kind);
            } catch(IllegalArgumentException ignored) { }
        }
        private boolean flushBeforeFinish(){
            try{
                Set next=read();
                if(!next.complete(profile))throw new IllegalArgumentException(Lang.s(R.string.msg_correct_completed_sets_before_finishing));
                if(!next.equals(value))persist(next,null,kind);
                return true;
            }catch(IllegalArgumentException e){ui.message(e.getMessage());return false;}
        }
        private void toggle() {
            try{persist(read(),!checked,kind);}catch(IllegalArgumentException e){ui.message(e.getMessage());}
        }
        private void persist(Set next,Boolean state,Kind nextKind) {
            ui.handler.removeCallbacks(autosave);
            boolean expected=checked;
            if(Boolean.TRUE.equals(state)&&!next.complete(profile)){
                ui.message(Lang.s(R.string.msg_fill_in_the_set_details));return;
            }
            if(state==null)queued=next;
            ui.run(() -> {
                try {
                    boolean applied=ui.store.saveSet(workout.id(),item.id(),series.id(),nextKind,next,state,state==null?null:expected,
                            state==null?null:UUID.randomUUID().toString(),workout.status());
                    if(!applied)throw new IllegalStateException(Lang.s(R.string.msg_this_set_changed_reopen_the_workout));
                } catch(RuntimeException failure) {
                    ui.runOnUiThread(() -> {if(next.equals(queued))queued=null;});
                    throw failure;
                }
                if(active)StrengthRestEffects.deliverAfterCommit(ui);
                else StrengthInsights.syncHabit(ui);
            },() -> {
                value=next;
                if(kind!=nextKind){
                    kind=nextKind;previous=null;updateCompare();
                }
                if(next.equals(queued))queued=null;
                if(state!=null){checked=state;updateChecked();ui.haptics.play("tap");updateProgress();ui.updateTimer();}
                label.setText(indexLabel());
            },state==null?null:indicator);
        }
        private void updateChecked(){
            if(indicator==null)return;
            box.setBackground(ui.shape(checked?ui.colors.tint:0,12));
            indicator.setText("✓");
            indicator.setContentDescription(checked?Lang.s(R.string.msg_uncheck_set):Lang.s(R.string.msg_complete_set));
            indicator.setBackground(ui.buttonBackground(checked?ui.colors.accent:ui.colors.tint));
            indicator.setTextColor(checked?ui.colors.onAccent:ui.colors.muted);
        }
        private String indexLabel(){
            return switch(kind){
                case WORK -> Integer.toString(position+1);
                case WARMUP -> Lang.english()?"W":"É";
                case FAILURE -> "F";
                case DROP -> "D";
            };
        }
        private void fill(Set proposed){
            updating=true;
            if(grams!=null)grams.setText(Measures.weight(proposed.grams(),ui.pounds));
            if(reps!=null)reps.setText(proposed.reps()==null?"":proposed.reps().toString());
            if(seconds!=null)seconds.setText(Measures.format(proposed.millis(),THOUSAND,3));
            if(distance!=null)distance.setText(Measures.format(proposed.millimeters(),THOUSAND,3));
            updating=false;
        }
        private void updateCompare() {
            compare.setText(previous==null?"—":describe(previous).replace(" kg","").replace(" lb","").replace((" "+Lang.s(R.string.msg_reps)),""));
            compare.setOnClickListener(v->{if(previous!=null){fill(previous);edited=true;saveCurrent();}});
            Set plan=series.target().equals(Measures.EMPTY)?previous:series.target();
            if(plan==null||!active||!value.equals(Measures.EMPTY)||queued!=null)return;
            for(EditText f:new EditText[]{grams,reps,seconds,distance})if(f!=null&&(f.hasFocus()||f.length()>0))return;
            fill(new Set(plan.grams(),plan.reps(),plan.millis(),plan.millimeters(),null,null,null));
        }
        private String describe(Set s){return WorkoutFlow.describe(s,ui.pounds);}
        private void suggestion() {
            Set proposed=series.target().equals(Measures.EMPTY)?previous:series.target();
            if(proposed==null)return;
            ui.confirm(Lang.s(R.string.msg_use_suggestion),describe(proposed),() -> {
                updating=true;
                if(grams!=null)grams.setText(Measures.weight(proposed.grams(),ui.pounds));
                if(reps!=null)reps.setText(proposed.reps()==null?"":proposed.reps().toString());
                if(seconds!=null)seconds.setText(Measures.format(proposed.millis(),THOUSAND,3));
                if(distance!=null)distance.setText(Measures.format(proposed.millimeters(),THOUSAND,3));
                updating=false;edited=true;saveCurrent();
            });
        }
        private void menu(){
            String[] options=draft==null?new String[]{"Type","Effort et poids corporel","Utiliser la proposition","Monter","Descendre","Retirer"}
                    :new String[]{"Type","Monter","Descendre","Retirer"};
            new AlertDialog.Builder(ui).setTitle(Lang.s(R.string.msg_set)).setItems(Lang.labels(options),(d,i) -> {
                switch(options[i]){
                    case "Type": selectKind();break;
                    case "Effort et poids corporel": effort();break;
                    case "Utiliser la proposition": suggestion();break;
                    case "Monter": move(item,series.id(),-1);break;
                    case "Descendre": move(item,series.id(),1);break;
                    case "Retirer": ui.confirm(Lang.s(R.string.msg_remove_set),Lang.s(R.string.msg_this_set_and_its_data_will_be_removed),
                            () -> remove(item,series.id()));break;
                }
            }).show();
        }
        private void selectKind(){
            Kind[] kinds=Kind.values();
            String[] names=java.util.Arrays.stream(kinds).map(k->Lang.label(k.toString())).toArray(String[]::new);
            new AlertDialog.Builder(ui).setTitle(Lang.s(R.string.msg_set_type)).setItems(names,(d,i) -> {
                try {
                    if(draft==null)persist(read(),null,kinds[i]);
                    else {kind=kinds[i];draftValue(read());draft.dirty=true;label.setText(indexLabel());}
                } catch(IllegalArgumentException e){ui.message(e.getMessage());}
            }).show();
        }
        private void effort() {
            LinearLayout form=ui.form();
            EditText body=ui.numeric(ui.pounds?Lang.s(R.string.msg_bodyweight_lb):Lang.s(R.string.msg_bodyweight_kg),Measures.weight(value.bodyGrams(),ui.pounds),true);
            EditText rpe=ui.numeric(Lang.s(R.string.msg_rpe_010),value.rpeTenths()==null?"":Measures.format(value.rpeTenths().longValue(),BigDecimal.TEN,1),true);
            EditText rir=ui.numeric("RIR",value.rir()==null?"":value.rir().toString(),false);
            form.addView(body);form.addView(rpe);form.addView(rir);
            ui.dialog(Lang.s(R.string.msg_effort_and_bodyweight),form,() -> {
                Set current=read();
                Long r=Measures.scaled(string(rpe),BigDecimal.TEN);
                Long weight=string(body).equals(Measures.weight(value.bodyGrams(),ui.pounds))
                        ?value.bodyGrams():Measures.grams(string(body),ui.pounds);
                persist(new Set(current.grams(),current.reps(),current.millis(),current.millimeters(),weight,
                        r==null?null:Math.toIntExact(r),Measures.integer(string(rir))),null,kind);
            });
        }
    }
}
