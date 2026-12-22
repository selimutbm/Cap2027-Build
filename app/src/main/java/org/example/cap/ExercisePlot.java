package org.example.cap;

import android.graphics.*;
import android.view.*;
import android.widget.TextView;
import org.example.cap.strength.data.ExerciseStats.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.LongFunction;

/** Canvas stays local to the plot. A vertical drag belongs to the ScrollView. */
final class ExercisePlot extends View {
    private final DateTimeFormatter DATE=DateTimeFormatter.ofPattern(Lang.english()?"MMM d, yy":"d MMM yy",Lang.locale());
    private record Point(double instant,long value,String date,int index){}
    private final List<Point> samples=new ArrayList<>();
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final StrengthActivity ui;
    private final LongFunction<String> format;
    private final TextView label;
    private final Metric metric;
    private int chosen;
    private long min=Long.MAX_VALUE,max=Long.MIN_VALUE;
    private float[] x,y;
    private float startX,startY;
    private boolean drag;
    private final float pad;
    ExercisePlot(StrengthActivity ui,List<Session> sessions,LocalDate since,Metric metric,LongFunction<String> format,TextView label){
        super(ui);this.ui=ui;this.format=format;this.label=label;this.metric=metric;pad=ui.dp(8);
        p.setTypeface(ui.colors.body);p.setTextSize(ui.dp(11));p.setStrokeCap(Paint.Cap.ROUND);
        int index=0;
        for(Session session:sessions){
            Row row=session.first;Long value=session.points.get(metric);index++;
            if(value==null||row.day().isBefore(since))continue;
            double instant=row.day().toEpochDay()+java.time.Instant.ofEpochMilli(row.started())
                    .atZone(java.time.ZoneId.of(row.zone())).toLocalTime().toSecondOfDay()/86400d;
            samples.add(new Point(instant,value,row.day().format(DATE),index));
            min=Math.min(min,value);max=Math.max(max,value);
        }
        if(empty())return;
        chosen=samples.size()-1;
        setClickable(true);setFocusable(true);update();
    }
    boolean empty(){return samples.isEmpty();}
    private void update(){
        Point point=samples.get(chosen);
        label.setText(format.apply(point.value));
        setContentDescription(Lang.label(metric.title)+" · "+point.date+" · "+label.getText());invalidate();
    }
    private void choose(int i){
        if(i==chosen)return;chosen=i;ui.haptics.play("tap");update();
    }
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){
        x=new float[samples.size()];y=new float[x.length];
        double first=samples.get(0).instant,last=samples.get(x.length-1).instant;
        for(int i=0;i<x.length;i++){
            Point pt=samples.get(i);
            double f=x.length==1?.5:last==first?i/(x.length-1d):(pt.instant-first)/(last-first);
            x[i]=(float)(pad+(w-pad*2)*f);
            y[i]=(float)(pad+(h-pad*4)*(max==min?.5:(max-pt.value)/(double)(max-min)));
        }
    }
    @Override protected void onDraw(Canvas c){
        float w=getWidth(),bottom=getHeight()-pad*3;
        p.setColor(ui.colors.line);p.setStrokeWidth(1);
        for(int i=0;i<3;i++){float v=pad+(bottom-pad)*i/2;c.drawLine(0,v,w,v,p);}
        p.setColor(ui.colors.muted);p.setTextAlign(Paint.Align.LEFT);
        float baseline=getHeight()-pad*.73f;
        if(x.length>1){
            c.drawText(samples.get(0).date,0,baseline,p);
            p.setTextAlign(Paint.Align.RIGHT);c.drawText(samples.get(x.length-1).date,w,baseline,p);
        }
        p.setColor(ui.colors.accent);p.setTextAlign(Paint.Align.CENTER);
        if(chosen!=0&&chosen!=x.length-1||x.length==1)c.drawText(samples.get(chosen).date,w/2,baseline,p);
        c.drawLine(x[chosen],pad,x[chosen],bottom,p);
        p.setStrokeWidth(Math.max(2,pad*.23f));
        for(int i=0;i<x.length;i++){
            if(i>0&&samples.get(i).index==samples.get(i-1).index+1)c.drawLine(x[i-1],y[i-1],x[i],y[i],p);
            c.drawCircle(x[i],y[i],pad*.31f,p);
        }
        p.setColor(ui.colors.background);c.drawCircle(x[chosen],y[chosen],pad*.85f,p);
        p.setColor(ui.colors.accent);c.drawCircle(x[chosen],y[chosen],pad*.58f,p);
    }
    private void nearest(float px){
        int i=0;while(i+1<x.length&&px>(x[i]+x[i+1])/2)i++;choose(i);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                startX=e.getX();startY=e.getY();drag=false;getParent().requestDisallowInterceptTouchEvent(true);break;
            case MotionEvent.ACTION_MOVE:
                if(!drag&&Math.abs(e.getY()-startY)>pad&&Math.abs(e.getY()-startY)>Math.abs(e.getX()-startX)){
                    getParent().requestDisallowInterceptTouchEvent(false);return true;
                }
                if(Math.abs(e.getX()-startX)>pad)drag=true;
                if(drag)nearest(e.getX());break;
            case MotionEvent.ACTION_UP:
                nearest(e.getX());if(!drag)super.performClick();getParent().requestDisallowInterceptTouchEvent(false);break;
            case MotionEvent.ACTION_CANCEL:getParent().requestDisallowInterceptTouchEvent(false);break;
        }
        return true;
    }
    @Override public boolean performClick(){choose((chosen+1)%x.length);return super.performClick();}
}
