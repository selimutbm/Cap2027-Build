package org.example.focus

import android.content.Context
import android.database.sqlite.*
import org.json.JSONArray
import zen.*

/** Derived local evidence only. No UI, domain names, PINs, display names or component names. */
class Insights(ctx:Context):SQLiteOpenHelper(ctx,"screen-evidence.db",null,1) {
    override fun onCreate(db:SQLiteDatabase){
        db.execSQL("CREATE TABLE edits(rev INTEGER PRIMARY KEY, version INTEGER, wall INTEGER, enabled INTEGER, rules TEXT)")
        db.execSQL("CREATE TABLE attempts(id TEXT PRIMARY KEY, wall INTEGER, pkg TEXT, groupsJson TEXT, waitMs INTEGER, reason TEXT, outcome TEXT, ended INTEGER, elapsedMs INTEGER)")
        db.execSQL("CREATE TABLE days(day TEXT PRIMARY KEY, zone TEXT, partialStart INTEGER, partialEnd INTEGER, untilMs INTEGER, slices TEXT)")
    }
    override fun onUpgrade(db:SQLiteDatabase,old:Int,new:Int)=error("Unknown evidence format")
    internal fun recover(){
        writableDatabase.execSQL("UPDATE attempts SET outcome='INTERRUPTED' WHERE outcome='OPEN'")
    }
    internal fun revision(wall:Long,c:Config){
        val stripped=c.copy(rules=c.rules.map { r-> r.copy(name="",schedules=r.periods.map {it.copy(name="")}) })
        writableDatabase.execSQL("INSERT INTO edits(version,wall,enabled,rules) VALUES(1,?,?,?)",
            arrayOf(wall,if(c.enabled)1 else 0,encode(stripped)))
    }
    internal fun open(g:Gate,wall:Long){
        writableDatabase.execSQL("INSERT OR IGNORE INTO attempts VALUES(?,?,?,?,?,?,?,NULL,NULL)",
            arrayOf(g.id,wall,g.target,JSONArray(g.rules).toString(),g.ready-g.start,g.reason,
                if(g.reason==null)"OPEN" else "BLOCKED"))
    }
    internal fun close(id:String,wall:Long,outcome:Outcome,duration:Long){
        writableDatabase.execSQL("UPDATE attempts SET outcome=?,ended=?,elapsedMs=? WHERE id=? AND outcome='OPEN'",
            arrayOf(outcome.name,wall,duration,id))
    }
    /** Replace a day as a whole. Never replace a known prefix by a partial reconstruction. */
    fun day(date:String,zone:String,partialStart:Boolean,partialEnd:Boolean,until:Long,slices:JSONArray){
        val json=slices.toString()
        val db=writableDatabase
        db.rawQuery("SELECT partialStart,partialEnd,untilMs,zone,slices FROM days WHERE day=?",arrayOf(date)).use {
            if(it.moveToFirst()){
                if((partialStart && it.getInt(0)==0) || (partialEnd && it.getInt(1)==0))return
                if(it.getLong(2)==until && it.getString(3)==zone && it.getString(4)==json && (it.getInt(0)!=0)==partialStart)return
            }
        }
        db.execSQL("INSERT OR REPLACE INTO days VALUES(?,?,?,?,?,?)",
            arrayOf(date,zone,if(partialStart)1 else 0,if(partialEnd)1 else 0,until,json))
    }
    fun read(date:String):UsageDay? {
        readableDatabase.rawQuery("SELECT * FROM days WHERE day=?",arrayOf(date)).use {
            if(!it.moveToFirst())return null
            val c=Coverage(date,it.getString(1),it.getInt(2)!=0,it.getInt(3)!=0,it.getLong(4))
            val rows=JSONArray(it.getString(5))
            return UsageDay(c,List(rows.length()){i->
                val a=rows.getJSONArray(i)
                ScreenSlice(a.getLong(0),a.getLong(1),a.getString(2).split(',').toSet())
            })
        }
    }
}
