package org.example.cap.strength.data;
import org.example.cap.Lang;
import org.example.cap.R;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.SystemClock;
import android.provider.Settings;
import org.example.cap.strength.domain.Measures;
import org.example.cap.strength.domain.Measures.Kind;
import org.example.cap.strength.domain.Measures.Profile;
import org.example.cap.strength.domain.Measures.Set;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import org.json.JSONArray;
import org.json.JSONException;

public final class StrengthStore {
    public static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static StrengthStore instance;
    final StrengthDb helper;
    private final Context context;

    public static synchronized StrengthStore get(Context context) {
        if (instance == null) instance = new StrengthStore(context.getApplicationContext());
        return instance;
    }

    private StrengthStore(Context context) {
        this.context = context;
        helper = new StrengthDb(context);
    }

    public record Exercise(String id, String definition, String name, String equipment, String primary,
                           String secondary, Profile profile, Integer rest, boolean own, boolean favorite) {}
    public record Series(String id, Kind kind, boolean checked, Set actual, Set target) {}
    public record Item(String id, Exercise exercise, String note, Integer rest, String group, List<Series> series) {}
    public record Workout(String id, boolean routine, String name, String note, String status, String origin,
                          long started, Long ended, String day, long revision, List<Item> items) {}
    public record Routine(String id, String name, String folder) {}
    public record Folder(String id, String name) {}
    public record Entry(String id, String name, String day, long started, long ended) {}
    public record Rest(String session, String owner, long revision, String mode, long elapsedEnd,
                       long wallEnd, int boot, long remaining) {}

    interface Row<T> { T read(Cursor c); }

    static <T> List<T> query(SQLiteDatabase db, String sql, Row<T> row, String... args) {
        List<T> result = new ArrayList<>();
        try (Cursor cursor = db.rawQuery(sql, args)) {
            while (cursor.moveToNext()) result.add(row.read(cursor));
        }
        return result;
    }

    static <T> T one(SQLiteDatabase db, String sql, Row<T> row, String... args) {
        try (Cursor c = db.rawQuery(sql, args)) { return c.moveToFirst() ? row.read(c) : null; }
    }

    SQLiteDatabase read() {
        SQLiteDatabase db = helper.getReadableDatabase();
        if (one(db, "SELECT id FROM restore_stage LIMIT 1", c -> c.getString(0)) != null)
            throw new IllegalStateException(Lang.s(R.string.msg_finish_restoring_data));
        return db;
    }

    <T> T transaction(Function<SQLiteDatabase, T> action) {
        SQLiteDatabase db = read();
        db.beginTransaction();
        try {
            T value = action.apply(db);
            db.setTransactionSuccessful();
            return value;
        } finally { db.endTransaction(); }
    }

    static String id() { return UUID.randomUUID().toString(); }
    static Long number(Cursor c, int i) { return c.isNull(i) ? null : c.getLong(i); }
    static Integer integer(Cursor c, int i) { return c.isNull(i) ? null : c.getInt(i); }
    static final String MEASURES = "grams,reps,millis,millimeters,body_grams,rpe,rir";

    static Set measures(Cursor c, int i) {
        return new Set(number(c,i),integer(c,i+1),number(c,i+2),number(c,i+3),
                number(c,i+4),integer(c,i+5),integer(c,i+6));
    }

    static void putMeasures(ContentValues v, Set s) {
        v.put("grams", s.grams()); v.put("reps", s.reps()); v.put("millis", s.millis());
        v.put("millimeters", s.millimeters()); v.put("body_grams", s.bodyGrams());
        v.put("rpe", s.rpeTenths()); v.put("rir", s.rir());
    }

    static String encode(Set s) {
        JSONArray a = new JSONArray();
        a.put(s.grams()); a.put(s.reps()); a.put(s.millis()); a.put(s.millimeters());
        a.put(s.bodyGrams()); a.put(s.rpeTenths()); a.put(s.rir());
        return a.toString();
    }

    static Set decode(String text) {
        if (text == null) return Measures.EMPTY;
        try {
            JSONArray a = new JSONArray(text);
            return new Set(a.isNull(0)?null:a.getLong(0),a.isNull(1)?null:a.getInt(1),
                    a.isNull(2)?null:a.getLong(2),a.isNull(3)?null:a.getLong(3),
                    a.isNull(4)?null:a.getLong(4),a.isNull(5)?null:a.getInt(5),a.isNull(6)?null:a.getInt(6));
        } catch (JSONException ex) { throw new IllegalArgumentException(Lang.s(R.string.msg_invalid_set_target), ex); }
    }

