package org.example.cap;

import android.app.NotificationManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.example.cap.strength.data.StrengthStore.Rest;
import org.example.cap.strength.domain.Measures;
import java.util.Locale;

final class StrengthRestPanel {
    final LinearLayout view;
    private final StrengthActivity ui;
    private final String session;
    private final LinearLayout controls;
    private final TextView label;
    private final Runnable tick=this::tick;
    private Rest rest;
    private long deadline,total;
    private final android.widget.FrameLayout bar;
    private final android.view.View fill;
    private long displayed=-1, adjustedAt;
    private float correction;
    private boolean running;
    private int seconds=90;
    private String controlsMode;

    StrengthRestPanel(StrengthActivity ui,String session) {
        this.ui=ui;this.session=session;
        view=ui.column();
        view.setBackground(ui.shape(ui.colors.surface,20));
        view.setPadding(ui.dp(12),ui.dp(4),ui.dp(12),ui.dp(4));
        label=ui.text("",26,ui.colors.ink);
        label.setTypeface(ui.colors.body,android.graphics.Typeface.BOLD);
        label.setFontFeatureSettings("tnum");
        label.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        view.addView(label);
        bar=new android.widget.FrameLayout(ui);
        bar.setBackground(ui.shape((ui.colors.accent & 0x00ffffff) | 0x30000000,4));bar.setClipToOutline(true);
        fill=new android.view.View(ui);
        fill.setBackgroundColor(ui.colors.accent);
        fill.setPivotX(0);
        fill.setScaleX(0);
        bar.addView(fill,-1,-1);
        view.addView(bar,-1,ui.dp(5));
        controls=ui.row();view.addView(controls);
        updateControls("OFF");
    }

    void resume() { running=true;refresh(true); }
    void pause() { running=false;view.removeCallbacks(tick); }
    void refresh() { refresh(false); }
    private void refresh(boolean reconcile) {
        ui.load(() -> {
            if(reconcile)StrengthRestEffects.reconcile(ui);
            Rest s=ui.store.rest(session);
            return new Snapshot(s,SystemClock.elapsedRealtime()+ui.store.remaining(s),s==null?0:StrengthRestEffects.duration(ui,s),Integer.parseInt(ui.store.preference("rest","90")));
        },data -> {
            if(seconds!=data.seconds())controlsMode=null;
            Rest next=data.rest();
            if(running && rest!=null && next!=null && next.revision()!=rest.revision()){
                boolean extended=data.total()==total+30000 && next.mode().equals(rest.mode())
                        && next.revision()==rest.revision()+1 && bar.getVisibility()==0;
                long left="PAUSED".equals(next.mode())?next.remaining():data.deadline()-SystemClock.elapsedRealtime();
                correction=extended?fill.getScaleX()-RestDisplay.elapsed(left,data.total()):0;
                adjustedAt=SystemClock.elapsedRealtime();
            }
            rest=data.rest();deadline=data.deadline();total=data.total();seconds=data.seconds();tick();
        });
    }
    private record Snapshot(Rest rest,long deadline,long total,int seconds){}

    private void tick() {
        view.removeCallbacks(tick);
        if(!running)return;
        String mode=rest==null?"OFF":rest.mode();
        updateControls(mode);
        boolean active="RUNNING".equals(mode);
        if(!active && !"PAUSED".equals(mode)){correction=0;return;}
        long now=SystemClock.elapsedRealtime();
        long left=active?Math.max(0,deadline-now):rest.remaining();
        float fraction=RestDisplay.elapsed(left,total);
        if(correction!=0){
            float remaining=Math.max(0,1-(now-adjustedAt)/240f);
            fraction+=correction*remaining*remaining;
            if(remaining==0)correction=0;
        }
        fill.setScaleX(Math.min(1,Math.max(0,fraction)));
        long value=(left+999)/1000;
        if(displayed!=value){displayed=value;label.setText(RestDisplay.clock(left));}
        if(active && left==0)refresh(true);
        else if(active || correction!=0)view.postOnAnimation(tick);
    }

