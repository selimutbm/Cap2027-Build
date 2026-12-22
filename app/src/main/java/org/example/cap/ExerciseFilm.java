package org.example.cap;

import android.app.Dialog;
import android.content.res.AssetFileDescriptor;
import android.graphics.*;
import android.media.MediaPlayer;
import android.view.*;
import android.widget.*;
import java.io.*;

/** No audio track, one decoder at most, even with all four tabs kept alive. */
final class ExerciseFilm extends FrameLayout implements TextureView.SurfaceTextureListener {
    private final StrengthActivity ui;
    private final String key;
    private final TextureView screen;
    private final Button toggle;
    private MediaPlayer player;
    private boolean wanted,prepared,paused;
    boolean frame;
    private int seek;
    private Dialog expanded;
    private final boolean full;
    static String[] guide(StrengthActivity ui,String key) throws IOException {
        try(BufferedReader in=new BufferedReader(new InputStreamReader(ui.getAssets().open(Lang.english()?"motion/guide-en.txt":"motion/guide.txt"),"UTF-8"))){
            String line;
            while((line=in.readLine())!=null)if(line.startsWith(key+"|"))return line.split("[|]");
        }
        return null;
    }
    ExerciseFilm(StrengthActivity ui,String key,boolean full){
        super(ui);
        this.ui=ui;this.key=key;this.full=full;
        setBackground(ui.shape(0xffeff0ec,16));setClipToOutline(true);
        screen=new TextureView(ui);screen.setSurfaceTextureListener(this);
        addView(screen,new LayoutParams(-1,-1,Gravity.CENTER));
        toggle=ui.button("Ⅱ",Lang.s(R.string.msg_pause),()->{paused=!paused;sync();});
        control(toggle,Gravity.START);
        control(ui.button(full?"×":"↗",full?Lang.s(R.string.msg_close):Lang.s(R.string.msg_expand),()->{
            if(full)expanded.dismiss();else enlarge();
        }),Gravity.END);
        screen.setOnClickListener(v->toggle.performClick());
        screen.setContentDescription(Lang.s(R.string.msg_exercise_demo_play_or_pause));
    }
    private void control(Button button,int gravity){
        button.setTextColor(0xff24372b);button.setTextSize(20);
        button.setBackground(ui.buttonBackground(0xdfffffff));
        LayoutParams p=new LayoutParams(ui.dp(44),ui.dp(44),gravity|Gravity.BOTTOM);
        int m=ui.dp(7);p.setMargins(m,m,m,m);addView(button,p);
    }
    @Override protected void onMeasure(int w,int h){
        int width=MeasureSpec.getSize(w),height=Math.min(width*3/4,(int)(getResources().getDisplayMetrics().heightPixels*(full?.91:.32)));
        if(MeasureSpec.getMode(h)!=MeasureSpec.UNSPECIFIED)height=Math.min(height,MeasureSpec.getSize(h));
        screen.getLayoutParams().width=Math.min(width,height*4/3);
        super.onMeasure(w,MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));
    }
    private void enlarge(){
        if(expanded!=null)return;
        release();
        Dialog dialog=new Dialog(ui,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        expanded=dialog;
        ExerciseFilm child=new ExerciseFilm(ui,key,true);
        child.paused=paused;child.seek=seek;child.expanded=dialog;
        FrameLayout host=new FrameLayout(ui);
        host.addView(child,new LayoutParams(-1,-2,Gravity.CENTER));
        dialog.setContentView(host);
        dialog.setOnDismissListener(d->{
            child.release();paused=child.paused;seek=child.seek;expanded=null;sync();
        });
        dialog.show();child.active(true);
    }
    void active(boolean yes){wanted=yes;sync();}
    private void sync(){
        if(screen==null)return;
        toggle.setText(paused?"▶":"Ⅱ");toggle.setContentDescription(paused?Lang.s(R.string.msg_reading):Lang.s(R.string.msg_pause));
        if(!wanted||!isAttachedToWindow()||getWindowVisibility()!=VISIBLE||!screen.isAvailable()
                ||(expanded!=null&&!full)){
            release();return;
        }
        if(player!=null){
            if(prepared){if(paused)player.pause();else player.start();}
            return;
        }
        try(AssetFileDescriptor fd=getResources().getAssets().openFd("motion/"+key+".mp4")){
            MediaPlayer m=new MediaPlayer();player=m;
            m.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            Surface surface=new Surface(screen.getSurfaceTexture());
            try{m.setSurface(surface);}finally{surface.release();}
            m.setVolume(0,0);m.setLooping(true);
            m.setOnErrorListener((mp,what,extra)->{if(player==mp)failed();return true;});
            m.setOnPreparedListener(mp->{
                if(player!=mp)return;
                prepared=true;
                if(seek>0||paused)mp.seekTo(seek,MediaPlayer.SEEK_CLOSEST);
                if(!paused)mp.start();
            });
            m.prepareAsync();
        }catch(IOException|RuntimeException ex){failed();}
    }
    private void failed(){release();ui.message(Lang.s(R.string.msg_video_unavailable));}
    private void release(){
        if(player==null)return;
        if(prepared)try{seek=player.getCurrentPosition();}catch(IllegalStateException ignored){}
        player.release();player=null;prepared=false;
    }
    @Override protected void onWindowVisibilityChanged(int v){super.onWindowVisibilityChanged(v);sync();}
    @Override protected void onDetachedFromWindow(){release();super.onDetachedFromWindow();}
    public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){sync();}
    public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture t){release();return true;}
    public void onSurfaceTextureUpdated(SurfaceTexture t){frame=true;}
}