    private static final String EXERCISE = "e.id,r.id,r.name,r.equipment,r.primary_muscles,r.secondary_muscles,"
            + "r.profile,r.rest_seconds,e.own,e.favorite";
    private static final String CURRENT = " FROM exercise e JOIN exercise_revision r ON r.exercise_id=e.id "
            + "AND r.revision=(SELECT MAX(x.revision) FROM exercise_revision x WHERE x.exercise_id=e.id)";

    private static Exercise exercise(Cursor c, int i) {
        return new Exercise(c.getString(i),c.getString(i+1),c.getString(i+2),c.getString(i+3),c.getString(i+4),
                c.getString(i+5),Profile.valueOf(c.getString(i+6)),integer(c,i+7),c.getInt(i+8)==1,c.getInt(i+9)==1);
    }

    public Exercise currentExercise(String id) {
        return one(read(),"SELECT "+EXERCISE+CURRENT+" WHERE e.id=?",c -> exercise(c,0),id);
    }

    public List<Exercise> catalogue(String text, String muscle, String equipment, boolean favorites, boolean recent, int offset) {
        String recentSql = "(SELECT MAX(s.started) FROM session_item i JOIN session s ON s.id=i.parent"
                + " WHERE i.exercise_id=e.id AND s.status='FINISHED')";
        return query(read(), "SELECT " + EXERCISE + CURRENT + " WHERE e.archived=0"
                        + " AND instr(r.folded,?)>0 AND (?='' OR r.equipment=?)"
                        + " AND (?='' OR instr(','||r.primary_muscles||',',','||?||',')>0"
                        + " OR instr(','||r.secondary_muscles||',',','||?||',')>0)"
                        + (favorites?" AND e.favorite=1":"") + (recent?" AND "+recentSql+" IS NOT NULL":"")
                        + " ORDER BY " + (recent?recentSql+" DESC,":"") + " r.folded,e.id LIMIT 50 OFFSET ?",
                c -> exercise(c,0), Measures.fold(text),equipment,equipment,muscle,muscle,muscle,Integer.toString(offset));
    }

    public record LibraryRow(Exercise exercise, int sessions, long last) {}

    /** One row per current exercise. Multiple sets or repeated blocks count as a single session. */
    public List<LibraryRow> library() {
        return query(read(), "SELECT "+EXERCISE+",h.sessions,h.last_used"+CURRENT
                +" LEFT JOIN (SELECT i.exercise_id,COUNT(DISTINCT s.id) AS sessions,MAX(s.started) AS last_used"
                +" FROM session_item i JOIN session s ON s.id=i.parent"
                +" WHERE s.status='FINISHED' AND EXISTS (SELECT 1 FROM session_set t WHERE t.parent=i.id AND t.checked=1)"
                +" GROUP BY i.exercise_id) h ON h.exercise_id=e.id WHERE e.archived=0 ORDER BY r.folded,e.id",
                c -> new LibraryRow(exercise(c,0),c.getInt(10),c.getLong(11)));
    }

    public static String[] muscles() { return Catalogue.MUSCLES.clone(); }
    public static String[] equipment() { return Catalogue.EQUIPMENT.clone(); }

    public void saveExercise(String key, String name, String equipment, String primary, String secondary,
                             Profile profile, Integer rest) {
        transaction(db -> {
            String exercise = key == null ? id() : key;
            Exercise old = one(db,"SELECT "+EXERCISE+CURRENT+" WHERE e.id=?",c -> exercise(c,0),exercise);
            if (old == null) {
                if (key != null) throw new IllegalArgumentException(Lang.s(R.string.msg_exercise_not_found));
                db.insertOrThrow("exercise",null,values("id",exercise,"own",1));
            } else if (!old.own() && (!old.name().equals(name) || !old.equipment().equals(equipment)
                    || old.profile()!=profile || !old.primary().equals(primary) || !old.secondary().equals(secondary))) {
                throw new IllegalArgumentException(Lang.s(R.string.msg_only_rest_can_be_changed_for_this_exercise));
            }
            int rev = one(db,"SELECT COALESCE(MAX(revision),0)+1 FROM exercise_revision WHERE exercise_id=?",
                    c -> c.getInt(0),exercise);
            db.insertOrThrow("exercise_revision",null,values("id",id(),"exercise_id",exercise,"revision",rev,
                    "name",name.trim(),"folded",Measures.fold(name),"equipment",equipment,"primary_muscles",primary,
                    "secondary_muscles",secondary,"profile",profile.name(),"rest_seconds",rest));
            return null;
        });
    }

    public void favorite(Exercise exercise) {
        transaction(db -> db.update("exercise",values("favorite",exercise.favorite()?0:1),"id=?",new String[]{exercise.id()}));
    }
    public void archiveExercise(String key) {
        transaction(db -> db.update("exercise",values("archived",1),"id=? AND own=1",new String[]{key}));
    }

