package org.example.cap;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import org.example.cap.strength.data.StrengthStore;
import org.example.cap.strength.domain.Measures;
import java.util.*;

public final class Lang extends org.example.focus.ZenApplication {
    private static Lang app;
    private static Context french;
    private static volatile Context current;
    private static volatile String mode;
    private static final Map<String,Integer> labels=new HashMap<>();
    private static final Map<String,Integer> names=new HashMap<>();

    @Override public void onCreate(){
        super.onCreate();
        app=this;
        french=localized(Locale.FRANCE);
        mode=getSharedPreferences("display_locale",0).getString("mode","fr");
        register();
        apply(false);
    }
    private Context localized(Locale locale){
        Configuration config=new Configuration(getResources().getConfiguration());
        config.setLocale(locale);
        return createConfigurationContext(config);
    }
    public static String systemLanguage(){return app.getResources().getConfiguration().getLocales().get(0).getLanguage();}
    public static String mode(){return mode;}
    public static boolean english(){return current!=french;}
    public static Locale locale(){return english()?Locale.US:Locale.FRANCE;}
    public static String s(int id){return current.getString(id);}
    public static synchronized void choose(String code){
        if(!"system".equals(code)&&!"fr".equals(code)&&!"en".equals(code))return;
        mode=code;
        app.getSharedPreferences("display_locale",0).edit().putString("mode",mode).apply();
        app.apply(true);
    }
    @Override public void onConfigurationChanged(Configuration config){
        super.onConfigurationChanged(config);
        if("system".equals(mode))apply(true);
        GoalsWidget.updateAll(this);
    }
    private synchronized void apply(boolean notify){
        boolean en="en".equals("system".equals(mode)?systemLanguage():mode);
        if(notify && english()==en)return;
        current=en?localized(Locale.US):french;
        Measures.setDecimal(en?'.':',');
        if(notify)StrengthStore.IO.execute(()->{
            if(StrengthStore.get(this).active()!=null)StrengthRestEffects.refresh(this);
            GoalsWidget.updateAll(this);
            ReminderReceiver.channel(this);
            ReminderReceiver.schedule(this);
        });
    }
    public static String label(String raw){
        Integer id=labels.get(raw);
        return id==null?raw:s(id);
    }
    static String[] labels(String[] raw){return Arrays.stream(raw).map(Lang::label).toArray(String[]::new);}
    static String muscles(String raw){return String.join(", ",labels(raw.split(", *")));}
    public static String exercise(StrengthStore.Exercise e){return e.own()?e.name():exercise(e.id(),e.name());}
    public static String exercise(String id,String raw){return predefined(id,raw);}
    static String predefined(String id,String raw){
        Integer res=names.get(id);
        return res!=null && french.getString(res).equals(raw)?s(res):raw;
    }
    static String quantity(int resource,long n){
        return current.getResources().getQuantityString(resource,n==1?1:2);
    }
    private static void register(){
        names.put("step/projecta/projecta_step_0",R.string.w_projecta_step_0);
        names.put("step/projecta/projecta_step_1",R.string.w_projecta_step_1);
        names.put("step/projecta/projecta_step_2",R.string.w_projecta_step_2);
        names.put("step/projecta/projecta_step_3",R.string.w_projecta_step_3);
        names.put("step/projectb/projectb_2027_0",R.string.w_projectb_2027_0);
        names.put("step/projectb/projectb_2027_1",R.string.w_projectb_2027_1);
        names.put("step/projectb/projectb_2027_2",R.string.w_projectb_2027_2);
        names.put("step/projectb/projectb_2027_3",R.string.w_projectb_2027_3);
        names.put("step/projectb/projectb_2027_4",R.string.w_projectb_2027_4);
        names.put("step/projectb/projectb_2027_5",R.string.w_projectb_2027_5);
        names.put("step/projectb/projectb_2027_6",R.string.w_projectb_2027_6);
        names.put("step/projectc/projectc_step_0",R.string.w_projectc_step_0);
        names.put("step/projectc/projectc_step_1",R.string.w_projectc_step_1);
        names.put("step/projectc/projectc_step_2",R.string.w_projectc_step_2);
        names.put("step/projectc/projectc_step_3",R.string.w_projectc_step_3);
        names.put("step/projectc/projectc_step_4",R.string.w_projectc_step_4);
        names.put("step/projectc/projectc_step_5",R.string.w_projectc_step_5);
        for(int id:new int[]{R.string.msg_sets,R.string.msg_weight_charge,R.string.msg_least_assistance,
                R.string.measurement_range,R.string.measurement_number,R.string.measurement_integer}){
            labels.put(french.getString(id),id);
        }
        labels.put(french.getString(R.string.msg_history_historique),R.string.msg_history_historique);
        labels.put(french.getString(R.string.msg_records),R.string.msg_records);
        labels.put(french.getString(R.string.msg_notes_rest_and_superset),R.string.msg_notes_rest_and_superset);
        labels.put(french.getString(R.string.msg_replace),R.string.msg_replace);
        labels.put(french.getString(R.string.msg_move_up),R.string.msg_move_up);
        labels.put(french.getString(R.string.msg_move_down),R.string.msg_move_down);
        labels.put(french.getString(R.string.msg_remove),R.string.msg_remove);
        labels.put(french.getString(R.string.msg_type),R.string.msg_type);
        labels.put(french.getString(R.string.msg_effort_and_bodyweight),R.string.msg_effort_and_bodyweight);
        labels.put(french.getString(R.string.msg_use_suggestion_utiliser_la_prop),R.string.msg_use_suggestion_utiliser_la_prop);
        labels.put(french.getString(R.string.msg_arms),R.string.msg_arms);
        labels.put(french.getString(R.string.msg_back),R.string.msg_back);
        labels.put(french.getString(R.string.msg_cardio),R.string.msg_cardio);
        labels.put(french.getString(R.string.msg_chest),R.string.msg_chest);
        labels.put(french.getString(R.string.msg_core),R.string.msg_core);
        labels.put(french.getString(R.string.msg_full_body),R.string.msg_full_body);
        labels.put(french.getString(R.string.msg_legs),R.string.msg_legs);
        labels.put(french.getString(R.string.msg_shoulders),R.string.msg_shoulders);
        labels.put(french.getString(R.string.msg_barbell),R.string.msg_barbell);
        labels.put(french.getString(R.string.msg_dumbbell),R.string.msg_dumbbell);
        labels.put(french.getString(R.string.msg_machine_other),R.string.msg_machine_other);
        labels.put(french.getString(R.string.msg_bodyweight),R.string.msg_bodyweight);
        labels.put(french.getString(R.string.msg_assisted_bodyweight),R.string.msg_assisted_bodyweight);
        labels.put(french.getString(R.string.msg_reps_only),R.string.msg_reps_only);
        labels.put(french.getString(R.string.msg_duration),R.string.msg_duration);
        labels.put(french.getString(R.string.msg_cable),R.string.msg_cable);
        labels.put(french.getString(R.string.msg_resistance_band),R.string.msg_resistance_band);
        labels.put(french.getString(R.string.msg_kettlebell),R.string.msg_kettlebell);
        labels.put(french.getString(R.string.msg_weighted_bodyweight),R.string.msg_weighted_bodyweight);
        labels.put(french.getString(R.string.msg_last_performed),R.string.msg_last_performed);
        labels.put(french.getString(R.string.msg_biceps),R.string.msg_biceps);
        labels.put(french.getString(R.string.msg_triceps),R.string.msg_triceps);
        labels.put(french.getString(R.string.msg_forearms),R.string.msg_forearms);
        labels.put(french.getString(R.string.msg_quads),R.string.msg_quads);
        labels.put(french.getString(R.string.msg_hamstrings),R.string.msg_hamstrings);
        labels.put(french.getString(R.string.msg_glutes),R.string.msg_glutes);
        labels.put(french.getString(R.string.msg_calves),R.string.msg_calves);
        labels.put(french.getString(R.string.msg_lower_back),R.string.msg_lower_back);
        labels.put(french.getString(R.string.msg_machine),R.string.msg_machine);
        labels.put(french.getString(R.string.msg_estimated_1rm),R.string.msg_estimated_1rm);
        labels.put(french.getString(R.string.msg_max_weight),R.string.msg_max_weight);
        labels.put(french.getString(R.string.msg_volume),R.string.msg_volume);
        labels.put(french.getString(R.string.msg_vol),R.string.msg_vol);
        labels.put(french.getString(R.string.msg_max_reps),R.string.msg_max_reps);
        labels.put(french.getString(R.string.msg_longest_duration),R.string.msg_longest_duration);
        labels.put(french.getString(R.string.msg_longest_distance),R.string.msg_longest_distance);
        labels.put(french.getString(R.string.msg_dist),R.string.msg_dist);
        labels.put(french.getString(R.string.msg_assistance_aide),R.string.msg_assistance_aide);
        labels.put(french.getString(R.string.msg_total_reps),R.string.msg_total_reps);
        labels.put(french.getString(R.string.msg_total_total),R.string.msg_total_total);
        labels.put(french.getString(R.string.msg_total_duration),R.string.msg_total_duration);
        labels.put(french.getString(R.string.msg_total_distance),R.string.msg_total_distance);
        labels.put(french.getString(R.string.msg_weight_and_reps),R.string.msg_weight_and_reps);
        labels.put(french.getString(R.string.msg_distance_and_duration),R.string.msg_distance_and_duration);
        labels.put(french.getString(R.string.msg_warm_up),R.string.msg_warm_up);
        labels.put(french.getString(R.string.msg_drop_set),R.string.msg_drop_set);
        labels.put(french.getString(R.string.msg_failure),R.string.msg_failure);
        labels.put(french.getString(R.string.msg_name),R.string.msg_name);
        labels.put(french.getString(R.string.msg_frequency),R.string.msg_frequency);
        labels.put(french.getString(R.string.msg_other),R.string.msg_other);
        labels.put(french.getString(R.string.msg_default),R.string.msg_default);
        names.put("goal/weight",R.string.msg_sample_0);
        names.put("goal/screen",R.string.msg_sample_2);
        names.put("goal/projecta",R.string.msg_sample_4);
        names.put("goal/projectb",R.string.msg_sample_9);
        names.put("goal/projectc",R.string.msg_sample_18);
        names.put("goal/books",R.string.msg_sample_26);
        names.put("goal/trips",R.string.msg_sample_28);
        names.put("goal/savings",R.string.msg_sample_29);
        names.put("habit/gym",R.string.msg_workout);
        names.put("habit/practice",R.string.msg_sample_30);
        names.put("habit/reading",R.string.msg_reading);
        names.put("cap:bench",R.string.exercise_bench);
        names.put("cap:incline",R.string.exercise_incline);
        names.put("cap:db-bench",R.string.exercise_db_bench);
        names.put("cap:fly",R.string.exercise_fly);
        names.put("cap:push-up",R.string.exercise_push_up);
        names.put("cap:dip",R.string.exercise_dip);
        names.put("cap:dip-loaded",R.string.exercise_dip_loaded);
        names.put("cap:dip-assisted",R.string.exercise_dip_assisted);
        names.put("cap:ohp",R.string.exercise_ohp);
        names.put("cap:db-ohp",R.string.exercise_db_ohp);
        names.put("cap:arnold",R.string.exercise_arnold);
        names.put("cap:lateral",R.string.exercise_lateral);
        names.put("cap:rear",R.string.exercise_rear);
        names.put("cap:face-pull",R.string.exercise_face_pull);
        names.put("cap:pull-up",R.string.exercise_pull_up);
        names.put("cap:chin",R.string.exercise_chin);
        names.put("cap:pull-weighted",R.string.exercise_pull_weighted);
        names.put("cap:pull-assisted",R.string.exercise_pull_assisted);
        names.put("cap:pulldown",R.string.exercise_pulldown);
        names.put("cap:bb-row",R.string.exercise_bb_row);
        names.put("cap:db-row",R.string.exercise_db_row);
        names.put("cap:low-row",R.string.exercise_low_row);
        names.put("cap:pullover",R.string.exercise_pullover);
        names.put("cap:curl",R.string.exercise_curl);
        names.put("cap:hammer",R.string.exercise_hammer);
        names.put("cap:incline-curl",R.string.exercise_incline_curl);
        names.put("cap:pushdown",R.string.exercise_pushdown);
        names.put("cap:overhead-tri",R.string.exercise_overhead_tri);
        names.put("cap:wrist-curl",R.string.exercise_wrist_curl);
        names.put("cap:squat",R.string.exercise_squat);
        names.put("cap:front-squat",R.string.exercise_front_squat);
        names.put("cap:goblet",R.string.exercise_goblet);
        names.put("cap:split",R.string.exercise_split);
        names.put("cap:lunge",R.string.exercise_lunge);
        names.put("cap:press",R.string.exercise_press);
        names.put("cap:leg-ext",R.string.exercise_leg_ext);
        names.put("cap:deadlift",R.string.exercise_deadlift);
        names.put("cap:rdl",R.string.exercise_rdl);
        names.put("cap:curl-leg",R.string.exercise_curl_leg);
        names.put("cap:hip",R.string.exercise_hip);
        names.put("cap:glute-bridge",R.string.exercise_glute_bridge);
        names.put("cap:abduction",R.string.exercise_abduction);
        names.put("cap:calf",R.string.exercise_calf);
        names.put("cap:seated-calf",R.string.exercise_seated_calf);
        names.put("cap:plank",R.string.exercise_plank);
        names.put("cap:side-plank",R.string.exercise_side_plank);
        names.put("cap:dead-bug",R.string.exercise_dead_bug);
        names.put("cap:leg-raise",R.string.exercise_leg_raise);
        names.put("cap:crunch",R.string.exercise_crunch);
        names.put("cap:back-ext",R.string.exercise_back_ext);
        names.put("cap:swing",R.string.exercise_swing);
        names.put("cap:run",R.string.exercise_run);
        names.put("cap:rower",R.string.exercise_rower);
        names.put("cap:cycle",R.string.exercise_cycle);
        names.put("cap:jump-rope",R.string.exercise_jump_rope);
        names.put("cap:walk",R.string.exercise_walk);
    }
}
