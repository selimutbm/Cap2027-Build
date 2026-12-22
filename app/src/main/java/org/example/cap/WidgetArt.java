package org.example.cap;

import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.util.TypedValue;
import android.widget.RemoteViews;
import java.util.ArrayList;
import java.util.function.Consumer;
import static org.example.cap.WidgetData.*;

/** Keep the 4.5.0 composition in dp. The launcher draws text, icons and shapes.
 * Only the gauge arc and the irregular weight path need pixels in the parcel. */
final class WidgetArt {
    private final Typeface dm,bold;
    private final int ink,muted,accent,on;
    private final int[] tones;
    private final boolean light;
    private final String pkg;
    private final RemoteViews root;
    private final Batch batch;
    private final float density;
    private final TextPaint paint=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private int parent;
    private float width,height;

    // Share one cap across all orientations/sizes. An unused allowance from a
    // small variant remains available to the larger one. Never shrink glyphs.
    static final class Batch {
        private final double budget;
        final float density;
        private long pixels;
        private final ArrayList<Consumer<Float>> paths=new ArrayList<>();
        Batch(float density,double budget){this.density=density;this.budget=budget;}
        void finish(){
            float scale=pixels<=budget?1f:(float)Math.sqrt(budget/pixels);
            for(Consumer<Float> job:paths)job.accept(scale);
            paths.clear();
        }
    }

