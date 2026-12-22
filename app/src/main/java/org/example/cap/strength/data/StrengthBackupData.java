package org.example.cap.strength.data;
import org.example.cap.Lang;
import org.example.cap.R;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.example.cap.strength.domain.Measures;
import org.example.cap.strength.domain.Measures.Profile;
import org.example.cap.strength.domain.Measures.Set;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class StrengthBackupData {
    public static final int MAX_CHARS=24*1024*1024;
    private static final int MAX_ROWS=400_000;
    private static final int SCHEMA=1;
    private static final int CHUNK_CHARS=32_768;
    private final StrengthStore store;

    public StrengthBackupData(StrengthStore store){this.store=store;}

    public JSONObject snapshot() throws JSONException {
        return snapshot(store.read());
    }

    private static JSONObject snapshot(SQLiteDatabase db) throws JSONException {
        JSONObject data=new JSONObject();
        int count=0;
        for(String table:StrengthDb.SOURCE_TABLES) {
            JSONArray rows=new JSONArray();
            try(Cursor c=db.rawQuery("SELECT * FROM "+table+" ORDER BY 1",null)){
                while(c.moveToNext()){
                    if(++count>MAX_ROWS)throw new IllegalArgumentException(Lang.s(R.string.msg_too_many_rows_in_backup));
                    JSONObject row=new JSONObject();
                    for(int i=0;i<c.getColumnCount();i++){
                        Object value=c.isNull(i)?JSONObject.NULL:c.getType(i)==Cursor.FIELD_TYPE_INTEGER?c.getLong(i):c.getString(i);
                        row.put(c.getColumnName(i),value);
                    }
                    rows.put(row);
                }
            }
            data.put(table,rows);
        }
        String text=data.toString();
        if(text.length()>MAX_CHARS)throw new IllegalArgumentException(Lang.s(R.string.msg_backup_exceeds_the_size_limit));
        return new JSONObject().put("schemaVersion",SCHEMA).put("rows",count).put("sha256",checksum(text)).put("payload",text);
    }

    private static String checksum(String text){
        try{
            byte[] hash=MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder output=new StringBuilder(64);
            for(byte b:hash)output.append(String.format(Locale.ROOT,"%02x",b&255));
            return output.toString();
        }catch(NoSuchAlgorithmException failure){throw new AssertionError(failure);}
    }

    private static JSONObject verify(JSONObject block) throws JSONException {
        if(!Integer.valueOf(SCHEMA).equals(block.get("schemaVersion")))
            throw new IllegalArgumentException(Lang.s(R.string.msg_incompatible_workout_backup_version));
        String payload=block.getString("payload");
        if(!(block.get("payload") instanceof String)||payload.length()>MAX_CHARS||!checksum(payload).equals(block.getString("sha256")))
            throw new IllegalArgumentException(Lang.s(R.string.msg_workout_data_is_incomplete_or_corrupted));
        JSONObject tables=new JSONObject(payload);
        int rows=0;
        if(tables.length()!=StrengthDb.SOURCE_TABLES.length)throw new JSONException(Lang.s(R.string.msg_unexpected_backup_tables));
        for(String table:StrengthDb.SOURCE_TABLES) {
            int count=tables.getJSONArray(table).length();
            if(count>MAX_ROWS-rows)throw new IllegalArgumentException(Lang.s(R.string.msg_too_many_rows_in_backup));
            rows+=count;
        }
        if(!Integer.valueOf(rows).equals(block.get("rows")))throw new JSONException(Lang.s(R.string.msg_incorrect_row_count));
        return tables;
    }

    public void stage(String operation,JSONObject block) throws JSONException {
        JSONObject tables=verify(block);
        SQLiteDatabase db=store.read();
        String previous=snapshot(db).toString();
        db.beginTransaction();
        try{
            replace(db,tables);
        }finally{db.endTransaction();}
        db.beginTransaction();
        try {
            db.insertOrThrow("restore_stage",null,StrengthStore.values("id",operation));
            writeChunks(db,operation,"incoming",block.toString());
            writeChunks(db,operation,"previous",previous);
            db.setTransactionSuccessful();
        } finally {db.endTransaction();}
    }

    public String staged(){
        return StrengthStore.one(store.helper.getReadableDatabase(),"SELECT id FROM restore_stage LIMIT 1",c -> c.getString(0));
    }
    public boolean promoted(String id) {
        return StrengthStore.one(store.helper.getReadableDatabase(),
                "SELECT 1 FROM restore_backup WHERE id=?",c -> c.getInt(0),id)!=null;
    }
    public void discard(String id){
        SQLiteDatabase db=store.helper.getWritableDatabase();
        db.beginTransaction();
        try {
            if(db.delete("restore_stage","id=?",new String[]{id})>0)
                db.delete("restore_chunk","operation=?",new String[]{id});
            db.setTransactionSuccessful();
        } finally {db.endTransaction();}
    }
    public void promote(String id) throws JSONException {
        SQLiteDatabase db=store.helper.getWritableDatabase();
        db.beginTransaction();
        try{
            String staged=StrengthStore.one(db,"SELECT id FROM restore_stage WHERE id=?",c -> c.getString(0),id);
            if(staged!=null){
                replace(db,verify(new JSONObject(readChunks(db,id,"incoming"))));
                db.insertOrThrow("restore_backup",null,StrengthStore.values("id",id));
                db.delete("restore_chunk","operation=? AND kind='incoming'",new String[]{id});
                db.delete("restore_stage","id=?",new String[]{id});
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        StrengthAnalytics.wipeCache();
    }

    public JSONObject recovery(String id) throws JSONException {
        SQLiteDatabase db=store.read();
        String recovery=StrengthStore.one(db,"SELECT id FROM restore_backup WHERE id=?",c -> c.getString(0),id);
        return recovery==null?null:new JSONObject(readChunks(db,id,"previous"));
    }

    private static void writeChunks(SQLiteDatabase db,String id,String kind,String raw){
        int offset=0,position=0;
        while(offset<raw.length()){
            int end=Math.min(raw.length(),offset+CHUNK_CHARS);
            if(end<raw.length()&&Character.isHighSurrogate(raw.charAt(end-1)))end--;
            db.insertOrThrow("restore_chunk",null,StrengthStore.values("operation",id,"kind",kind,
                    "position",position++,"payload",raw.substring(offset,end)));
            offset=end;
        }
    }

    private static String readChunks(SQLiteDatabase db,String id,String kind) throws JSONException {
        StringBuilder text=new StringBuilder();
        try(Cursor c=db.rawQuery("SELECT position,payload FROM restore_chunk WHERE operation=? AND kind=? ORDER BY position",
                new String[]{id,kind})){
            int expected=0;
            while(c.moveToNext()){
                if(c.getInt(0)!=expected++)throw new JSONException(Lang.s(R.string.msg_restore_incomplete));
                text.append(c.getString(1));
            }
        }
        if(text.length()==0)throw new JSONException(Lang.s(R.string.msg_restore_not_found));
        return text.toString();
    }

    private static void replace(SQLiteDatabase db,JSONObject tables) throws JSONException {
        db.delete("pending_effect",null,null);
        db.delete("rest",null,null);
        db.delete("applied_command",null,null);
        for(int i=StrengthDb.SOURCE_TABLES.length-1;i>=0;i--)db.delete(StrengthDb.SOURCE_TABLES[i],null,null);
        for(String table:StrengthDb.SOURCE_TABLES){
            Map<String,Boolean> types=new LinkedHashMap<>();
            try(Cursor c=db.rawQuery("PRAGMA table_info("+table+")",null)) {
                while(c.moveToNext())types.put(c.getString(1),"INTEGER".equals(c.getString(2)));
            }
            JSONArray rows=tables.getJSONArray(table);
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);
                if(row.length()!=types.size())throw new JSONException((Lang.s(R.string.msg_unexpected_columns_in)+" ")+table);
                ContentValues entry=new ContentValues();
                for(Map.Entry<String,Boolean> type:types.entrySet()){
                    String field=type.getKey();
                    Object value=row.get(field);
                    if(value==JSONObject.NULL)entry.putNull(field);
                    else if(type.getValue()&&(value instanceof Integer||value instanceof Long))
                        entry.put(field,((Number)value).longValue());
                    else if(!type.getValue()&&value instanceof String&&((String)value).length()<=16_384)
                        entry.put(field,(String)value);
                    else throw new JSONException((Lang.s(R.string.msg_unexpected_value_in)+" ")+table);
                }
                validateRow(table,entry);
                db.insertOrThrow(table,null,entry);
            }
        }
        StrengthDb.seed(db);
        Object mismatch=StrengthStore.one(db,"SELECT s.id FROM session s LEFT JOIN active_session a ON a.session_id=s.id "
                +"WHERE (s.status='ACTIVE' AND a.slot IS NULL) OR (s.status<>'ACTIVE' AND a.slot IS NOT NULL) LIMIT 1",c -> c.getString(0));
        if(mismatch!=null)throw new JSONException(Lang.s(R.string.msg_invalid_draft));
        validateSets(db,false);
        validateSets(db,true);
        db.execSQL("UPDATE dirty_scope SET version=version+1");
    }

    private static void validateRow(String table,ContentValues row) throws JSONException {
        if(row.containsKey("id")){
            String id=row.getAsString("id");
            if(id==null||!id.matches("[A-Za-z0-9][A-Za-z0-9:_-]{0,127}"))throw new JSONException(Lang.s(R.string.msg_invalid_id));
        }
        if("session".equals(table)){
            ZoneId.of(row.getAsString("zone"));
            LocalDate.parse(row.getAsString("day"));
            if(row.getAsLong("started")<0||row.getAsLong("revision")<0)throw new JSONException(Lang.s(R.string.msg_invalid_workout));
        }
        if("exercise_revision".equals(table)&&!Measures.fold(row.getAsString("name")).equals(row.getAsString("folded")))
            throw new JSONException(Lang.s(R.string.msg_invalid_catalog_index));
        if("preference".equals(table)){
            String value=row.getAsString("value");
            if("rest".equals(row.getAsString("id"))) {
                int n=Integer.parseInt(value);
                if(n<1||n>3600)throw new JSONException(Lang.s(R.string.msg_invalid_rest));
            }else if("annualTarget".equals(row.getAsString("id"))){
                int n=Integer.parseInt(value);
                if(n<0||n>2000)throw new JSONException(Lang.s(R.string.msg_invalid_annual_target));
            }else if("sound".equals(row.getAsString("id"))||"vibration".equals(row.getAsString("id"))){
                if(!"0".equals(value)&&!"1".equals(value)&&!"2".equals(value))throw new JSONException(Lang.s(R.string.msg_invalid_alert));
            }else if("routineOrder".equals(row.getAsString("id"))){
                if(!value.matches("[a-zA-Z0-9_,.-]*"))throw new JSONException(Lang.s(R.string.msg_invalid_template_order));
            }else if("goal".equals(row.getAsString("id"))){
                if(value.length()>200)throw new JSONException(Lang.s(R.string.msg_invalid_goal_reference));
            }else if(!"0".equals(value)&&!"1".equals(value))throw new JSONException(Lang.s(R.string.msg_invalid_preference));
        }
    }

    private static void validateSets(SQLiteDatabase db,boolean routine) throws JSONException {
        String base=routine?"routine":"session";
        String sql="SELECT r.profile,"+(routine?"0,NULL":"s.checked,s.target")
                +",s.grams,s.reps,s.millis,s.millimeters,s.body_grams,s.rpe,s.rir FROM "+base+"_set s JOIN "
                +base+"_item i ON i.id=s.parent JOIN exercise_revision r ON r.id=i.definition";
        try(Cursor c=db.rawQuery(sql,null)){
            while(c.moveToNext()){
                Profile profile=Profile.valueOf(c.getString(0));
                Set s=StrengthStore.measures(c,3),target=StrengthStore.decode(c.getString(2));
                if(!s.compatible(profile)||!target.compatible(profile)||c.getInt(1)==1&&!s.complete(profile))
                    throw new JSONException(Lang.s(R.string.msg_incompatible_measurements));
            }
        }
    }
}
