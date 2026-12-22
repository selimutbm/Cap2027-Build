package org.example.cap;

import android.content.Context;
import android.content.SharedPreferences;
import org.example.cap.strength.data.StrengthBackupData;
import org.example.cap.strength.data.StrengthStore;
import java.util.UUID;
import java.util.function.Consumer;
import org.json.JSONException;
import org.json.JSONObject;

final class StrengthBackup {
    private static final String RECEIPT="strength_restore_receipt";
    static final String BLOCK="strength";
    enum Checkpoint { PREPARED, JOURNAL_COMMITTED, STRENGTH_PROMOTED }

    private StrengthBackup(){}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("cap2027_local",Context.MODE_PRIVATE);
    }
    private static StrengthBackupData data(Context context){return new StrengthBackupData(StrengthStore.get(context));}

    static String export(Context context,String fallback) throws JSONException {
        synchronized(MainActivity.STORE_LOCK){
            recoverLocked(context);
            String raw=prefs(context).getString("state","");
            JSONObject root=new JSONObject(raw.isEmpty()?fallback:raw);
            root.put(BLOCK,data(context).snapshot());
            if(root.toString().length()>StrengthBackupData.MAX_CHARS)throw new IllegalArgumentException(Lang.s(R.string.msg_backup_too_large));
            return root.toString();
        }
    }

    static String exportRecovery(Context context,String key,String raw) throws JSONException {
        synchronized(MainActivity.STORE_LOCK){
            recoverLocked(context);
            JSONObject block=data(context).recovery(key);
            return block==null?raw:new JSONObject(raw).put(BLOCK,block).toString();
        }
    }

    static String restore(Context context,String expected,String normalized,String block) {
        return restore(context,expected,normalized,block,checkpoint -> {});
    }

    static String restore(Context context,String expected,String normalized,String block,Consumer<Checkpoint> observe) {
        synchronized(MainActivity.STORE_LOCK){
            boolean accepted=false;
            try{
                recoverLocked(context);
                SharedPreferences prefs=prefs(context);
                String original=prefs.getString("state","");
                if(!original.equals(expected))return "conflict";
                JSONObject next=new JSONObject(normalized);
                if(next.optInt("version")!=2||next.optJSONArray("goals")==null
                        ||next.optJSONArray("weight")==null||next.optJSONObject("nutrition")==null)
                    return "invalid";
                next.remove(BLOCK);
                String json=next.toString();
                String operation="recovery_"+System.currentTimeMillis()+"_"+UUID.randomUUID();
                StrengthBackupData data=data(context);
                data.stage(operation,new JSONObject(block));
                observe.accept(Checkpoint.PREPARED);
                SharedPreferences.Editor editor=prefs.edit().putString("state",json).putString(RECEIPT,operation);
                editor.putString(operation,original.isEmpty()?new JSONObject().put("version",2).toString():original);
                if(!editor.commit()){
                    // SharedPreferences can update memory even when its durable write fails.
                    if(prefs.edit().putString("state",original).remove(RECEIPT).remove(operation).commit()){
                        data.discard(operation);
                        return "failed";
                    }
                    return "pending";
                }
                accepted=true;
                observe.accept(Checkpoint.JOURNAL_COMMITTED);
                recoverLocked(context,observe);
                return "ok";
            }catch(RuntimeException|JSONException failure){
                android.util.Log.w("Cap2027","Strength restore",failure);
                return accepted?"pending":"invalid";
            }
        }
    }

    static void recover(Context context) {
        synchronized(MainActivity.STORE_LOCK){recoverLocked(context);}
    }

    private static void recoverLocked(Context context) {
        recoverLocked(context,checkpoint -> {});
    }

    private static void recoverLocked(Context context,Consumer<Checkpoint> observe) {
        StrengthBackupData data=data(context);
        SharedPreferences prefs=prefs(context);
        String receipt=prefs.getString(RECEIPT,null),stage=data.staged();
        try{
            if(receipt!=null&&receipt.equals(stage)){
                StrengthRestEffects.cancelAll(context);
                data.promote(stage);
                observe.accept(Checkpoint.STRENGTH_PROMOTED);
            }else {
                if(receipt!=null&&!data.promoted(receipt))throw new IllegalStateException(Lang.s(R.string.msg_incomplete_workout_restore));
                if(stage!=null)data.discard(stage);
            }
            if(receipt!=null){
                StrengthInsights.syncHabit(context);
                GoalsWidget.updateAll(context);
                try{ReminderReceiver.stateChanged(context,prefs.getString(receipt,"{}"),prefs.getString("state","{}"));}
                catch(JSONException ignored){ReminderReceiver.schedule(context);}
                if(!prefs.edit().remove(RECEIPT).commit())
                    throw new IllegalStateException(Lang.s(R.string.msg_couldn_t_confirm_the_restore));
            }
        }catch(JSONException failure){throw new IllegalStateException(Lang.s(R.string.msg_finish_restoring_workout_data),failure);}
    }
}
