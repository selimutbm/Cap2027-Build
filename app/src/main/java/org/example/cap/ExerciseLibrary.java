package org.example.cap;

import android.app.Dialog;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import androidx.core.graphics.PathParser;
import androidx.core.view.ViewCompat;
import org.example.cap.strength.data.StrengthStore.Exercise;
import org.example.cap.ExerciseIndex.Entry;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;
import static android.view.ViewGroup.LayoutParams.*;
import static org.example.cap.ExerciseIndex.*;

final class ExerciseLibrary {
    private static final String SEARCH="M17 10a7 7 0 1 1-14 0 7 7 0 0 1 14 0zM15 15l6 6";
    private static final String FILTER="M3 5h18l-7 8v5l-4 2v-7Z";
    private static final String SORT="M7 20V4m-4 4 4-4 4 4M17 4v16m-4-4 4 4 4-4";
    private static final String STAR="m12 3 2.8 5.8 6.4.9-4.6 4.5 1.1 6.4-5.7-3-5.7 3 1.1-6.4-4.6-4.5 6.4-.9Z";
    private static final String PLUS="M12 5v14M5 12h14";
    private final DateTimeFormatter DATE=DateTimeFormatter.ofPattern(Lang.english()?"MM/dd/yy":"dd/MM/yy",Lang.locale())
            .withZone(ZoneId.systemDefault());
    private final StrengthActivity ui;
    private final CapTheme c;
    private final Consumer<Exercise> choose;
    private final Set<String> groups=new HashSet<>(),types=new HashSet<>();
    private boolean favorites,searching;
    private String query="";
    private int sort,first,offset;
    private ExerciseIndex index;
    private ListView list;
    private Rows rows;
    private EditText search;
    private TextView empty;
    private View find,filter,order,pins;
    private final int touch;

    ExerciseLibrary(StrengthActivity ui,Consumer<Exercise> choose){
        this.ui=ui;this.choose=choose;c=ui.colors;touch=ui.dp(48);
    }

