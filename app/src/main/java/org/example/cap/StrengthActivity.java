package org.example.cap;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;
import org.example.cap.strength.data.StrengthStore;
import org.example.cap.strength.data.StrengthStore.*;
import org.example.cap.strength.domain.Measures;
import org.example.cap.strength.domain.Measures.Profile;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

public final class StrengthActivity extends Activity {
    public static final String SESSION = "strength.session";
    final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayDeque<Page> pages = new ArrayDeque<>();
    private record Page(Runnable draw, int scroll) {}
    private Runnable page;
    private int generation;
    private int restoreScroll;
    private boolean started;
    private String csvExercise;
    private static final int EXPORT_CSV=2027;
    private WorkoutEditor editor;
    private StrengthRestPanel timer;
    private final android.content.BroadcastReceiver restObserver=new android.content.BroadcastReceiver(){
        @Override public void onReceive(android.content.Context context,Intent intent){
            if(intent.getBooleanExtra("series",false)&&editor!=null)editor.syncChecks();
            updateTimer();
        }
    };
    CapTheme colors;
    TouchHaptics haptics;
    StrengthStore store;
    LinearLayout root, body, bar;
    ScrollView scroll;
    boolean pounds;
    String visibleSession;

    @Override public void onCreate(Bundle saved) {
        colors=new CapTheme(this);
        colors.apply(this);
        super.onCreate(saved);
        store=StrengthStore.get(this);
        root=column();
        root.setFocusableInTouchMode(true);
        root.setBackgroundColor(colors.background);
        if(Build.VERSION.SDK_INT>=30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view,insets) -> {
                android.graphics.Insets edges=insets.getInsets(WindowInsets.Type.systemBars()
                        |WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                root.setPadding(edges.left,edges.top,edges.right,edges.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(root);
        root.requestFocus();
        haptics=new TouchHaptics(root);
        if(Build.VERSION.SDK_INT>=33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        String session=saved==null?getIntent().getStringExtra(SESSION):saved.getString(SESSION);
        if(saved!=null)csvExercise=saved.getString("csvExercise");
        StrengthStore.IO.execute(() -> {
            try { StrengthBackup.recover(this); } catch(RuntimeException error) { android.util.Log.e("Cap2027","Restore recovery",error); }
        });
        load(() -> store.preference("pounds","0"), unit -> {
            pounds="1".equals(unit);
            display(this::hub);
            if(session!=null) open(() -> workout(session));
            else if(saved==null)widgetRoute(getIntent());
        });
    }

    private void widgetRoute(Intent intent){
        String route=intent.getStringExtra("widgetRoute");
        if(route==null)return;
        intent.removeExtra("widgetRoute");
        if(route.equals("start"))load(()->{
            String id=store.active();
            return id==null?store.start(null):id;
        },id->{if(!id.equals(visibleSession))open(()->workout(id));});
        else if(route.startsWith("template/"))load(store::routines,plans->{
            for(Routine plan:plans)if(route.equals("template/"+plan.id())){open(()->routineDetail(plan));break;}
        });
        else if(route.equals("history"))open(()->history(null,null));
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String id=intent.getStringExtra(SESSION);
        if(id!=null && !id.equals(visibleSession)) open(() -> workout(id));
        if(id==null)widgetRoute(intent);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(SESSION,visibleSession);
        out.putString("csvExercise",csvExercise);
    }
    @Override protected void onStart() {
        super.onStart();
        started=true;
        androidx.core.content.ContextCompat.registerReceiver(this,restObserver,
                new android.content.IntentFilter(StrengthRestEffects.CHANGED),androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);
        if(timer!=null){timer.resume();editor.syncChecks();}
    }
    @Override protected void onStop() {
        if(editor!=null)editor.flushEdits();
        started=false;
        unregisterReceiver(restObserver);
        if(timer!=null) timer.pause();
        GoalsWidget.updateAll(this);
        super.onStop();
    }
    @Override protected void onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy(); }
    @Override public void onBackPressed() { back(); }

    void back() {
        if(editor!=null && editor.hasUnsavedRoutine()) {
            confirm(Lang.s(R.string.msg_leave_template), Lang.s(R.string.msg_your_changes_will_be_lost_les_modification), this::pop);
        } else pop();
    }

    private void pop() {
        if(pages.isEmpty()){finish();return;}
        Page old=pages.pop();
        restoreScroll=old.scroll();
        entrance=-1;display(old.draw());
    }

    void open(Runnable next) {
        if(page!=null) pages.push(new Page(page,scroll==null?0:scroll.getScrollY()));
        restoreScroll=0;
        entrance=1;display(next);
    }

    private void display(Runnable next) {
        if(editor!=null)editor.flushEdits();
        generation++;
        if(timer!=null) timer.pause();
        timer=null;editor=null;visibleSession=null;detail=null;
        page=next;
        next.run();
    }

    void replacePage(Runnable next) { display(next); }
    void redraw() {
        if(page==null) return;
        restoreScroll=scroll==null?0:scroll.getScrollY();
        display(page);
    }

    private int entrance;
    private boolean displayedEnglish;
    void layout(String title) {
        displayedEnglish=Lang.english();
        root.removeAllViews();
        bar=row();
        bar.setPadding(dp(10),dp(4),dp(16),dp(4));
        bar.addView(button("‹",Lang.s(R.string.msg_back_retour),this::back),new LinearLayout.LayoutParams(dp(44),dp(48)));
        TextView heading=text(title,32,colors.ink);
        heading.setTypeface(colors.title);
        androidx.core.view.ViewCompat.setAccessibilityHeading(heading,true);
        bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(bar);
        scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        if(entrance!=0 && android.animation.ValueAnimator.areAnimatorsEnabled()){
            scroll.setTranslationX(dp(30)*entrance);
            scroll.setAlpha(.38f);
            scroll.animate().translationX(0).alpha(1).setDuration(245)
                .setInterpolator(new android.view.animation.PathInterpolator(.2f,.81f,.23f,1.04f)).start();
        }
        entrance=0;
        body=column();
        body.setPadding(dp(16),dp(4),dp(16),dp(16));
        scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    }

    void restoreScroll() {
        if(restoreScroll!=0 && scroll!=null) {
            int y=restoreScroll;
            restoreScroll=0;
            ScrollView view=scroll;
            view.post(() -> view.scrollTo(0,y));
        }
    }

    void section(String title,String link,Runnable click){
        LinearLayout row=row();row.setPadding(0,dp(15),0,dp(3));
        TextView label=text(title,18,colors.ink);label.setTypeface(colors.body,android.graphics.Typeface.BOLD);
        row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        Button button=button(link,title,click);button.setTextColor(colors.accent);row.addView(button);body.addView(row);
    }
    LinearLayout line(LinearLayout list,String title,String info,String end,Runnable click){
        LinearLayout row=row(),labels=column();
        row.setMinimumHeight(dp(60));row.setPadding(dp(3),dp(8),dp(3),dp(8));
        row.setBackground(buttonBackground(0));row.setOnClickListener(v->click.run());
        labels.addView(text(title,16,colors.ink));
        if(!info.isEmpty())labels.addView(text(info,13,colors.muted));
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        if(!end.isEmpty())row.addView(text(end,15,colors.accent));
        list.addView(row);View border=new View(this);border.setBackgroundColor(colors.line);
        list.addView(border,new LinearLayout.LayoutParams(-1,1));return row;
    }
    private record Dashboard(String active,StrengthInsights.Week week,List<RoutineCard> plans,List<Workout> recent){}
    private void hub() {
        layout(Lang.s(R.string.msg_workout));
        bar.addView(button("•••",Lang.s(R.string.msg_workout_settings),()->open(this::settings)));
        load(()->{
            List<Workout> recent=new ArrayList<>();
            for(Entry entry:store.history(null,null,null)){
                recent.add(store.workout(entry.id()));if(recent.size()==3)break;
            }
            return new Dashboard(store.active(),StrengthInsights.week(this),store.routineCards(),recent);
        },data->{
            LinearLayout row=row();row.setPadding(dp(2),dp(14),dp(2),dp(8));
            row.addView(text(Lang.s(R.string.msg_this_week),15,colors.muted),new LinearLayout.LayoutParams(0,-2,1));
            row.addView(text(data.week().count()+" / "+data.week().target()+(" "+Lang.quantity(R.plurals.workouts,data.week().target())),17,colors.accent));body.addView(row);
            LinearLayout rail=row();body.addView(rail,new LinearLayout.LayoutParams(-1,dp(5)));
            for(int i=0;i<data.week().target();i++){
                View part=new View(this);part.setBackground(shape(i<data.week().count()?colors.accent:colors.line,5));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.setMargins(dp(2),0,dp(2),0);rail.addView(part,lp);
            }
            body.addView(new View(this),new LinearLayout.LayoutParams(-1,dp(16)));
            action(body,data.active()==null?Lang.s(R.string.msg_start_workout_demarrer_une_sea):Lang.s(R.string.msg_resume_workout),true,
                    ()->{if(data.active()!=null)open(()->workout(data.active()));else start(null);});
            LinearLayout links=row();body.addView(links);
            Button library=button(Lang.s(R.string.msg_exercises),Lang.s(R.string.msg_exercise_library),()->catalogue(null));
            Button stats=button(Lang.s(R.string.msg_statistics),Lang.s(R.string.msg_statistics),()->open(()->StrengthProgress.render(this,null)));
            for(Button b:new Button[]{library,stats}){
                b.setTextColor(colors.accent);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);
                lp.setMargins(dp(2),dp(4),dp(2),0);b.setBackground(buttonBackground(colors.surface));links.addView(b,lp);
            }
            new RoutineViews(this).section(data.plans(),data.active()==null,()->open(this::routines));
            section(Lang.s(R.string.msg_workouts_seances),Lang.s(R.string.msg_history_historique_alt),()->open(()->history(null,null)));
            for(Workout w:data.recent())line(body,w.name(),shortDate(w.day())+" · "+((w.ended()-w.started())/60000)+" min",
                    StrengthProgress.volume(w,pounds),()->open(()->workout(w.id())));

            restoreScroll();
        });
    }
    static String shortDate(String day){
        return LocalDate.parse(day).format(java.time.format.DateTimeFormatter.ofPattern(Lang.english()?"MMM d":"d MMM",Lang.locale()));
    }
    void dragPlan(View row,Routine plan){
        row.setOnLongClickListener(v->{
            haptics.play("tap");
            return v.startDragAndDrop(android.content.ClipData.newPlainText(Lang.s(R.string.msg_template),""),new View.DragShadowBuilder(v),plan.id(),0);
        });
        row.setOnDragListener((v,e)->{
            if(!(e.getLocalState() instanceof String origin))return false;
            if(e.getAction()==android.view.DragEvent.ACTION_DROP&&!origin.equals(plan.id()))
                run(()->store.moveRoutine(origin,plan.id()),this::redraw,null);
            return true;
        });
    }

    void start(String routine) {
        load(() -> store.start(routine),id -> open(() -> workout(id)));
    }

    void workout(String id) {
        layout(Lang.s(R.string.msg_workout_seance_alt));
        load(() -> store.workout(id), data -> {
            if(data==null||"ABANDONED".equals(data.status())){
                body.addView(text(Lang.s(R.string.msg_workout_unavailable),17,colors.muted)); return;
            }
            visibleSession=id;
            editor=new WorkoutEditor(this,data,null);
            editor.render();
            if("ACTIVE".equals(data.status())){
                timer=new StrengthRestPanel(this,id);
                root.addView(timer.view);
                if(started){timer.resume();WorkoutService.attach(this);}
                if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED
                        &&!getPreferences(0).getBoolean("asked",false)){
                    getPreferences(0).edit().putBoolean("asked",true).apply();
                    requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},27);
                }
            }
            restoreScroll();
        });
    }

    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==27)StrengthStore.IO.execute(()->StrengthRestEffects.reconcile(this));
    }
    void updateTimer() { if(timer!=null) timer.refresh(); }

    void catalogue(Consumer<Exercise> choose) {
        ExerciseLibrary library=new ExerciseLibrary(this,choose);
        open(library::show);
    }

    void selectExercise(Consumer<Exercise> choose,Exercise entry) {
        pop();
        choose.accept(entry);
    }

    ExercisePage detail;
    void showExercise(Exercise entry,int tab) {
        ExercisePage sheet=new ExercisePage(this,entry,tab);
        if(timer==null){open(sheet::show);return;}
        // Keep the active editor mounted in memory. A notification may still change checked rows.
        Runnable draw=page;
        LinearLayout savedBar=bar,savedBody=body;
        ScrollView savedScroll=scroll;
        StrengthRestPanel panel=timer;
        WorkoutEditor active=editor;
        String id=visibleSession;
        pages.push(new Page(()->{
            page=draw;
            bar=savedBar;body=savedBody;scroll=savedScroll;timer=panel;editor=active;visibleSession=id;
            root.removeAllViews();
            root.addView(bar);root.addView(scroll);root.addView(timer.view);
            if(started){timer.resume();editor.syncChecks();}
        },0));
        getWindow().getDecorView().clearFocus();
        display(sheet::show);
    }

    void exerciseForm(Exercise old,Runnable after) {
        LinearLayout form=form();
        EditText name=field(Lang.s(R.string.msg_name),old==null?"":old.name());
        EditText rest=numeric(Lang.s(R.string.msg_rest_s),old==null||old.rest()==null?"":old.rest().toString(),false);
        Spinner equipment=choices(Lang.labels(StrengthStore.equipment()));
        if(old!=null) equipment.setSelection(Math.max(0,Arrays.asList(StrengthStore.equipment()).indexOf(old.equipment())));
        String[] profiles=Arrays.stream(Profile.values()).map(p -> Lang.label(p.label)).toArray(String[]::new);
        Spinner profile=choices(profiles);
        if(old!=null) profile.setSelection(old.profile().ordinal());
        String[] primary={old==null?"":old.primary()}, secondary={old==null?"":old.secondary()};
        boolean custom=old==null||old.own();
        if(custom) {
            form.addView(name);form.addView(equipment);form.addView(profile);
            action(form,Lang.s(R.string.msg_primary_muscles),false,() -> pickMuscles(Lang.s(R.string.msg_primary_muscles),primary));
            action(form,Lang.s(R.string.msg_secondary_muscles_muscles_secondai),false,() -> pickMuscles(Lang.s(R.string.msg_secondary_muscles_muscles_secondai),secondary));
        }
        form.addView(rest);
        dialog(old==null?Lang.s(R.string.msg_new_exercise):Lang.exercise(old),form,() -> {
            String value=name.getText().toString().trim();
            if(value.isEmpty()||primary[0].isEmpty()) throw new IllegalArgumentException(Lang.s(R.string.msg_enter_a_name_and_a_primary_muscle));
            List<String> main=Arrays.asList(primary[0].split(","));
            if(!secondary[0].isEmpty() && Arrays.stream(secondary[0].split(",")).anyMatch(main::contains))
                throw new IllegalArgumentException(Lang.s(R.string.msg_a_muscle_can_t_be_in_both_groups));
            Integer seconds=Measures.integer(rest.getText().toString());
            String gear=custom?StrengthStore.equipment()[equipment.getSelectedItemPosition()]:old.equipment();
            Profile type=custom?Profile.values()[profile.getSelectedItemPosition()]:old.profile();
            run(() -> store.saveExercise(old==null?null:old.id(),value,gear,primary[0],secondary[0],type,seconds),after,null);
        });
    }

    private void pickMuscles(String title,String[] value) {
        String[] names=StrengthStore.muscles();
        List<String> current=Arrays.asList(value[0].split(","));
        boolean[] selected=new boolean[names.length];
        for(int i=0;i<names.length;i++) selected[i]=current.contains(names[i]);
        new AlertDialog.Builder(this).setTitle(title).setMultiChoiceItems(Lang.labels(names),selected,(d,i,on) -> selected[i]=on)
                .setNegativeButton(Lang.s(R.string.msg_cancel),null).setPositiveButton(Lang.s(R.string.msg_apply),(d,w) -> {
                    List<String> result=new ArrayList<>();
                    for(int i=0;i<names.length;i++) if(selected[i]) result.add(names[i]);
                    value[0]=String.join(",",result);
                }).show();
    }

    private void routines() {
        layout(Lang.s(R.string.msg_templates_programmes));
        action(body,Lang.s(R.string.msg_new_template),true,() -> editRoutine(null,null));
        action(body,Lang.s(R.string.msg_new_folder),false,() -> {
            EditText name=field(Lang.s(R.string.msg_name), "");
            dialog(Lang.s(R.string.msg_new_folder),name,() -> {
                String value=name.getText().toString();
                run(() -> store.createFolder(value),this::redraw,null);
            });
        });
        load(() -> {
            List<Folder> folders=store.folders();
            return new RoutineList(folders,store.routines());
        }, data -> {
            for(Folder folder:data.folders()){
                LinearLayout head=row();
                head.addView(text(folder.name(),19,colors.ink),new LinearLayout.LayoutParams(0,-2,1));
                head.addView(button("⋯",(Lang.s(R.string.msg_folder_options_for)+" ")+folder.name(),() -> editFolder(folder)));
                body.addView(head);
                for(Routine plan:data.routines()) if(folder.id().equals(plan.folder())) routineLink(plan);
            }
            for(Routine plan:data.routines()) if(plan.folder()==null) routineLink(plan);
            restoreScroll();
        });
    }
    private record RoutineList(List<Folder> folders,List<Routine> routines) {}

    private void editFolder(Folder folder) {
        new AlertDialog.Builder(this).setTitle(folder.name()).setItems(new String[]{Lang.s(R.string.msg_rename),Lang.s(R.string.msg_delete)},(d,i) -> {
            if(i==0){
                EditText name=field(Lang.s(R.string.msg_name),folder.name());
                dialog(Lang.s(R.string.msg_rename_folder),name,() -> {
                    String updated=name.getText().toString();
                    run(() -> store.editFolder(folder.id(),updated),this::redraw,null);
                });
            }else confirm(Lang.s(R.string.msg_delete_folder),Lang.s(R.string.msg_your_templates_will_be_kept_outside_the_fold),
                    () -> run(() -> store.editFolder(folder.id(),null),this::redraw,null));
        }).show();
    }

    private void routineLink(Routine plan) {
        dragPlan(line(body,plan.name(),"","›",()->open(()->routineDetail(plan))),plan);
    }

    private void routineDetail(Routine routine) {
        new RoutineViews(this).detail(routine.id());
    }

    void editRoutine(String id,Workout source) {
        RoutineDraft[] retained={null};
        open(() -> {
            layout(Lang.s(R.string.msg_template));
            if(retained[0]!=null) { showDraft(retained[0]); return; }
            load(() -> {
                Workout value=id==null?source:store.routine(id);
                List<Routine> all=store.routines();
                String folder=all.stream().filter(r -> r.id().equals(id)).map(Routine::folder)
                        .filter(java.util.Objects::nonNull).findFirst().orElse(null);
                return new RoutineDraft(id,folder,value,store.folders(),source!=null && !source.routine());
            }, draft -> { retained[0]=draft;showDraft(draft); });
        });
    }

    private void showDraft(RoutineDraft draft) {
        editor=new WorkoutEditor(this,null,draft);
        editor.render();
        restoreScroll();
    }

    void routineSaved() { editor=null;pop(); }

    void chooseRoutineFrom(Workout workout) {
        load(store::routines,routines -> {
            if(routines.isEmpty()){message(Lang.s(R.string.msg_no_templates_to_update));return;}
            String[] names=routines.stream().map(Routine::name).toArray(String[]::new);
            new AlertDialog.Builder(this).setTitle(Lang.s(R.string.msg_update_template)).setItems(names,(d,i) ->
                    confirm((Lang.s(R.string.msg_update)+" ")+names[i]+" » ?", Lang.s(R.string.msg_completed_sets_will_become_your_new_targets),
                            () -> load(() -> store.saveRoutine(routines.get(i).id(),routines.get(i).folder(),names[i],
                                    workout.note(),workout.items(),true),key -> message(Lang.s(R.string.msg_template_updated))))).show();
        });
    }

    void history(String exercise,String month) {
        layout(Lang.s(R.string.msg_history_historique));
        YearMonth selected=month==null?YearMonth.now():YearMonth.parse(month);
        LinearLayout calendar=row();
        calendar.addView(button("‹",Lang.s(R.string.msg_previous_month),() -> replacePage(() -> history(exercise,selected.minusMonths(1).toString()))));
        TextView label=text(selected.format(java.time.format.DateTimeFormatter.ofPattern("LLLL yyyy",Lang.locale())),18,colors.ink);
        calendar.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        calendar.addView(button("›",Lang.s(R.string.msg_next_month),() -> replacePage(() -> history(exercise,selected.plusMonths(1).toString()))));
        body.addView(calendar);
        load(() -> StrengthProgress.calendar(store,exercise,selected), days -> {
            LinearLayout week=null;
            int first=selected.atDay(1).getDayOfWeek().getValue()-1;
            for(String name:Lang.english()?new String[]{"M","T","W","T","F","S","S"}:new String[]{"L","M","M","J","V","S","D"}){
                if(week==null){week=row();body.addView(week);}
                TextView day=text(name,13,colors.muted);day.setGravity(Gravity.CENTER);
                week.addView(day,new LinearLayout.LayoutParams(0,dp(32),1));
            }
            for(int i=0;i<42;i++){
                if(i%7==0){week=row();body.addView(week);}
                int day=i-first+1;
                TextView cell=day<=0||day>selected.lengthOfMonth()?text("",14,colors.muted):
                        button(Integer.toString(day),selected.atDay(day).toString(),
                                days.contains(day)?() -> historyDay(exercise,selected.atDay(day)):null);
                cell.setPadding(0,0,0,0);cell.setGravity(Gravity.CENTER);cell.setTextColor(days.contains(day)?colors.accent:colors.muted);
                if(days.contains(day)) cell.setBackground(shape(colors.tint,12));
                week.addView(cell,new LinearLayout.LayoutParams(0,dp(48),1));
            }
            if(month!=null) action(body,Lang.s(R.string.msg_all_dates),false,() -> replacePage(() -> history(exercise,null)));
            historyPage(body,exercise,month,null);
        });
    }

    private void historyDay(String exercise,LocalDate day) {
        load(() -> StrengthProgress.day(store,exercise,day), entries -> new AlertDialog.Builder(this)
                .setTitle(day.toString()).setItems(entries.stream().map(Entry::name).toArray(String[]::new),
                        (dialog,which) -> open(() -> workout(entries.get(which).id()))).show());
    }

    private void historyPage(LinearLayout list,String exercise,String month,Entry before) {
        load(() -> store.history(exercise,month,before), rows -> {
            if(rows.isEmpty() && before==null) list.addView(text(Lang.s(R.string.msg_no_completed_workouts),16,colors.muted));
            for(Entry entry:rows)line(list,entry.name(),shortDate(entry.day())+" · "+entry.day().substring(0,4),(entry.ended()-entry.started())/60000+(" "+Lang.s(R.string.msg_min_min_alt)),()->open(()->workout(entry.id())));
            if(rows.size()==30){
                Button more=action(list,Lang.s(R.string.msg_show_more_afficher_plus),false,null);
                more.setOnClickListener(v -> {list.removeView(more);historyPage(list,exercise,month,rows.get(rows.size()-1));});
            }
            restoreScroll();
        });
    }

    private Runnable refreshSettings;
    void refreshOnReturn(){refreshSettings=page;}
    @Override protected void onResume(){
        super.onResume();
        if(page!=null && displayedEnglish!=Lang.english())redraw();
        if(refreshSettings!=null&&refreshSettings==page)
            run(()->StrengthRestEffects.reconcile(this),this::redraw,null);
        refreshSettings=null;
    }

    private void settings() {
        layout(Lang.s(R.string.msg_settings_parametres));
        StrengthRestPanel.settings(this);
        action(body,pounds?Lang.s(R.string.msg_unit_lb):Lang.s(R.string.msg_unit_kg),false,() -> {
            boolean next=!pounds;
            run(() -> store.preferenceSet("pounds",next?"1":"0"),() -> {pounds=next;redraw();},null);
        });
        StrengthProgress.settings(this);
    }

    void exportCsv(String exercise){
        csvExercise=exercise;
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/csv")
                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"cap2027-musculation.csv"),EXPORT_CSV);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=EXPORT_CSV||result!=RESULT_OK||data==null||data.getData()==null)return;
        String exercise=csvExercise;
        load(() -> {
            String csv=org.example.cap.strength.data.StrengthAnalytics.csv(store,exercise);
            try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
                if(out==null)throw new java.io.IOException(Lang.s(R.string.msg_file_unavailable));
                out.write(csv.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            return true;
        },ignored -> message(Lang.s(R.string.msg_csv_exported)));
    }

    <T> void load(Callable<T> read,Consumer<T> render) { work(read,render,null); }
    void run(Runnable task,Runnable done,View control) {
        work(() -> {task.run();return null;},ignored -> {if(done!=null)done.run();},control);
    }

    private <T> void work(Callable<T> task,Consumer<T> render,View control) {
        int version=generation;
        if(control!=null) control.setEnabled(false);
        StrengthStore.IO.execute(() -> {
            try {
                T result=task.call();
                runOnUiThread(() -> {
                    if(control!=null) control.setEnabled(true);
                    if(!isFinishing()&&!isDestroyed()&&version==generation) render.accept(result);
                });
            } catch(Exception failure) {
                android.util.Log.w("Cap2027","Strength operation",failure);
                runOnUiThread(() -> {
                    if(control!=null) control.setEnabled(true);
                    if(!isFinishing()&&!isDestroyed()&&version==generation)
                        message(failure instanceof android.database.SQLException || failure.getMessage()==null
                                ?Lang.s(R.string.msg_couldn_t_complete_the_action_try_again):failure.getMessage());
                });
            }
        });
    }

    int dp(int value) {return Math.round(value*getResources().getDisplayMetrics().density);}
    LinearLayout column() {LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);return box;}
    LinearLayout row() {LinearLayout box=new LinearLayout(this);box.setGravity(Gravity.CENTER_VERTICAL);return box;}
    LinearLayout form() {LinearLayout box=column();box.setPadding(dp(20),dp(4),dp(20),0);return box;}
    GradientDrawable shape(int fill,int radius) {GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));return d;}
    LinearLayout card(LinearLayout parent) {
        LinearLayout box=column();
        box.setBackground(shape(colors.surface,24));
        box.setPadding(dp(12),dp(8),dp(12),dp(8));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(6),0,dp(6));
        parent.addView(box,p);return box;
    }
    TextView text(String value,int sp,int color) {
        TextView t=new TextView(this);t.setText(value);t.setTextSize(sp);t.setTypeface(colors.body);t.setTextColor(color);return t;
    }
    Button button(String value,String description,Runnable click) {
        Button b=new Button(this);
        b.setAllCaps(false);b.setTypeface(colors.body);b.setText(value);b.setTextColor(colors.ink);
        b.setContentDescription(description);b.setMinHeight(dp(48));b.setMinWidth(dp(44));b.setMinimumWidth(dp(44));b.setStateListAnimator(null);
        android.animation.StateListAnimator press=new android.animation.StateListAnimator();
        press.addState(new int[]{android.R.attr.state_pressed},scale(b,.955f,85));
        press.addState(new int[]{},scale(b,1f,230));
        b.setStateListAnimator(press);
        b.setPadding(dp(8),0,dp(8),0);b.setBackground(buttonBackground(android.graphics.Color.TRANSPARENT));
        if(click!=null)b.setOnClickListener(v -> click.run());else b.setClickable(false);
        return b;
    }
    private static android.animation.Animator scale(View view,float to,long duration){
        android.animation.ObjectAnimator a=android.animation.ObjectAnimator.ofPropertyValuesHolder(view,
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X,to),
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y,to));
        a.setDuration(duration);
        a.setInterpolator(new android.view.animation.PathInterpolator(.2f,.78f,.22f,1.12f));
        return a;
    }
    Button action(LinearLayout list,String title,boolean primary,Runnable click) {
        Button b=button(title,title,click);
        if(!primary){b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);b.setTextColor(colors.accent);}
        if(primary){b.setTextSize(17);b.setTextColor(colors.onAccent);b.setBackground(buttonBackground(colors.accent));}
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0,dp(4),0,dp(4));list.addView(b,p);return b;
    }
    android.graphics.drawable.Drawable buttonBackground(int fill){
        return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(
                (colors.ink&0xffffff)|0x20000000),shape(fill,18),null);
    }
    EditText field(String hint,String value) {
        EditText e=new EditText(this);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4096)});
        e.setTypeface(colors.body);e.setTextColor(colors.ink);e.setHintTextColor(colors.muted);
        e.setTextSize(16);e.setHint(hint);e.setText(value);e.setMinHeight(dp(48));
        e.setBackground(shape(colors.background,14));
        e.setPadding(dp(12),dp(10),dp(12),dp(10));
        e.setId(View.generateViewId());
        return e;
    }
    EditText numeric(String hint,String value,boolean decimal) {
        EditText e=field(hint,value);
        e.setSingleLine(true);
        e.setKeyListener(android.text.method.DigitsKeyListener.getInstance(decimal?"0123456789.,":"0123456789"));
        e.setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER
                |(decimal?android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL:0));
        e.setText(value);
        e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        return e;
    }
    Spinner choices(String[] values) {
        Spinner spinner=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);spinner.setMinimumHeight(dp(48));return spinner;
    }
    static String[] withAll(String all,String[] entries) {
        String[] out=new String[entries.length+1];out[0]=all;System.arraycopy(entries,0,out,1,entries.length);return out;
    }
    void onChoice(Spinner spinner,Runnable callback) {
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> a,View v,int i,long id){callback.run();}
            @Override public void onNothingSelected(android.widget.AdapterView<?> a){}
        });
    }
    void confirm(String title,String info,Runnable action) {
        AlertDialog confirm=new AlertDialog.Builder(this).setTitle(title).setMessage(info).setNegativeButton(Lang.s(R.string.msg_cancel),null)
                .setPositiveButton(Lang.s(R.string.msg_confirm),(d,w) -> action.run()).show();
        styleDialog(confirm);
    }
    void dialog(String title,View form,Runnable save) {
        ScrollView content=new ScrollView(this);content.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(content)
                .setNegativeButton(Lang.s(R.string.msg_cancel),null).setPositiveButton(Lang.s(R.string.msg_save),null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try{save.run();dialog.dismiss();}catch(RuntimeException failure){message(failure.getMessage());}
        }));
        dialog.show();
        styleDialog(dialog);
    }
    private void styleDialog(AlertDialog dialog){
        if(dialog.getWindow()!=null){
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.InsetDrawable(shape(colors.surface,26),dp(12)));
        }
        for(int id:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE}){
            Button b=dialog.getButton(id);
            if(b!=null){
                b.setAllCaps(false);b.setTypeface(colors.body,android.graphics.Typeface.BOLD);
                b.setTextColor(id==AlertDialog.BUTTON_POSITIVE?colors.accent:colors.muted);
            }
        }
    }
    void message(String text) {Toast.makeText(this,text==null?Lang.s(R.string.msg_action_unavailable):Lang.label(text),Toast.LENGTH_SHORT).show();}

    static final class TextChange implements android.text.TextWatcher {
        private final Runnable change;
        TextChange(Runnable change){this.change=change;}
        @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
        @Override public void onTextChanged(CharSequence s,int start,int before,int count){change.run();}
        @Override public void afterTextChanged(android.text.Editable s){}
    }
}