    public List<Folder> folders() {
        return query(read(),"SELECT id,name FROM folder ORDER BY name,id",c -> new Folder(c.getString(0),c.getString(1)));
    }
    public void createFolder(String name) {
        transaction(db -> db.insertOrThrow("folder",null,values("id",id(),"name",name.trim())));
    }
    public void editFolder(String key,String name) {
        transaction(db -> name==null?db.delete("folder","id=?",new String[]{key}):
                db.update("folder",values("name",name.trim()),"id=?",new String[]{key}));
    }
    public List<Routine> routines() {
        List<Routine> list=query(read(),"SELECT t.id,r.name,t.folder_id FROM routine t JOIN routine_revision r ON r.routine_id=t.id "
                        + "AND r.revision=(SELECT MAX(revision) FROM routine_revision WHERE routine_id=t.id) "
                        + "WHERE t.archived=0 ORDER BY r.name,t.id",
                c -> new Routine(c.getString(0),c.getString(1),c.getString(2)));
        List<String> order=java.util.Arrays.asList(preference("routineOrder","").split(","));
        list.sort(java.util.Comparator.comparingInt(r->order.contains(r.id())?order.indexOf(r.id()):Integer.MAX_VALUE));
        return list;
    }
    public record RoutineMove(String name,int sets) {}
    public record RoutineCard(Routine plan,List<RoutineMove> moves,String lastDay) {}

    // A session points to the revision used at launch. Keep its saved local date after edits.
    private static final String LAST_DAY = "SELECT r.routine_id,MAX(s.day) FROM session s "
            +"JOIN routine_revision r ON r.id=s.origin WHERE s.status='FINISHED' ";
    public String lastRoutineDay(String id) {
        return one(read(),LAST_DAY+"AND r.routine_id=? GROUP BY r.routine_id",c->c.getString(1),id);
    }

    /** Fetch summaries in batches, preserving the existing user-defined display order. */
    public List<RoutineCard> routineCards() {
        SQLiteDatabase db=read();
        java.util.Map<String,String> dates=new java.util.HashMap<>();
        try(Cursor c=db.rawQuery(LAST_DAY+"GROUP BY r.routine_id",null)){
            while(c.moveToNext())dates.put(c.getString(0),c.getString(1));
        }
        java.util.Map<String,List<RoutineMove>> previews=new java.util.HashMap<>();
        String sql="SELECT r.routine_id,e.name,COUNT(t.id),i.exercise_id FROM routine p "
                +"JOIN routine_revision r ON r.routine_id=p.id AND r.revision="
                +"(SELECT MAX(revision) FROM routine_revision WHERE routine_id=p.id) "
                +"JOIN routine_item i ON i.parent=r.id JOIN exercise_revision e ON e.id=i.definition "
                +"LEFT JOIN routine_set t ON t.parent=i.id WHERE p.archived=0 "
                +"GROUP BY i.id ORDER BY r.routine_id,i.position,i.id";
        try(Cursor c=db.rawQuery(sql,null)){
            while(c.moveToNext())previews.computeIfAbsent(c.getString(0),key->new ArrayList<>())
                    .add(new RoutineMove(Lang.exercise(c.getString(3),c.getString(1)),c.getInt(2)));
        }
        List<RoutineCard> cards=new ArrayList<>();
        for(Routine plan:routines())cards.add(new RoutineCard(plan,
                previews.getOrDefault(plan.id(),Collections.emptyList()),dates.get(plan.id())));
        return cards;
    }

    public void moveRoutine(String key,String destination){
        List<Routine> list=routines();
        List<String> ids=new ArrayList<>();
        for(Routine r:list)ids.add(r.id());
        int position=ids.indexOf(destination);
        if(position<0||!ids.remove(key))return;
        ids.add(position,key);
        preferenceSet("routineOrder",String.join(",",ids));
    }
    public void archiveRoutine(String key, boolean delete) {
        transaction(db -> {
            if (delete && one(db,"SELECT s.id FROM session s JOIN routine_revision r ON r.id=s.origin "
                    + "WHERE r.routine_id=? LIMIT 1",c -> c.getString(0),key)==null) {
                db.delete("routine_revision","routine_id=?",new String[]{key});
                db.delete("routine","id=?",new String[]{key});
            } else db.update("routine", values("archived",1),"id=?",new String[]{key});
            return null;
        });
    }

