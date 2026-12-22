package org.example.cap;

import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import androidx.core.graphics.PathParser;
import androidx.core.view.ViewCompat;
import org.example.cap.strength.data.StrengthStore.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import static android.view.ViewGroup.LayoutParams.*;

/** Programmes on the strength dashboard and their read-only preview. */
final class RoutineViews {
    private final DateTimeFormatter DATE=DateTimeFormatter.ofPattern(Lang.english()?"MMM d, yyyy":"d MMM yyyy",Lang.locale());
    private static final String CLOCK="M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0M12 7v5l3 2";
    private static final String FOLDER="M3 19V5h7l2 2h9v12H3ZM3 10h18";
    private static final String ADD="M12 5v14M5 12h14";
    private static final String NEXT="M9 6l6 6-6 6";
    private final StrengthActivity ui;
    private final CapTheme c;

    RoutineViews(StrengthActivity ui){this.ui=ui;c=ui.colors;}
    private int dp(int n){return ui.dp(n);}
    private static LinearLayout.LayoutParams weight(){return new LinearLayout.LayoutParams(0,WRAP_CONTENT,1);}
    private String date(String day){return day==null?Lang.s(R.string.msg_never):LocalDate.parse(day).format(DATE);}
    private static String label(int sets,String name){return sets>0?sets+" × "+name:name;}
    private TextView bold(String text,int sp){
        TextView v=ui.text(text,sp,c.ink);v.setTypeface(c.body,Typeface.BOLD);return v;
    }
    private View symbol(String path,int size,int color){
        Path shape=PathParser.createPathFromPathData(path);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.8f);paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);paint.setColor(color);
        return new View(ui){
            @Override protected void onDraw(Canvas canvas){
                float scale=dp(size)/24f;
                canvas.save();canvas.translate(getWidth()/2f-12*scale,getHeight()/2f-12*scale);
                canvas.scale(scale,scale);canvas.drawPath(shape,paint);canvas.restore();
            }
            @Override public CharSequence getAccessibilityClassName(){return isClickable()?Button.class.getName():super.getAccessibilityClassName();}
        };
    }
    private void icon(LinearLayout row,String path,String title,Runnable action){
        View v=symbol(path,22,c.accent);v.setContentDescription(title);v.setTooltipText(title);
        v.setTag(title);v.setFocusable(true);v.setBackground(ui.buttonBackground(0));
        v.setOnClickListener(t->{ui.haptics.play("tap");action.run();});
        row.addView(v,new LinearLayout.LayoutParams(dp(48),dp(48)));
    }
    void section(List<RoutineCard> plans,boolean idle,Runnable manage){
        LinearLayout header=ui.row();header.setPadding(0,dp(14),0,dp(4));
        TextView title=bold(Lang.s(R.string.msg_templates)+plans.size()+")",20);
        ViewCompat.setAccessibilityHeading(title,true);header.addView(title,weight());
        Runnable create=()->ui.editRoutine(null,null);
        icon(header,ADD,Lang.s(R.string.msg_new_template),create);
        icon(header,FOLDER,Lang.s(R.string.msg_manage_templates),manage);
        ui.body.addView(header);
        if(plans.isEmpty()){
            Button first=ui.action(ui.body,Lang.s(R.string.msg_create_template),false,create);
            first.setBackground(ui.buttonBackground(c.surface));first.setGravity(Gravity.CENTER);
            return;
        }
        android.content.res.Configuration config=ui.getResources().getConfiguration();
        boolean pair=plans.size()>1&&config.screenWidthDp>=344&&config.fontScale<=1.2f;
        for(int i=0;i<plans.size();){
            // The parent scroll view supplies unbounded height. Both columns must measure
            // their content first, otherwise an all-MATCH_PARENT row can collapse to zero.
            LinearLayout row=ui.row();row.setGravity(Gravity.TOP|Gravity.START);
            row.setBaselineAligned(false);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT);
            p.bottomMargin=dp(10);ui.body.addView(row,p);
            row.addView(card(plans.get(i++),idle),weight());
            if(pair){
                row.addView(new Space(ui),new LinearLayout.LayoutParams(dp(10),1));
                View next=i<plans.size()?card(plans.get(i++),idle):new Space(ui);
                row.addView(next,weight());
            }
        }
    }

    private View card(RoutineCard data,boolean idle){
        Routine plan=data.plan();
        LinearLayout box=ui.column();box.setTag("routine-"+plan.id());
        box.setPadding(dp(13),dp(3),dp(4),dp(12));
        android.graphics.drawable.GradientDrawable surface=ui.shape(c.surface,16);
        surface.setStroke(Math.max(1,dp(1)),(c.line&0xffffff)|0x99000000);
        box.setBackground(surface);box.setForeground(ui.buttonBackground(0));
        box.setFocusable(true);box.setOnClickListener(v->{
            ui.haptics.play("tap");ui.open(()->detail(plan.id()));
        });
        ui.dragPlan(box,plan);
        LinearLayout head=ui.row();box.addView(head);
        TextView title=bold(plan.name(),17);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(title,weight());more(head,plan.id(),plan.name(),false,idle);
        StringBuilder preview=new StringBuilder();
        for(RoutineMove move:data.moves()){
            if(preview.length()>0)preview.append(", ");
            preview.append(label(move.sets(),move.name()));
            if(preview.length()>180)break;
        }
        TextView summary=ui.text(preview.length()==0?Lang.s(R.string.msg_no_exercises):preview.toString(),14,c.muted);
        summary.setPadding(0,0,dp(8),0);summary.setLines(3);summary.setEllipsize(TextUtils.TruncateAt.END);
        summary.setLineSpacing(dp(1),1);summary.setGravity(Gravity.TOP|Gravity.START);
        box.addView(summary);
        box.addView(new Space(ui),new LinearLayout.LayoutParams(1,dp(10)));
        LinearLayout time=ui.row();time.addView(symbol(CLOCK,15,c.muted),new LinearLayout.LayoutParams(dp(16),dp(18)));
        TextView day=ui.text(date(data.lastDay()),13,c.muted);
        day.setContentDescription((Lang.s(R.string.msg_last_performed_derniere_seance)+" ")+day.getText());day.setPadding(dp(5),0,0,0);
        time.addView(day,weight());box.addView(time);
        return box;
    }
    private void more(LinearLayout row,String id,String name,boolean detail,boolean idle){
        Button more=ui.button("•••",(Lang.s(R.string.msg_actions_for)+" ")+name,null);
        more.setTextColor(c.accent);more.setPadding(0,0,0,0);more.setTextSize(15);
        more.setOnClickListener(v->menu(v,id,detail,idle));
        row.addView(more,new LinearLayout.LayoutParams(dp(44),dp(48)));
    }
    private void menu(View anchor,String id,boolean detail,boolean idle){
        ui.haptics.play("tap");
        LinearLayout panel=ui.column();panel.setPadding(dp(6),dp(6),dp(6),dp(6));
        PopupWindow window=new PopupWindow(panel,Math.min(dp(232),ui.root.getWidth()-dp(32)),WRAP_CONTENT,true);
        window.setBackgroundDrawable(ui.shape(c.surface,16));window.setElevation(dp(9));window.setOutsideTouchable(true);
        Runnable after=detail?ui::back:ui::redraw;
        if(!detail&&idle)option(panel,window,Lang.s(R.string.msg_start_workout),()->ui.start(id));
        option(panel,window,Lang.s(R.string.msg_edit),()->ui.editRoutine(id,null));
        option(panel,window,Lang.s(R.string.msg_duplicate),()->ui.load(()->ui.store.routine(id),value->ui.editRoutine(null,value)));
        option(panel,window,Lang.s(R.string.msg_archive),()->ui.confirm(Lang.s(R.string.msg_archive_template),Lang.s(R.string.msg_it_will_be_removed_from_your_templates),
                ()->ui.run(()->ui.store.archiveRoutine(id,false),after,null)));
        option(panel,window,Lang.s(R.string.msg_delete),()->ui.confirm(Lang.s(R.string.msg_delete_template),Lang.s(R.string.msg_your_workout_history_will_be_kept),
                ()->ui.run(()->ui.store.archiveRoutine(id,true),after,null))).setTextColor(c.danger);
        window.showAsDropDown(anchor,0,0,Gravity.END);
    }
    private Button option(LinearLayout panel,PopupWindow window,String label,Runnable action){
        Button button=ui.action(panel,label,false,()->{window.dismiss();action.run();});
        button.setTextColor(c.ink);return button;
    }

    private record Preview(Workout plan,String day,String active){}
    void detail(String id){
        ui.layout("");
        ui.bar.removeViewAt(1);
        ui.bar.addView(new Space(ui),weight());
        ui.load(()->new Preview(ui.store.routine(id),ui.store.lastRoutineDay(id),ui.store.active()),data->{
            Workout plan=data.plan();
            if(plan==null){ui.body.addView(ui.text(Lang.s(R.string.msg_template_unavailable),16,c.muted));return;}
            more(ui.bar,id,plan.name(),true,data.active()==null);
            TextView title=ui.text(plan.name(),37,c.ink);title.setTypeface(c.title);
            ViewCompat.setAccessibilityHeading(title,true);ui.body.addView(title);
            LinearLayout last=ui.row();last.setPadding(0,dp(7),0,dp(13));
            last.addView(symbol(CLOCK,17,c.muted),new LinearLayout.LayoutParams(dp(18),dp(20)));
            TextView day=ui.text((Lang.s(R.string.msg_last_performed_derniere_seance)+" ")+date(data.day()),15,c.muted);
            day.setPadding(dp(6),0,0,0);last.addView(day,weight());ui.body.addView(last);
            if(!plan.note().trim().isEmpty()){
                TextView note=ui.text(plan.note(),15,c.muted);note.setPadding(0,0,0,dp(12));ui.body.addView(note);
            }
            for(Item item:plan.items())exercise(item);
            if(plan.items().isEmpty())ui.action(ui.body,Lang.s(R.string.msg_add_exercises),false,()->ui.editRoutine(id,null));
            LinearLayout footer=ui.column();footer.setPadding(dp(16),dp(8),dp(16),dp(10));
            View border=new View(ui);border.setBackgroundColor(c.line);
            ui.root.addView(border,new LinearLayout.LayoutParams(MATCH_PARENT,1));
            Button start=ui.action(footer,data.active()==null?Lang.s(R.string.msg_start_workout):Lang.s(R.string.msg_resume_active_workout),true,()->{
                ui.haptics.play("tap");
                if(data.active()==null)ui.start(id);else ui.open(()->ui.workout(data.active()));
            });
            start.setTag("routine-start");start.setMinHeight(dp(54));
            ui.root.addView(footer,new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT));
            ui.body.setAlpha(0f);ui.body.animate().alpha(1f).setDuration(150);
            ui.restoreScroll();
        });
    }
    private void exercise(Item item){
        Exercise e=item.exercise();LinearLayout row=ui.row();row.setMinimumHeight(dp(70));
        row.setPadding(0,dp(8),0,dp(8));row.setBackground(ui.buttonBackground(0));
        FrameLayout tile=new FrameLayout(ui);
        String name=Lang.exercise(e).trim();
        TextView placeholder=ui.text(name.isEmpty()?"·":name.substring(0,name.offsetByCodePoints(0,1)).toUpperCase(Lang.locale()),19,c.accent);
        placeholder.setGravity(Gravity.CENTER);placeholder.setBackground(ui.shape(c.tint,11));
        tile.addView(placeholder);
        ExerciseThumb thumb=new ExerciseThumb(ui);tile.addView(thumb);
        thumb.bind(!e.own()&&e.id().startsWith("cap:")?e.id().substring(4):null);
        tile.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        row.addView(tile,new LinearLayout.LayoutParams(dp(56),dp(44)));
        LinearLayout labels=ui.column();labels.setPadding(dp(12),0,dp(4),0);
        labels.addView(bold(label(item.series().size(),Lang.exercise(e)),16));
        labels.addView(ui.text(Lang.muscles(e.primary()),14,c.muted));row.addView(labels,weight());
        row.addView(symbol(NEXT,18,c.muted),new LinearLayout.LayoutParams(dp(22),dp(32)));
        row.setOnClickListener(v->{ui.haptics.play("tap");ui.showExercise(e,0);});
        ui.body.addView(row);
    }
}
