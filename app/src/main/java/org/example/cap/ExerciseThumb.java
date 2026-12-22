package org.example.cap;

import android.content.res.AssetFileDescriptor;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Decode only visible rows, separately from workout persistence. Never start a player. */
final class ExerciseThumb extends ImageView {
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private static final LruCache<String,Bitmap> CACHE=new LruCache<>(64);
    private volatile String bound;

    ExerciseThumb(StrengthActivity ui){
        super(ui);
        setBackground(ui.shape(0xffeff0ec,11));
        setClipToOutline(true);
        setScaleType(ScaleType.FIT_CENTER);
    }
    void bind(String key){
        bound=key;
        Bitmap cached=key==null?null:CACHE.get(key);
        setImageBitmap(cached);
        setVisibility(cached==null?INVISIBLE:VISIBLE);
        if(cached!=null||key==null)return;
        AssetManager assets=getResources().getAssets();
        WORKER.execute(()->{
            if(!key.equals(bound))return;
            Bitmap frame=CACHE.get(key);
            if(frame==null){
                frame=decode(assets,key);
                if(frame==null)return;
                CACHE.put(key,frame);
            }
            Bitmap image=frame;
            post(()->{
                if(key.equals(bound)){setImageBitmap(image);setVisibility(VISIBLE);}
            });
        });
    }
    private static Bitmap decode(AssetManager assets,String key){
        try(AssetFileDescriptor fd=assets.openFd("motion/"+key+".mp4")){
            MediaMetadataRetriever reader=new MediaMetadataRetriever();
            try{
                reader.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
                if(Build.VERSION.SDK_INT>=27)
                    return reader.getScaledFrameAtTime(900000,MediaMetadataRetriever.OPTION_CLOSEST,192,144);
                Bitmap frame=reader.getFrameAtTime(900000,MediaMetadataRetriever.OPTION_CLOSEST);
                return frame==null?null:Bitmap.createScaledBitmap(frame,192,144,true);
            }finally{reader.release();}
        }catch(IOException|RuntimeException unavailable){return null;}
    }
}