    public String saveRoutine(String routine, String folder, String name, String note, List<Item> contents,
                              boolean fromPerformed) {
        return transaction(db -> {
            String key = routine == null ? id() : routine;
            if (routine == null) db.insertOrThrow("routine",null,values("id",key,"folder_id",folder));
            else if (db.update("routine",values("folder_id",folder),"id=? AND archived=0",new String[]{key})!=1)
                throw new IllegalStateException(Lang.s(R.string.msg_template_not_found));
            int version = one(db,"SELECT COALESCE(MAX(revision),0)+1 FROM routine_revision WHERE routine_id=?",
                    c -> c.getInt(0),key);
            String revision = id();
            db.insertOrThrow("routine_revision",null,values("id",revision,"routine_id",key,"revision",version,
                    "name",name.trim(),"note",note));
            copyItems(db,revision,true,contents,fromPerformed);
            return key;
        });
    }

    public Workout routine(String key) {
        SQLiteDatabase db = read();
        Workout header = one(db,"SELECT id,name,note,revision FROM routine_revision WHERE routine_id=? "
                + "ORDER BY revision DESC LIMIT 1", c -> new Workout(key,true,c.getString(1),c.getString(2),
                "ROUTINE",c.getString(0),0,null,null,c.getInt(3),Collections.emptyList()),key);
        return header == null ? null : withItems(header,items(db,header.origin(),true));
    }

    private static Workout withItems(Workout w,List<Item> items) {
        return new Workout(w.id(),w.routine(),w.name(),w.note(),w.status(),w.origin(),w.started(),w.ended(),
                w.day(),w.revision(),items);
    }

    private static List<Item> items(SQLiteDatabase db,String parent,boolean routine) {
        String itemTable = routine?"routine_item":"session_item";
        String setTable = routine?"routine_set":"session_set";
        java.util.Map<String,List<Series>> byItem=new java.util.HashMap<>();
        try(Cursor c=db.rawQuery("SELECT t.parent,t.id,t.kind,"+(routine?"0,NULL":"t.checked,t.target")+","+MEASURES
                +" FROM "+setTable+" t WHERE t.parent IN(SELECT id FROM "+itemTable+" WHERE parent=?)"
                +" ORDER BY t.parent,t.position,t.id",new String[]{parent})){
            while(c.moveToNext()){
                Series series=new Series(c.getString(1),Kind.valueOf(c.getString(2)),c.getInt(3)==1,
                        measures(c,5),decode(c.getString(4)));
                byItem.computeIfAbsent(c.getString(0),key -> new ArrayList<>()).add(series);
            }
        }
        return query(db,"SELECT i.id,i.note,i.rest_seconds,i.group_tag,"+EXERCISE+" FROM "+itemTable
                +" i JOIN exercise_revision r ON r.id=i.definition JOIN exercise e ON e.id=i.exercise_id"
                +" WHERE i.parent=? ORDER BY i.position,i.id",c -> {
            String item = c.getString(0);
            List<Series> sets=byItem.get(item);
            if(sets==null)sets=new ArrayList<>();
            return new Item(item,exercise(c,4),c.getString(1),integer(c,2),c.getString(3),sets);
        },parent);
    }

    private static void copyItems(SQLiteDatabase db,String parent,boolean routine,List<Item> source,boolean performed) {
        for (int i=0;i<source.size();i++) {
            Item item = source.get(i);
            String key = id();
            db.insertOrThrow(routine?"routine_item":"session_item",null,values("id",key,"parent",parent,"position",i,
                    "exercise_id",item.exercise().id(),"definition",item.exercise().definition(),"note",item.note(),
                    "rest_seconds",item.rest(),"group_tag",item.group()));
            int position = 0;
            for (Series s : item.series()) {
                if (performed && !s.checked()) continue;
                ContentValues row = values("id",id(),"parent",key,"position",position++,"kind",s.kind().name());
                if (routine) putMeasures(row,s.actual());
                else row.put("target",encode(s.actual()));
                db.insertOrThrow(routine?"routine_set":"session_set",null,row);
            }
        }
    }

    private static String active(SQLiteDatabase db) {
        return one(db,"SELECT session_id FROM active_session WHERE slot=1",c -> c.getString(0));
    }
    public String active() { return active(read()); }

    public List<Entry> gymSessions() {
        return query(read(),"SELECT id,name,day,started,ended FROM session WHERE status='FINISHED' ORDER BY day,id",
                c -> new Entry(c.getString(0),c.getString(1),c.getString(2),c.getLong(3),c.getLong(4)));
    }