    void show(){
        ui.layout(choose==null?Lang.s(R.string.msg_exercises):Lang.s(R.string.msg_choose_exercise));
        // Keep the existing back button, giving the title its own line as in the journal.
        View title=ui.bar.getChildAt(1);
        ui.bar.removeView(title);
        ui.bar.addView(new Space(ui),new LinearLayout.LayoutParams(0,1,1));
        find=icon(SEARCH,Lang.s(R.string.msg_search),v->toggleSearch());
        filter=icon(FILTER,Lang.s(R.string.msg_filter),v->filters());
        order=icon(SORT,Lang.s(R.string.msg_sort),this::sortMenu);
        pins=icon(STAR,Lang.s(R.string.msg_favorites),v->{favorites=!favorites;refresh(true);});
        icon(PLUS,Lang.s(R.string.msg_new_exercise),v->ui.exerciseForm(null,()->{reset();reload();}));
        ui.root.removeView(ui.scroll);
        ui.scroll.removeView(ui.body);
        ui.scroll=null;
        ui.body.setPadding(ui.dp(16),0,ui.dp(16),0);
        ui.root.addView(ui.body,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        ui.body.addView(title,new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT));
        search=ui.field(Lang.s(R.string.msg_exercise_muscle_or_equipment),query);
        search.setTag("exercise-query");
        search.setSingleLine(true);search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setBackground(ui.shape(c.surface,12));search.setPadding(ui.dp(12),0,ui.dp(12),0);
        search.setVisibility(searching?View.VISIBLE:View.GONE);
        search.addTextChangedListener(new StrengthActivity.TextChange(()->{query=search.getText().toString();refresh(true);}));
        search.setOnEditorActionListener((v,id,event)->{hideKeyboard();return true;});
        ui.body.addView(search);
        list=new ListView(ui);
        list.setTag("exercise-list");
        list.setDivider(null);list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setPadding(0,ui.dp(6),0,ui.dp(16));list.setClipToPadding(false);
        rows=new Rows();list.setAdapter(rows);
        ui.body.addView(list,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        empty=ui.text("",16,c.muted);empty.setGravity(Gravity.CENTER);
        ui.body.addView(empty,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        list.setEmptyView(empty);
        empty.setOnClickListener(v->reset());
        reload();
    }

    private void reload(){
        index=null;filter.setEnabled(false);
        ui.load(()->new ExerciseIndex(ui.store.library()),data->{
            index=data;filter.setEnabled(true);refresh(false);
        });
    }
    private void refresh(boolean top){
        active(find,searching);active(filter,!groups.isEmpty()||!types.isEmpty());
        active(order,sort!=0);active(pins,favorites);
        if(top){first=0;offset=0;}
        if(index==null)return;
        rows.entries=index.select(query,favorites,groups,types,sort);
        rows.notifyDataSetChanged();
        list.setSelectionFromTop(Math.min(first,Math.max(0,rows.getCount()-1)),offset);
        empty.setText((favorites?Lang.s(R.string.msg_no_favorites):Lang.s(R.string.msg_no_exercises))+Lang.s(R.string.msg_nreset));
    }
    private void remember(){
        first=list.getFirstVisiblePosition();
        offset=list.getChildCount()==0?0:list.getChildAt(0).getTop()-list.getPaddingTop();
    }
    private void reset(){
        groups.clear();types.clear();favorites=false;
        search.setText("");refresh(true);
    }
    private void hideKeyboard(){
        ui.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(),0);
        ui.root.requestFocus();
    }
    private void toggleSearch(){
        searching=!searching;
        search.setVisibility(searching?View.VISIBLE:View.GONE);active(find,searching);
        if(searching){
            search.requestFocus();search.setSelection(query.length());
            search.post(()->{if(search.hasFocus())ui.getSystemService(InputMethodManager.class)
                    .showSoftInput(search,InputMethodManager.SHOW_IMPLICIT);});
        }else{hideKeyboard();search.setText("");}
    }
    private void open(Entry item){
        if(!list.isShown())return;
        hideKeyboard();remember();
        if(choose==null)ui.showExercise(item.exercise(),0);
        else ui.selectExercise(choose,item.exercise());
    }
    private void active(View button,boolean on){
        button.setSelected(on);button.setBackground(ui.buttonBackground(on?c.tint:0));
        button.invalidate();
    }
    private View icon(String d,String description,View.OnClickListener action){
        Path path=PathParser.createPathFromPathData(d);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStrokeWidth(1.8f);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeCap(Paint.Cap.ROUND);
        View v=new View(ui){
            @Override protected void onDraw(Canvas canvas){
                paint.setColor(isSelected()?c.accent:c.ink);
                paint.setStyle(isSelected()&&d.equals(STAR)?Paint.Style.FILL_AND_STROKE:Paint.Style.STROKE);
                float unit=ui.dp(23)/24f;
                canvas.save();canvas.translate(getWidth()/2f-12*unit,getHeight()/2f-12*unit);
                canvas.scale(unit,unit);canvas.drawPath(path,paint);canvas.restore();
            }
            @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        };
        v.setContentDescription(description);v.setTooltipText(description);v.setTag(description);
        v.setFocusable(true);v.setOnClickListener(action);active(v,false);
        ui.bar.addView(v,new LinearLayout.LayoutParams(touch,touch));
        return v;
    }

    private void sortMenu(View anchor){
        hideKeyboard();
        LinearLayout box=ui.column();box.setPadding(ui.dp(6),ui.dp(6),ui.dp(6),ui.dp(6));
        PopupWindow menu=new PopupWindow(box,Math.min(ui.dp(242),ui.root.getWidth()-ui.dp(32)),WRAP_CONTENT,true);
        menu.setBackgroundDrawable(ui.shape(c.surface,16));menu.setElevation(ui.dp(6));menu.setOutsideTouchable(true);
        for(int i=0;i<SORTS.length;i++){
            int mode=i;
            Button b=ui.button(Lang.label(SORTS[i]),Lang.label(SORTS[i]),()->{sort=mode;menu.dismiss();refresh(true);});
            b.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            if(i==sort){b.setText("✓  "+Lang.label(SORTS[i]));b.setTextColor(c.accent);b.setBackground(ui.buttonBackground(c.tint));}
            box.addView(b,new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT));
        }
        menu.showAsDropDown(anchor,0,0,Gravity.END);
    }

