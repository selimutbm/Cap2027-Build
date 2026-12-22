package org.example.cap.strength.data;
import org.example.cap.Lang;
import org.example.cap.R;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteOpenHelper;
import org.example.cap.strength.domain.Measures;

final class StrengthDb extends SQLiteOpenHelper {
    private static final int VERSION = 1;
    static final String[] SOURCE_TABLES = {"exercise", "exercise_revision", "folder",
            "routine", "routine_revision", "routine_item", "routine_set", "session",
            "session_item", "session_set", "active_session", "preference"};

    private final Context context;

    StrengthDb(Context context) {
        super(context.getApplicationContext(), "strength.db", null, VERSION);
        this.context = context.getApplicationContext();
        setWriteAheadLoggingEnabled(true);
    }

    @Override public void onConfigure(SQLiteDatabase db) { db.setForeignKeyConstraintsEnabled(true); }

    @Override public void onCreate(SQLiteDatabase db) {
        try (java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(
                context.getAssets().open("strength_schema_v1.sql"), java.nio.charset.StandardCharsets.UTF_8))) {
            String statement;
            while ((statement = reader.readLine()) != null) {
                if (!statement.trim().isEmpty()) db.execSQL(statement);
            }
        } catch (java.io.IOException error) {
            throw new SQLiteException(Lang.s(R.string.msg_can_t_read_the_workout_database), error);
        }
        seed(db);
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new SQLiteException((Lang.s(R.string.msg_workout_migration_unavailable)+" ") + oldVersion + " → " + newVersion);
    }

    @Override public void onDowngrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new SQLiteException(Lang.s(R.string.msg_newer_workout_database));
    }

    @Override public void onOpen(SQLiteDatabase db) {
        super.onOpen(db);
        if (!db.isReadOnly() && android.database.DatabaseUtils.longForQuery(db,
                "SELECT COUNT(*) FROM exercise_revision WHERE id='cap:arnold:1'",null)==0) {
            db.beginTransaction();
            try { seed(db); db.setTransactionSuccessful(); } finally { db.endTransaction(); }
        }
    }

    static void seed(SQLiteDatabase db) {
        for (String row : Catalogue.ROWS) {
            String[] parts = row.split("\\|", -1);
            String id = "cap:" + parts[0];
            ContentValues entry = new ContentValues();
            entry.put("id", id);
            entry.put("own", 0);
            db.insertWithOnConflict("exercise", null, entry, SQLiteDatabase.CONFLICT_IGNORE);
            ContentValues rev = new ContentValues();
            rev.put("id", id + ":1"); rev.put("exercise_id", id); rev.put("revision", 1);
            rev.put("name", parts[1]); rev.put("folded", Measures.fold(parts[1]));
            rev.put("equipment", parts[2]); rev.put("primary_muscles", parts[3]);
            rev.put("secondary_muscles", parts[4]); rev.put("profile", parts[5]);
            db.insertWithOnConflict("exercise_revision", null, rev, SQLiteDatabase.CONFLICT_IGNORE);
        }
    }
}