    public String start(String routine) {return startFrom(routine,null);}
    public String repeat(String session){return startFrom(null,session);}
    private String startFrom(String routine,String session) {
        return transaction(db -> {
            String active = active(db);
            if (active != null) return active;
            Workout plan = session==null?(routine==null?null:routine(routine)):workout(session);
            if(session!=null&&(plan==null||!"FINISHED".equals(plan.status())))throw new IllegalArgumentException(Lang.s(R.string.msg_workout_not_found));
            if (routine != null && plan == null) throw new IllegalArgumentException(Lang.s(R.string.msg_template_not_found));
            String key=id();
            long now=System.currentTimeMillis();
            ZoneId zone=ZoneId.systemDefault();
            db.insertOrThrow("session",null,values("id",key,"status","ACTIVE","started",now,"zone",zone.getId(),
                    "day",Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString(),
                    "name",plan==null?Lang.s(R.string.msg_empty_workout):plan.name(),"note",plan==null?"":plan.note(),
                    "origin",plan==null?null:plan.origin()));
            db.insertOrThrow("active_session",null,values("slot",1,"session_id",key));
            if (plan != null) copyItems(db,key,false,plan.items(),session!=null);
            return key;
        });
    }

    public Workout workout(String key) {
        SQLiteDatabase db=read();
        Workout header=one(db,"SELECT id,name,note,status,origin,started,ended,day,revision FROM session WHERE id=?",
                c -> new Workout(c.getString(0),false,c.getString(1),c.getString(2),c.getString(3),c.getString(4),
                        c.getLong(5),number(c,6),c.getString(7),c.getLong(8),Collections.emptyList()),key);
        return header==null?null:withItems(header,items(db,key,false));
    }

    public String addItem(String session, Exercise exercise) {
        return transaction(db -> {
            requireWorkout(db,session);
            String item=id();
            db.insertOrThrow("session_item",null,values("id",item,"parent",session,"position",next(db,"session_item",session),
                    "exercise_id",exercise.id(),"definition",exercise.definition(),"rest_seconds",exercise.rest()));
            appendSet(db,item,Kind.WORK);
            changed(db,session);
            return item;
        });
    }

    public void configureItem(String session,String item,String note,Integer rest,String group) {
        transaction(db -> {
            requireWorkout(db,session); requireItem(db,session,item);
            db.update("session_item",values("note",note,"rest_seconds",rest,"group_tag",group),"id=?",new String[]{item});
            changed(db,session);
            return null;
        });
    }

    public void replaceItem(String session,String item,Exercise replacement) {
        transaction(db -> {
            requireWorkout(db,session); requireItem(db,session,item);
            if (one(db,"SELECT id FROM session_set WHERE parent=? AND checked=1 LIMIT 1",c -> c.getString(0),item)!=null)
                throw new IllegalStateException(Lang.s(R.string.msg_uncheck_completed_sets_before_replacing_this));
            changed(db,session);
            db.delete("session_set","parent=?",new String[]{item});
            db.update("session_item",values("exercise_id",replacement.id(),"definition",replacement.definition(),
                    "rest_seconds",replacement.rest()),"id=?",new String[]{item});
            appendSet(db,item,Kind.WORK);
            changed(db,session);
            return null;
        });
    }

    public String addSet(String session,String item,Kind kind) {
        return transaction(db -> {
            requireWorkout(db,session); requireItem(db,session,item);
            String key=appendSet(db,item,kind);
            changed(db,session);
            return key;
        });
    }
    private static String appendSet(SQLiteDatabase db,String item,Kind kind) {
        String key=id();
        db.insertOrThrow("session_set",null,values("id",key,"parent",item,"position",next(db,"session_set",item),"kind",kind.name()));
        return key;
    }
    private static int next(SQLiteDatabase db,String table,String parent) {
        return one(db,"SELECT COALESCE(MAX(position),-1)+1 FROM "+table+" WHERE parent=?",c -> c.getInt(0),parent);
    }

    public void remove(String session,String item,String series) {
        transaction(db -> {
            requireWorkout(db,session); requireItem(db,session,item);
            Rest rest=rest(db,session);
            if (rest!=null && rest.owner()!=null && (Objects.equals(series,rest.owner())
                    || series==null && one(db,"SELECT id FROM session_set WHERE parent=? AND id=?",
                    c -> c.getString(0),item,rest.owner())!=null)) transition(db,session,null,"OFF",0);
            if (series==null) changed(db,session);
            if (series==null) db.delete("session_item","id=?",new String[]{item});
            else db.delete("session_set","id=? AND parent=?",new String[]{series,item});
            changed(db,session);
            return null;
        });
    }

    public void move(String session,String item,String series,int direction) {
        transaction(db -> {
            requireWorkout(db,session); requireItem(db,session,item);
            String table=series==null?"session_item":"session_set";
            String parent=series==null?session:item;
            String key=series==null?item:series;
            List<String> ordered=query(db,"SELECT id FROM "+table+" WHERE parent=? ORDER BY position,id",c -> c.getString(0),parent);
            int index=ordered.indexOf(key),destination=index+direction;
            if(index>=0 && destination>=0 && destination<ordered.size()) {
                ordered.add(destination,ordered.remove(index));
                for(int i=0;i<ordered.size();i++) db.update(table,values("position",i),"id=?",new String[]{ordered.get(i)});
                changed(db,session);
            }
            return null;
        });
    }

