package org.example.cap;

import android.app.NotificationManager;
import android.content.Context;
import android.media.*;
import android.os.*;
import org.example.cap.strength.data.StrengthStore;

final class RestSignature {
    static final long[] PATTERN={0,120,150,120,150,450};
    private static final AudioAttributes ATTRS=new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
    private static MediaPlayer playing;
    static void play(Context context){
        Context app=context.getApplicationContext();
        StrengthStore store=StrengthStore.get(app);
        boolean sound=!"0".equals(store.preference("sound","1"));
        boolean vibrate=!"0".equals(store.preference("vibration","1"));
        new Handler(Looper.getMainLooper()).post(()->{
            AudioManager audio=app.getSystemService(AudioManager.class);
            if(playing!=null||audio.getRingerMode()==AudioManager.RINGER_MODE_SILENT||
                app.getSystemService(NotificationManager.class).getCurrentInterruptionFilter()!=NotificationManager.INTERRUPTION_FILTER_ALL)return;
            boolean buzz=vibrate&&android.provider.Settings.System.getInt(app.getContentResolver(),
                    android.provider.Settings.System.HAPTIC_FEEDBACK_ENABLED,1)!=0;
            if(sound&&audio.getRingerMode()==AudioManager.RINGER_MODE_NORMAL&&audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION)>0){
                MediaPlayer player=new MediaPlayer();
                playing=player;
                try(android.content.res.AssetFileDescriptor file=app.getResources().openRawResourceFd(R.raw.rest_bells)){
                    player.setAudioAttributes(ATTRS);
                    player.setDataSource(file.getFileDescriptor(),file.getStartOffset(),file.getLength());
                    player.setOnCompletionListener(RestSignature::release);
                    player.setOnErrorListener((p,a,b)->{release(p);return true;});
                    player.setOnPreparedListener(p->{p.start();if(buzz)pulse(app);});
                    player.prepareAsync();
                    return;
                }catch(Exception e){release(player);}
            }
            if(buzz)pulse(app);
        });
    }
    private static void release(MediaPlayer player){
        player.release();
        if(playing==player)playing=null;
    }
    private static void pulse(Context app){
        Vibrator v=app.getSystemService(Vibrator.class);
        if(v!=null&&v.hasVibrator())v.vibrate(VibrationEffect.createWaveform(PATTERN,-1),ATTRS);
    }
}