    WidgetArt(Context c,boolean light,RemoteViews root,Batch batch){
        this.light=light;this.root=root;this.batch=batch;density=batch.density;pkg=c.getPackageName();
        dm=android.graphics.Typeface.DEFAULT;
        bold=Typeface.create(dm,Typeface.BOLD);
        ink=light?0xff202b22:0xfff4f3e9;muted=light?0xff536154:0xffb2bfb4;
        accent=light?0xff455e29:0xffdbed9c;on=light?Color.WHITE:0xff18231b;
        tones=light?new int[]{accent,0xffa64633,0xff916316,0xff466689}:new int[]{accent,0xfff8a18e,0xffe5bf6c,0xffa0c4ef};
    }
    private int px(float dp){return Math.round(dp*density);}
    private void begin(int id,float w,float h){
        parent=id;width=w;height=h;
        root.removeAllViews(id);
    }
    private void shape(int drawable,float x,float y,float right,float bottom){
        RemoteViews layer=new RemoteViews(pkg,R.layout.widget_layer);
        layer.setImageViewResource(R.id.widget_layer,drawable);
        layer.setViewPadding(R.id.widget_layer,px(x),px(y),px(width-right),px(height-bottom));
        root.addView(parent,layer);
    }
    private void box(int drawable){shape(drawable,2,2,width-2,height-2);}
    private void text(String value,float x,float y,float max,float size,int color,boolean heavy,boolean center){
        int layout=heavy?(center?R.layout.widget_bold_center:R.layout.widget_bold)
                        :(center?R.layout.widget_normal_center:R.layout.widget_normal);
        RemoteViews label=new RemoteViews(pkg,layout);
        paint.setTypeface(heavy?bold:dm);paint.setTextSize(size*density);
        float len=paint.measureText(value);
        int limit=Math.max(1,px(max));
        float font=len<=limit?size:Math.max(Math.min(10,size),size*(limit-1)/len);
        label.setTextViewText(R.id.widget_type,value);
        label.setTextColor(R.id.widget_type,color);
        label.setTextViewTextSize(R.id.widget_type,TypedValue.COMPLEX_UNIT_PX,font*density);
        // Asymmetric insets put the vertical font centre on the original baseline.
        int offset=px(2*y-height);
        float left=center?x-max/2:x;
        label.setViewPadding(R.id.widget_type,Math.max(0,px(left)),Math.max(0,offset),
            Math.max(0,px(width-left-max)),Math.max(0,-offset));
        root.addView(parent,label);
    }
    private void twoLines(String value,float x,float y,float max,float size,int color,boolean heavy){
        // Keep both lines at the same size, with a break near the visual midpoint.
        String clean=value.replace('\n',' ').trim();
        int split=-1,best=clean.length();
        for(int i=1;i<clean.length()-1;i++)if(clean.charAt(i)==' '&&Math.abs(clean.length()-2*i)<best){
            split=i;best=Math.abs(clean.length()-2*i);
        }
        if(split<0){text(clean,x,y,max,size,color,heavy,false);return;}
        String a=clean.substring(0,split),b=clean.substring(split+1);
        paint.setTypeface(heavy?bold:dm);paint.setTextSize(size*density);
        float fitted=Math.max(10,Math.min(size,size*max*density/Math.max(1,Math.max(paint.measureText(a),paint.measureText(b)))));
        text(a,x,y-fitted*.54f,max,fitted,color,heavy,false);
        text(b,x,y+fitted*.54f,max,fitted,color,heavy,false);
    }
    void header(int w,String date){
        begin(R.id.w_brand,w,32);
        float pad=w>75?7:2;
        shape(light?R.drawable.widget_day_mark:R.drawable.widget_night_mark,pad-2,0,pad+18,32);
        text("2027",pad+21,16,Math.min(w-pad-21,55),16,ink,true,false);
        if(!date.isEmpty())text(date,(w+65)*.5f,16,w-80,12,muted,false,true);
        root.setImageViewResource(R.id.w_options,light?R.drawable.widget_day_options:R.drawable.widget_night_options);
    }
    void action(int id,Item action,int w,boolean primary){
        begin(id,w,44);
        box(primary?(light?R.drawable.widget_day_accent:R.drawable.widget_night_accent)
                   :(light?R.drawable.widget_day_tint:R.drawable.widget_night_tint));
        String icon=switch(action.key()){case "weigh","food-entry"->"+  ";case "start"->"›  ";default->"";};
        text(icon+action.title(),w/2f,22,w-20,14,primary?on:accent,true,true);
    }
    private void path(float l,float t,float r,float b,Consumer<Canvas> draw){
        int cell=parent;
        int left=Math.max(0,px(l)),top=Math.max(0,px(t));
        int right=Math.max(0,px(width-r)),bottom=Math.max(0,px(height-b));
        int w=Math.max(1,px(width)-left-right),h=Math.max(1,px(height)-top-bottom);
        batch.pixels+=(long)w*h;
        batch.paths.add(scale->{
            int bw=Math.max(1,(int)(w*scale)),bh=Math.max(1,(int)(h*scale));
            Bitmap image=Bitmap.createBitmap(bw,bh,Bitmap.Config.ARGB_8888);
            image.setDensity(Bitmap.DENSITY_NONE);
            Canvas canvas=new Canvas(image);
            canvas.scale((float)bw/w,(float)bh/h);canvas.translate(-left,-top);
            canvas.scale(density,density);
            draw.accept(canvas);
            RemoteViews overlay=new RemoteViews(pkg,R.layout.widget_layer);
            overlay.setViewPadding(R.id.widget_layer,left,top,right,bottom);
            overlay.setImageViewBitmap(R.id.widget_layer,image);
            root.addView(cell,overlay);
        });
    }
    private static Paint pen(int color,float width){
        Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(width);pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);pen.setColor(color);
        return pen;
    }
    void chart(int id,Metric m,int width,int height,boolean featured,boolean compact){
        float w=width,h=height,mid=w/2;
        begin(id,w,h);
        int color=tones[m.color()];
        box(featured&&m.color()==0?(light?R.drawable.widget_day_tint:R.drawable.widget_night_tint)
                                  :(light?R.drawable.widget_day_surface:R.drawable.widget_night_surface));
        boolean ring=featured&&m.fraction()>=0&&m.color()==0;
        boolean detail=!compact&&h>=107&&!m.hint().isEmpty();
        if(ring&&h>=64){
            float bottom=detail?33:19;
            float radius=Math.min((w-21)/2,(h-bottom-7)/1.86f);
            float cy=radius+8,stroke=Math.min(8,Math.max(4,radius*.14f));
            RectF arc=new RectF(mid-radius,cy-radius,mid+radius,cy+radius);
            float margin=stroke*.65f+1;
            path(arc.left-margin,arc.top-margin,arc.right+margin,cy+radius*.71f+margin,g->{
                g.drawArc(arc,135,270,false,pen((color&0xffffff)|0x2a000000,stroke));
                float progress=(float)m.fraction();
                Paint line=pen(color,stroke);
                if(progress>0)g.drawArc(arc,135,270*progress,false,line);
                double angle=Math.toRadians(135+270*progress);
                line.setStyle(Paint.Style.FILL);
                g.drawCircle(mid+radius*(float)Math.cos(angle),cy+radius*(float)Math.sin(angle),stroke*.64f,line);
            });
            text(m.value(),mid,cy,radius*1.72f,Math.min(37,radius*.72f),ink,true,true);
            text(m.label(),mid,h-bottom+4,w-16,Math.min(14,Math.max(10,w*.084f)),ink,true,true);
            if(detail)text(m.hint(),mid,h-12,w-15,11,muted,false,true);
        }else if(h<63){
            boolean inline=h<45;
            if(m.label().length()>19&&h>=46){
                twoLines(m.label(),10,h*.36f,w*.67f,11,muted,false);
                text(m.value(),w*.835f,h*.43f,w*.26f,15,color,true,true);
            }else if(inline){
                text(m.label(),10,h*.5f,w*.46f-9,11,muted,false,false);
                text(m.value(),w*.73f,h*.5f,w*.54f-10,15,color,true,true);
            }else{
                text(m.label(),12,h*.31f,w-23,11,muted,false,false);
                text(m.value(),12,h*.66f,w-23,Math.min(20,h*.34f),ink,true,false);
            }
            if(m.fraction()>=0&&h>=40)bar(m,w,h-6,2);
        }else{
            float pad=Math.min(16,w*.09f);
            boolean plot=m.trend()!=null&&m.trend().length>1&&h>=83&&!compact;
            boolean number=m.value().matches(".*[0-9].*")||m.value().equals("—");
            float y=h>=100?21:h*.24f;
            if(m.label().length()>19&&h>=90)twoLines(m.label(),pad,y,w-pad*2,12,muted,false);
            else text(m.label(),pad,y,w-pad*2,Math.min(14,w*.1f),muted,false,false);
            float valueY=plot?h*.43f:h*.51f;
            if(!number&&m.value().length()>13){
                twoLines(m.value(),pad,valueY,w-pad*2,15,ink,true);
            }else text(m.value(),pad,valueY,w-pad*2,Math.min(35,h*.3f),m.color()==0?ink:color,true,false);
            if(plot)plot(m,pad,w-pad,h*.64f,h-14,color);
            else{
                if(detail)text(m.hint(),pad,h*.74f,w-pad*2,12,muted,false,false);
                if(m.fraction()>=0)bar(m,w,h-13,5);
            }
        }
    }
    private int track(){return light?R.drawable.widget_day_track:R.drawable.widget_night_track;}
    private int tone(int index){
        return switch(index){
            case 1->light?R.drawable.widget_day_red:R.drawable.widget_night_red;
            case 2->light?R.drawable.widget_day_ochre:R.drawable.widget_night_ochre;
            case 3->light?R.drawable.widget_day_blue:R.drawable.widget_night_blue;
            default->light?R.drawable.widget_day_green:R.drawable.widget_night_green;
        };
    }
    private void bar(Metric m,float w,float y,float thick){
        float pad=Math.max(11,w*.09f),r=thick/2;
        shape(track(),pad-r,y-r,w-pad+r,y+r);
        if(m.fraction()>0)shape(tone(m.color()),pad-r,y-r,pad+(w-2*pad)*(float)m.fraction()+r,y+r);
    }
    private void plot(Metric m,float l,float r,float top,float bottom,int color){
        double[] a=m.trend();
        double min=java.util.Arrays.stream(a).min().orElse(0),max=java.util.Arrays.stream(a).max().orElse(0);
        if(m.route().equals("weight")){
            path(l-4,top-4,r+5,bottom+5,g->{
                Path line=new Path();float y=0;
                for(int i=0;i<a.length;i++){
                    float x=l+(r-l)*i/(a.length-1);
                    y=top+(bottom-top)*(max==min?.5f:(float)((max-a[i])/(max-min)));
                    if(i==0)line.moveTo(x,y);else line.lineTo(x,y);
                }
                Paint stroke=pen(color,2.4f);
                g.drawPath(line,stroke);stroke.setStyle(Paint.Style.FILL);g.drawCircle(r,y,3.3f,stroke);
            });
        }else{
            float pitch=(r-l)/a.length;
            for(int i=0;i<a.length;i++){
                float x=l+i*pitch;
                shape(track(),x,top,x+pitch-4,bottom);
                if(a[i]>0)shape(tone(m.color()),x,bottom-(float)(a[i]/max)*(bottom-top),x+pitch-4,bottom);
            }
        }
    }
}