    private void filters(){
        hideKeyboard();
        Set<String> body=new HashSet<>(groups),kind=new HashSet<>(types);
        Dialog dialog=new Dialog(ui);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box=ui.column();box.setPadding(ui.dp(16),ui.dp(16),ui.dp(16),ui.dp(8));
        box.setBackground(ui.shape(c.surface,26));
        TextView title=ui.text("",22,c.ink);box.addView(title);
        Runnable count=()->title.setText(Lang.s(R.string.msg_filters)+index.select(query,favorites,body,kind,0).size()+")");
        count.run();
        ScrollView scroll=new ScrollView(ui);LinearLayout content=ui.column();scroll.addView(content);
        box.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT,1));
        int width=Math.min(ui.dp(440),ui.body.getWidth()-ui.dp(28));
        List<Button> chips=new ArrayList<>();
        section(content,Lang.s(R.string.msg_body_part),GROUPS,body,width-ui.dp(32),count,chips);
        section(content,Lang.s(R.string.msg_category),TYPES,kind,width-ui.dp(32),count,chips);
        LinearLayout actions=ui.row();actions.setPadding(0,ui.dp(10),0,0);
        actions.addView(ui.button(Lang.s(R.string.msg_reset),Lang.s(R.string.msg_reset),()->{
            body.clear();kind.clear();for(Button chip:chips)mark(chip,false);count.run();
        }));
        actions.addView(new Space(ui),new LinearLayout.LayoutParams(0,1,1));
        Button ok=ui.button(Lang.s(R.string.msg_apply),Lang.s(R.string.msg_apply),()->{
            groups.clear();groups.addAll(body);types.clear();types.addAll(kind);
            dialog.dismiss();refresh(true);
        });
        ok.setBackground(ui.buttonBackground(c.accent));ok.setTextColor(c.onAccent);
        actions.addView(ok,new LinearLayout.LayoutParams(ui.dp(98),WRAP_CONTENT));box.addView(actions);
        dialog.setContentView(box);
        Window window=dialog.getWindow();window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        dialog.show();window.setLayout(width,WRAP_CONTENT);CapTheme.enter(box);
    }
    private void section(LinearLayout parent,String name,String[] choices,Set<String> selected,
                         int width,Runnable count,List<Button> chips){
        TextView heading=ui.text(name,16,c.ink);heading.setTypeface(c.body,Typeface.BOLD);
        heading.setPadding(0,ui.dp(16),0,ui.dp(5));parent.addView(heading);
        LinearLayout line=null;int used=0,gap=ui.dp(5);
        for(String choice:choices){
            Button b=ui.button(Lang.label(choice),Lang.label(choice),null);b.setTextSize(14);b.setMinHeight(ui.dp(42));b.setMinimumHeight(ui.dp(42));
            b.setOnClickListener(v->{
                if(!selected.add(choice))selected.remove(choice);
                mark(b,selected.contains(choice));count.run();
            });
            mark(b,selected.contains(choice));chips.add(b);
            b.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.AT_MOST),0);
            if(line==null||used+gap+b.getMeasuredWidth()>width){line=ui.row();parent.addView(line);used=0;}
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT);
            p.leftMargin=used==0?0:gap;p.topMargin=gap;
            line.addView(b,p);used+=p.leftMargin+b.getMeasuredWidth();
        }
    }
    private void mark(Button b,boolean selected){
        b.setSelected(selected);b.setTextColor(selected?c.onAccent:c.ink);
        b.setBackground(ui.buttonBackground(selected?c.accent:c.background));
    }

    private final class Rows extends BaseAdapter {
        List<Entry> entries=Collections.emptyList();
        public int getCount(){return entries.size();}
        public Entry getItem(int position){return entries.get(position);}
        public long getItemId(int position){return position;}
        public View getView(int position,View recycled,ViewGroup parent){
            Cell cell=recycled==null?new Cell():(Cell)recycled.getTag();
            Entry item=getItem(position);
            cell.bind(item,sort==0&&(position==0||!getItem(position-1).letter().equals(item.letter())));
            return cell.box;
        }
    }

    private final class Cell {
        final LinearLayout box=ui.column(),line=ui.row();
        final TextView letter=ui.text("",19,c.accent),name=ui.text("",16,c.ink),meta=ui.text("",13,c.muted);
        final TextView initial=ui.text("",19,c.accent),stat=ui.text("",12,c.muted);
        final ExerciseThumb thumb=new ExerciseThumb(ui);
        Cell(){
            box.setTag(this);
            letter.setTypeface(c.body,Typeface.BOLD);letter.setPadding(0,ui.dp(10),0,ui.dp(2));
            ViewCompat.setAccessibilityHeading(letter,true);box.addView(letter);box.addView(line);
            line.setMinimumHeight(ui.dp(67));line.setPadding(0,ui.dp(7),ui.dp(4),ui.dp(7));
            line.setBackground(ui.buttonBackground(0));
            FrameLayout tile=new FrameLayout(ui);
            initial.setGravity(Gravity.CENTER);initial.setBackground(ui.shape(c.tint,11));
            tile.addView(initial);tile.addView(thumb);tile.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            line.addView(tile,new LinearLayout.LayoutParams(ui.dp(56),ui.dp(44)));
            LinearLayout labels=ui.column();labels.setPadding(ui.dp(12),0,ui.dp(5),0);
            name.setTypeface(c.body,Typeface.BOLD);labels.addView(name);labels.addView(meta);
            line.addView(labels,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
            line.addView(stat);
        }
        void bind(Entry item,boolean header){
            Exercise e=item.exercise();letter.setVisibility(header?View.VISIBLE:View.GONE);letter.setText(item.letter());
            initial.setText(item.letter());
            thumb.bind(e.own()||!e.id().startsWith("cap:")?null:e.id().substring(4));
            name.setText(Lang.exercise(e));meta.setText(Lang.muscles(e.primary())+(e.equipment().equals("Autre")?"":" · "+Lang.label(e.equipment())));
            String value=item.row().sessions()==0?"":sort==2?DATE.format(Instant.ofEpochMilli(item.row().last())):Integer.toString(item.row().sessions());
            stat.setText((e.favorite()?"★  ":"")+value);stat.setTextColor(e.favorite()?c.accent:c.muted);
            line.setOnClickListener(v->open(item));
            line.setOnLongClickListener(v->{remember();ui.run(()->ui.store.favorite(e),ExerciseLibrary.this::reload,line);return true;});
            ViewCompat.replaceAccessibilityAction(line,androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_LONG_CLICK,
                    e.favorite()?Lang.s(R.string.msg_remove_from_favorites):Lang.s(R.string.msg_add_to_favorites),(v,args)->v.performLongClick());
        }
    }
}