    private static void requireWorkout(SQLiteDatabase db,String session) {
        String status=one(db,"SELECT status FROM session WHERE id=?",c -> c.getString(0),session);
        if(status==null || "ABANDONED".equals(status)) throw new IllegalStateException(Lang.s(R.string.msg_workout_unavailable_seance_indisponi));
    }
    private static void requireItem(SQLiteDatabase db,String session,String item) {
        if(one(db,"SELECT id FROM session_item WHERE parent=? AND id=?",c -> c.getString(0),session,item)==null)
            throw new IllegalStateException(Lang.s(R.string.msg_exercise_missing_from_this_workout));
    }

    public void describe(String session,String name,String note) {
        transaction(db -> {
            requireWorkout(db,session);
            db.update("session",values("name",name.trim(),"note",note),"id=?",new String[]{session});
            changed(db,session);
            return null;
        });
    }

    public void correctTiming(String session,java.time.LocalDate day,long minutes) {
        if(minutes<0||minutes>1440||day.isAfter(java.time.LocalDate.now())||day.getYear()<1900)
            throw new IllegalArgumentException(Lang.s(R.string.msg_invalid_date_or_duration));
        transaction(db -> {
            long start=one(db,"SELECT started FROM session WHERE id=? AND status='FINISHED'",c -> c.getLong(0),session);
            ZoneId zone=ZoneId.of(one(db,"SELECT zone FROM session WHERE id=?",c -> c.getString(0),session));
            long timestamp=Instant.ofEpochMilli(start).atZone(zone).with(day).toInstant().toEpochMilli();
            db.update("session",values("started",timestamp,"ended",timestamp+minutes*60_000L,"day",day.toString()),
                    "id=? AND status='FINISHED'",new String[]{session});
            changed(db,session);
            return null;
        });
    }

    public void closeWorkout(String session,boolean finish) {
        transaction(db -> {
            if(!session.equals(active(db))) return null;
            if(finish && one(db,"SELECT 1 FROM session_set s JOIN session_item i ON i.id=s.parent "
                    +"WHERE i.parent=? AND s.checked=1 LIMIT 1",c -> c.getInt(0),session)==null)
                throw new IllegalStateException(Lang.s(R.string.msg_complete_at_least_one_set_to_finish));
            Long started=one(db,"SELECT started FROM session WHERE id=?",c -> c.getLong(0),session);
            db.update("session",values("ended",Math.max(started,System.currentTimeMillis()),
                    "status",finish?"FINISHED":"ABANDONED"),"id=?",new String[]{session});
            db.delete("active_session","session_id=?",new String[]{session});
            transition(db,session,null,"OFF",0);
            changed(db,session);
            return null;
        });
    }

    public void deleteWorkout(String session) {
        transaction(db -> {
            if(session.equals(active(db))) throw new IllegalStateException(Lang.s(R.string.msg_discard_the_active_workout_before_deleting_i));
            changed(db,session);
            db.delete("session","id=?",new String[]{session});
            return null;
        });
    }

    public List<Entry> history(String exercise,String month,Entry before) {
        String filter=" WHERE s.status='FINISHED'";
        List<String> args=new ArrayList<>();
        if(exercise!=null){
            filter+=" AND EXISTS(SELECT 1 FROM session_item i WHERE i.parent=s.id AND i.exercise_id=?)";
            args.add(exercise);
        }
        if(month!=null){filter+=" AND s.day BETWEEN ? AND ?";args.add(month+"-01");args.add(month+"-31");}
        if(before!=null) {
            filter+=" AND (s.day,s.started,s.id)<(?,?,?)";
            args.add(before.day());args.add(Long.toString(before.started()));args.add(before.id());
        }
        return query(read(),"SELECT s.id,s.name,s.day,s.started,s.ended FROM session s"+filter
                +" ORDER BY s.day DESC,s.started DESC,s.id DESC LIMIT 30",
                c -> new Entry(c.getString(0),c.getString(1),c.getString(2),c.getLong(3),c.getLong(4)),
                args.toArray(new String[0]));
    }