    private void updateControls(String mode) {
        if(mode.equals(controlsMode))return;
        controlsMode=mode;controls.removeAllViews();
        if("RUNNING".equals(mode)||"PAUSED".equals(mode)){
            bar.setVisibility(0);label.setVisibility(0);
            add(Lang.s(R.string.msg_skip),Lang.s(R.string.msg_skip_rest),"skip",0);
            add("PAUSED".equals(mode)?Lang.s(R.string.msg_resume):Lang.s(R.string.msg_pause),"PAUSED".equals(mode)?Lang.s(R.string.msg_resume_rest):Lang.s(R.string.msg_pause),
                    "PAUSED".equals(mode)?"resume":"pause",0);
            add(Lang.s(R.string.msg_30s),Lang.s(R.string.msg_add_30_seconds),"adjust",30);
        }else{
            bar.setVisibility(8);label.setVisibility(8);
            add((Lang.s(R.string.msg_rest_repos)+" ")+seconds+" s",Lang.s(R.string.msg_start_rest),"start",seconds);
        }
    }
    private void add(String title,String description,String operation,int amount){
        Button button=ui.button(title,description,null);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
        params.setMargins(ui.dp(2),0,ui.dp(2),0);
        controls.addView(button,params);
        button.setOnClickListener(v -> {
            long revision=rest==null?0:rest.revision();
            int duration="start".equals(operation)?seconds:amount;
            ui.run(() -> {
                StrengthRestEffects.command(ui,session,revision,operation,duration);
            },() -> {ui.haptics.play("tap");refresh();},button);
        });
    }
    static String format(long remaining){
        long total=(remaining+999)/1000;
        return String.format(Lang.locale(),"%d:%02d",total/60,total%60);
    }
    static void settings(StrengthActivity ui){
        ui.load(() -> new String[]{ui.store.preference("rest","90"),ui.store.preference("autoRest","1"),
                ui.store.preference("sound","1"),ui.store.preference("vibration","1")},prefs -> {
            ui.action(ui.body,(Lang.s(R.string.msg_default_rest)+" ")+prefs[0]+" s",false,() -> {
                EditText value=ui.numeric(Lang.s(R.string.msg_seconds),prefs[0],false);
                ui.dialog(Lang.s(R.string.msg_default_rest_repos_par_defaut),value,() -> {
                    Integer n=Measures.integer(value.getText().toString());
                    if(n==null||n<1||n>3600)throw new IllegalArgumentException(Lang.s(R.string.msg_enter_1_to_3_600_seconds));
                    ui.run(() -> ui.store.preferenceSet("rest",n.toString()),ui::redraw,null);
                });
            });
            toggle(ui,Lang.s(R.string.msg_auto_rest),"autoRest",prefs[1]);
            ui.section(Lang.s(R.string.msg_end_of_rest),Lang.s(R.string.msg_test),()->org.example.cap.strength.data.StrengthStore.IO.execute(()->RestSignature.play(ui)));
            toggle(ui,Lang.s(R.string.msg_sound),"sound",prefs[2]);
            toggle(ui,Lang.s(R.string.msg_vibration),"vibration",prefs[3]);
            NotificationManager nm=ui.getSystemService(NotificationManager.class);
            if(Build.VERSION.SDK_INT>=36){
                String state=nm.canPostPromotedNotifications()?Lang.s(R.string.msg_allowed):Lang.s(R.string.msg_off_desactivees);
                for(android.service.notification.StatusBarNotification entry:nm.getActiveNotifications()){
                    if(entry.getId()!=StrengthRestEffects.LIVE)continue;
                    android.app.Notification n=entry.getNotification();
                    String status=(n.flags&android.app.Notification.FLAG_PROMOTED_ONGOING)!=0?Lang.s(R.string.msg_promoted):Lang.s(R.string.msg_standard);
                    ui.body.addView(ui.text(status+(n.hasPromotableCharacteristics()?(" "+Lang.s(R.string.msg_eligible)):(" "+Lang.s(R.string.msg_not_eligible))),14,ui.colors.muted));
                }
                ui.action(ui.body,(Lang.s(R.string.msg_live_updates)+" ")+state,false,()->{
                    ui.refreshOnReturn();
                    try{ui.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE,ui.getPackageName()));}
                    catch(android.content.ActivityNotFoundException missing){
                        ui.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,ui.getPackageName()));
                    }
                });
            }
            if(!ui.getSystemService(NotificationManager.class).areNotificationsEnabled()){
                ui.body.addView(ui.text(Lang.s(R.string.msg_rest_shown_in_the_workout_log_notifications),14,ui.colors.muted));
                ui.action(ui.body,Lang.s(R.string.msg_allow_notifications),false,() -> {
                    if(Build.VERSION.SDK_INT>=33 && ui.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                            !=android.content.pm.PackageManager.PERMISSION_GRANTED)
                        ui.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},27);
                    else ui.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE,ui.getPackageName()));
                });
            }
            if(!StrengthRestEffects.exact(ui)){
                ui.body.addView(ui.text(Lang.s(R.string.msg_android_may_delay_alerts_in_the_background),14,ui.colors.muted));
                ui.action(ui.body,Lang.s(R.string.msg_exact_alarm_settings),false,() -> ui.startActivity(new Intent(
                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+ui.getPackageName()))));
            }
        });
    }
    static void toggle(StrengthActivity ui,String label,String key,String value){
        boolean on=!"0".equals(value);
        ui.action(ui.body,label+(on?" · Oui":" · Non"),false,
                () -> ui.run(() -> ui.store.preferenceSet(key,on?"0":"1"),ui::redraw,null));
    }
}
