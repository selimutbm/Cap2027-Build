package org.example.cap;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;
import static org.example.cap.Lang.s;
import static org.example.cap.WidgetLayout.*;
import static android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID;
import org.example.cap.strength.data.StrengthStore;

/** The launcher and the widget's settings button open the same per-instance editor. */
public final class WidgetSetup extends Activity {
    private int id;
    private Options selection;
    private WidgetData data;
    private CapTheme colors;
    private LinearLayout body;
    private FrameLayout preview;
    private Button save;
    @Override public void onCreate(Bundle saved){
        colors=new CapTheme(this);colors.apply(this);super.onCreate(saved);
        setResult(RESULT_CANCELED);
        id=getIntent().getIntExtra(EXTRA_APPWIDGET_ID,-1);
        var info=AppWidgetManager.getInstance(this).getAppWidgetInfo(id);
        if(info==null||!new ComponentName(this,GoalsWidget.class).equals(info.provider)){finish();return;}
        selection=saved==null?GoalsWidget.options(this,id):new Options(saved.getInt("mode"),saved.getString("focus",""),saved.getInt("theme"),saved.getBoolean("compact"));
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(colors.background);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(dp(18),insets.getSystemWindowInsetTop()+dp(8),dp(18),insets.getSystemWindowInsetBottom()+dp(14));return insets;
        });
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=label(s(R.string.w_configure),30);title.setTypeface(colors.title);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button close=button("×",false);close.setTextSize(24);close.setContentDescription(s(R.string.msg_cancel));
        close.setOnClickListener(v->finish());header.addView(close,dp(44),dp(44));
        root.addView(header,-1,dp(60));
        ScrollView scroll=new ScrollView(this);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        save=button(s(R.string.msg_save),true);save.setTag("widget-save");save.setEnabled(false);save.setTextSize(17);
        save.setOnClickListener(v->{
            GoalsWidget.save(this,id,selection);GoalsWidget.updateAll(this);
            setResult(RESULT_OK,new Intent().putExtra(EXTRA_APPWIDGET_ID,id));finish();
        });
        root.addView(save,-1,dp(52));setContentView(root);
        StrengthStore.IO.execute(()->{
            WidgetData snapshot=WidgetData.read(this,true);
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                data=snapshot;save.setEnabled(true);render();
            });
        });
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        out.putInt("mode",selection.mode());out.putString("focus",selection.focus());
        out.putInt("theme",selection.theme());out.putBoolean("compact",selection.compact());
    }
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView label(String name,int size){
        TextView t=new TextView(this);t.setTypeface(colors.body,Typeface.BOLD);
        t.setText(name);t.setTextColor(colors.ink);t.setTextSize(size);return t;
    }
    private Button button(String text,boolean active){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(15);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(6),0,dp(6),0);
        b.setTypeface(colors.body,Typeface.BOLD);b.setTextColor(active?colors.onAccent:colors.accent);
        GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(dp(22));
        bg.setColor(active?colors.accent:colors.surface);b.setBackground(bg);return b;
    }
    private void heading(int key){
        TextView t=label(s(key),16);t.setPadding(0,dp(16),0,dp(7));body.addView(t);
    }
    private void select(int label,String[] names,int index,java.util.function.IntConsumer onChange){
        heading(label);
        Button b=button(names[index]+"   ⌄",false);b.setTag("choose-"+label);
        b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);b.setPadding(dp(16),dp(8),dp(16),dp(8));
        b.setOnClickListener(v->colors.dialog(this).setTitle(s(label)).setSingleChoiceItems(names,index,(d,i)->{
            d.dismiss();onChange.accept(i);render();
        }).show());body.addView(b,-1,-2);
    }
    private void render(){
        body.removeAllViews();
        Options o=selection;
        preview=new FrameLayout(this);
        int height=dp(161);
        body.addView(preview,-1,height);
        FrameLayout screen=preview;
        screen.post(()->{
            if(screen!=preview||screen.getWidth()<1)return;
            int width=Math.round(screen.getWidth()/getResources().getDisplayMetrics().density);
            var rv=new WidgetLayout(this,id,data,o).render(width,161,getResources().getDisplayMetrics().density);
            View v=rv.apply(this,screen);screen.addView(v,-1,-1);CapTheme.enter(v);
            // Preview taps are inert, especially the shortcut that starts a workout.
            View shield=new View(this);shield.setClickable(true);screen.addView(shield,-1,-1);
            screen.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        });
        select(R.string.w_mode,Arrays.stream(MODES).mapToObj(Lang::s).toArray(String[]::new),o.mode(),
            i->selection=new Options(i,"",o.theme(),o.compact()));
        List<WidgetData.Item> items=choices(data,o.mode());
        int selected=0;
        for(int i=0;i<items.size();i++)if(items.get(i).key().equals(o.focus()))selected=i;
        if(items.size()>1)select(o.mode()==3?R.string.w_template:R.string.w_main,
                items.stream().map(WidgetData.Item::title).toArray(String[]::new),selected,
                i->selection=new Options(o.mode(),items.get(i).key(),o.theme(),o.compact()));
        select(R.string.w_theme,new String[]{s(R.string.w_follow),s(R.string.w_light),s(R.string.w_dark)},o.theme(),
            i->selection=new Options(o.mode(),o.focus(),i,o.compact()));
        heading(R.string.w_density);
        LinearLayout density=new LinearLayout(this);body.addView(density,-1,dp(62));
        for(boolean compact:new boolean[]{false,true}){
            Button b=button(s(compact?R.string.w_compact:R.string.w_rich),compact==o.compact());
            b.setSelected(compact==o.compact());
            b.setOnClickListener(v->{selection=new Options(o.mode(),o.focus(),o.theme(),compact);render();});
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(46),1);
            if(compact)p.leftMargin=dp(6);density.addView(b,p);
        }
    }
}