    public List<Set> previous(String exercise,String definition,String session,Kind kind) {
        SQLiteDatabase db=read();
        Profile profile=one(db,"SELECT profile FROM exercise_revision WHERE id=?",c -> Profile.valueOf(c.getString(0)),definition);
        return query(db,"SELECT "+MEASURES+" FROM session_set WHERE checked=1 AND kind=? AND parent=("
                +"SELECT i.id FROM session_item i JOIN session s ON s.id=i.parent JOIN exercise_revision r ON r.id=i.definition "
                +"WHERE s.status='FINISHED' AND s.id<>? AND i.exercise_id=? AND r.profile=? "
                +"AND s.started<=COALESCE((SELECT started FROM session WHERE id=?),s.started) "
                +"AND EXISTS(SELECT 1 FROM session_set z WHERE z.parent=i.id AND z.checked=1 AND z.kind=?) "
                +"ORDER BY s.started DESC,s.id DESC,i.position LIMIT 1) ORDER BY position,id LIMIT 200",
                c -> measures(c,0),kind.name(),session,exercise,profile.name(),session,kind.name());
    }

    static ContentValues values(Object... pairs) {
        ContentValues result=new ContentValues();
        for(int i=0;i<pairs.length;i+=2){
            String key=(String)pairs[i]; Object v=pairs[i+1];
            if(v==null) result.putNull(key);
            else if(v instanceof Number) result.put(key,((Number)v).longValue());
            else result.put(key,(String)v);
        }
        return result;
    }

    static void changed(SQLiteDatabase db,String session) {
        db.execSQL("UPDATE session SET revision=revision+1 WHERE id=?",new Object[]{session});
        String status=one(db,"SELECT status FROM session WHERE id=?",c -> c.getString(0),session);
        if(!"FINISHED".equals(status))return;
        mark(db,"all");
        for(String scope:query(db,"SELECT DISTINCT exercise_id FROM session_item WHERE parent=?",c -> c.getString(0),session))
            mark(db,"exercise:"+scope);
    }
    private static void mark(SQLiteDatabase db,String scope) {
        db.execSQL("INSERT OR IGNORE INTO dirty_scope(scope,version) VALUES(?,0)",new Object[]{scope});
        db.execSQL("UPDATE dirty_scope SET version=version+1 WHERE scope=?",new Object[]{scope});
    }

    public String preference(String key,String fallback) {
        String value=one(read(),"SELECT value FROM preference WHERE id=?",c -> c.getString(0),key);
        return value==null?fallback:value;
    }
    public void preferenceSet(String key,String value) {
        transaction(db -> db.insertWithOnConflict("preference",null,values("id",key,"value",value),SQLiteDatabase.CONFLICT_REPLACE));
    }

    private int boot() { return Settings.Global.getInt(context.getContentResolver(),Settings.Global.BOOT_COUNT,-1); }
    public Rest rest(String session) { return rest(read(),session); }
    private static Rest rest(SQLiteDatabase db,String session) {
        return one(db,"SELECT session_id,owner,revision,mode,elapsed_end,wall_end,boot,remaining FROM rest WHERE session_id=?",
                c -> new Rest(c.getString(0),c.getString(1),c.getLong(2),c.getString(3),c.getLong(4),
                        c.getLong(5),c.getInt(6),c.getLong(7)),session);
    }
    public long remaining(Rest state) {
        if(state==null) return 0;
        return org.example.cap.strength.domain.RestTiming.remaining(state.mode(),state.remaining(),
                state.elapsedEnd(),state.wallEnd(),state.boot(),boot(),SystemClock.elapsedRealtime(),System.currentTimeMillis());
    }
    private Rest transition(SQLiteDatabase db,String session,String owner,String mode,long duration) {
        Rest old=rest(db,session);
        long revision=old==null?java.util.concurrent.ThreadLocalRandom.current().nextLong(1,Long.MAX_VALUE/2):old.revision()+1;
        db.insertWithOnConflict("rest",null,values("session_id",session,"owner",owner,"revision",revision,
                "mode",mode,"elapsed_end",SystemClock.elapsedRealtime()+duration,
                "wall_end",System.currentTimeMillis()+duration,"boot",boot(),"remaining",duration),SQLiteDatabase.CONFLICT_REPLACE);
        db.insertWithOnConflict("pending_effect",null,values("session_id",session,"revision",revision),SQLiteDatabase.CONFLICT_REPLACE);
        return rest(db,session);
    }

    public Rest commandRest(String session,long expected,String operation,int seconds) {
        return transaction(db -> {
            if(!session.equals(active(db))) return null;
            Rest old=rest(db,session);
            if((old==null?0:old.revision())!=expected) return old;
            long left=remaining(old);
            String owner=old==null?null:old.owner();
            switch(operation){
                case "start": return transition(db,session,null,"RUNNING",bounded(seconds*1000L));
                case "pause": if(old!=null && "RUNNING".equals(old.mode()) && left>0)
                    return transition(db,session,owner,"PAUSED",left);
                    break;
                case "resume": if(old!=null && "PAUSED".equals(old.mode()) && left>0)
                    return transition(db,session,owner,"RUNNING",left);
                    break;
                case "adjust":
                    if(old!=null && ("PAUSED".equals(old.mode()) || "RUNNING".equals(old.mode()))) {
                        long next=Math.max(0L,left+seconds*1000L);
                        return transition(db,session,owner,next==0?"DONE":old.mode(),next);
                    }
                    break;
                case "finish": if(old!=null && "RUNNING".equals(old.mode()) && left==0)
                    return transition(db,session,owner,"DONE",0);
                    break;
                case "skip": case "cancel": return transition(db,session,null,"OFF",0);
                default: throw new IllegalArgumentException(Lang.s(R.string.msg_unknown_rest_command));
            }
            return old;
        });
    }
    private static long bounded(long millis) { return Math.min(3_600_000L,Math.max(0,millis)); }

    public List<Rest> pendingRest() {
        SQLiteDatabase db=read();
        return query(db,"SELECT session_id FROM pending_effect",c -> rest(db,c.getString(0)));
    }
    public void acknowledge(Rest rest) {
        transaction(db -> db.delete("pending_effect","session_id=? AND revision=?",
                new String[]{rest.session(),Long.toString(rest.revision())}));
    }

    public boolean saveSet(String session,String item,String series,Kind kind,Set measure,Boolean check,
                           Boolean expected,String command,String expectedStatus) {
        return transaction(db -> {
            requireWorkout(db,session);requireItem(db,session,item);
            String status=one(db,"SELECT status FROM session WHERE id=?",c -> c.getString(0),session);
            if(!status.equals(expectedStatus)) return false;
            Integer old=one(db,"SELECT checked FROM session_set WHERE parent=? AND id=?",c -> c.getInt(0),item,series);
            if(old==null || expected!=null && (old==1)!=expected) return false;
            Profile profile=one(db,"SELECT r.profile FROM session_item i JOIN exercise_revision r ON r.id=i.definition "
                    +"WHERE i.id=?",c -> Profile.valueOf(c.getString(0)),item);
            boolean checked=check==null?old==1:check;
            if(!measure.compatible(profile)||checked&&!measure.complete(profile))
                throw new IllegalArgumentException(Lang.s(R.string.msg_fill_in_the_set_details_completez_les_me));
            if(command!=null && db.insertWithOnConflict("applied_command",null,
                    values("id",command,"applied",System.currentTimeMillis()),SQLiteDatabase.CONFLICT_IGNORE)<0) return false;
            ContentValues row=values("kind",kind.name(),"checked",checked?1:0);
            putMeasures(row,measure);
            db.update("session_set",row,"id=? AND parent=?",new String[]{series,item});
            if("ACTIVE".equals(status) && old==0 && checked && "1".equals(preference("autoRest","1"))
                    && lastInRound(db,session,item,series)){
                Integer seconds=one(db,"SELECT COALESCE(i.rest_seconds,r.rest_seconds) FROM session_item i "
                        +"JOIN exercise_revision r ON r.id=i.definition WHERE i.id=?",c -> integer(c,0),item);
                if(seconds==null) seconds=Integer.parseInt(preference("rest","90"));
                transition(db,session,series,"RUNNING",seconds*1000L);
            }
            Rest rest=rest(db,session);
            if(old==1 && !checked && rest!=null && series.equals(rest.owner())) transition(db,session,null,"OFF",0);
            if("FINISHED".equals(status)) changed(db,session);
            else db.execSQL("UPDATE session SET revision=revision+1 WHERE id=?",new Object[]{session});
            if(command!=null) db.delete("applied_command","applied<?",
                    new String[]{Long.toString(System.currentTimeMillis()-604_800_000L)});
            return true;
        });
    }

    private static boolean lastInRound(SQLiteDatabase db,String session,String item,String series) {
        String group=one(db,"SELECT group_tag FROM session_item WHERE id=?",c -> c.getString(0),item);
        if(group==null || group.isEmpty()) return true;
        int rank=one(db,"SELECT COUNT(*) FROM session_set WHERE parent=? AND (position,id)<"
                +"(SELECT position,id FROM session_set WHERE id=?)",c -> c.getInt(0),item,series);
        for(String sibling:query(db,"SELECT id FROM session_item WHERE parent=? AND group_tag=? AND id<>?",
                c -> c.getString(0),session,group,item)) {
            Integer other=one(db,"SELECT checked FROM session_set WHERE parent=? ORDER BY position,id LIMIT 1 OFFSET ?",
                    c -> c.getInt(0),sibling,Integer.toString(rank));
            if(other!=null&&other==0) return false;
        }
        return true;
    }
}
