package org.example.focus

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import kotlinx.coroutines.flow.*
import zen.*
import org.json.*
import java.time.LocalDate

private val Context.settings by preferencesDataStore("zen")
private val rules = stringPreferencesKey("rules")
private val enabled = booleanPreferencesKey("enabled")
private fun JSONArray.strings()=(0 until length()).map { getString(it) }.toSet()
private fun <T> JSONArray.rows(decode:(JSONArray)->T)=(0 until length()).map { decode(getJSONArray(it)) }
internal fun encode(config:Config)=JSONArray(config.rules.map { r ->
    JSONArray(listOf(r.id,r.name,JSONArray(r.apps),r.enabled,r.waitSeconds,r.allowSeconds?:JSONObject.NULL,
        r.opens,r.minutes,r.days,r.start,r.end,r.strict,
        JSONArray(r.periods.map { b -> JSONArray(listOf(b.start,b.end,b.days,b.enabled,b.name)) })))
}).toString()
internal fun decode(json:String)=JSONArray(json).rows { a ->
    Rule(a.getString(0),a.getString(1),a.getJSONArray(2).strings(),a.getBoolean(3),a.getInt(4),
        if(a.isNull(5))null else a.getInt(5),a.getInt(6),a.getInt(7),a.getInt(8),a.getInt(9),a.getInt(10),a.getBoolean(11),
        a.optJSONArray(12)?.rows { b -> BlockPeriod(b.getInt(0),b.getInt(1),b.getInt(2),b.getBoolean(3),b.getString(4)) })
}

@Entity(tableName = "runtime")
data class RuntimeRow(
    @PrimaryKey val key: Int = 1,
    val attempts: Long = 0, val interventions: Long = 0,
    val accepted: Long = 0, val abandoned: Long = 0,
    val snapshot:String = "[[],[]]"
) {
    fun history(cfg:Config):History {
        val root=JSONArray(snapshot)
        val anchor=root.optJSONArray(2)?.let { a ->
            QuotaAnchor(a.getInt(0),a.getLong(1),java.time.ZonedDateTime.parse(a.getString(2)))
        }
        // Never restore a grant recorded against different rules after an interrupted edit.
        val compatible=root.isNull(3) || decode(root.getString(3))==cfg.rules
        return History(root.getJSONArray(0).rows {
            Daily(LocalDate.ofEpochDay(it.getLong(0)),it.getString(1),it.getLong(2),it.getInt(3),it.getInt(4),it.optLong(5,0L))
        },if(!compatible || !cfg.enabled)emptyList() else root.getJSONArray(1).rows {
            Lease(it.getString(0),it.getString(1),it.getInt(2),it.getLong(3),it.getJSONArray(4).strings())
        },anchor,root.optJSONArray(4)?.rows { ProjectionSpan(it.getLong(0),it.getLong(1)) }.orEmpty())
    }
    fun withHistory(h:History,cfg:Config):RuntimeRow {
        val days=JSONArray(h.rows.map { JSONArray(listOf(it.day.toEpochDay(),it.key,it.millis,it.opens,it.left,it.excludedMillis)) })
        val leases=JSONArray(h.leases.map { JSONArray(listOf(it.id,it.target,it.boot,it.until,JSONArray(it.rules))) })
        val anchor=h.anchor?.let { JSONArray(listOf(it.boot,it.elapsed,it.local.toString())) }
        return copy(snapshot=JSONArray().put(days).put(leases).put(anchor?:JSONObject.NULL)
            .put(if(h.leases.isEmpty())JSONObject.NULL else encode(cfg))
            .put(JSONArray(h.projections.map { JSONArray(listOf(it.start,it.end)) })).toString())
    }
}
@Entity(tableName = "events")
data class LogRow(@PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long, val kind: String, val via: String, val latency: Long = -1)

@Dao
interface Journal {
    @Query("SELECT * FROM runtime WHERE `key`=1") suspend fun state(): RuntimeRow?
    @Query("SELECT * FROM runtime WHERE `key`=2") suspend fun receipt():RuntimeRow?
    @Insert suspend fun mark(receipt:RuntimeRow)
    @Transaction suspend fun transfer(updated:RuntimeRow,receipt:RuntimeRow){
        // A primary-key conflict aborts the entire write, even across process restarts.
        check((state()?.attempts?:0L)==0L)
        mark(receipt)
        save(updated)
    }
    @Query("SELECT * FROM events ORDER BY id DESC LIMIT 120") suspend fun recent(): List<LogRow>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun save(row: RuntimeRow)
    @Insert suspend fun append(row: LogRow)
    @Query("DELETE FROM events WHERE id NOT IN (SELECT id FROM events ORDER BY id DESC LIMIT 120)")
    suspend fun prune()
    @Transaction suspend fun record(row: RuntimeRow, event: LogRow) {
        save(row)
        append(event)
        prune()
    }
}
@Database(entities = [RuntimeRow::class, LogRow::class], version = 1, exportSchema = true)
abstract class ZenDatabase : RoomDatabase() { abstract fun journal(): Journal }

class Storage(private val ctx: Context) {
    private val dao = Room.databaseBuilder(ctx,ZenDatabase::class.java,"zen.db").build().journal()
    suspend fun cutover()=dao.receipt()?.let {
        val meta=JSONArray(it.snapshot)
        meta.getString(1)+" · "+java.util.Date(meta.getLong(2))
    }
    suspend fun transfer(t:Transfer,next:RuntimeRow,h:History,c:Config):String {
        val logs=JSONArray(t.logs.map {JSONArray(listOf(it.wall,it.kind,it.via,it.latency))})
        val receipt=JSONArray().put("ZHI1").put(t.source).put(t.at).put(logs).put(System.currentTimeMillis())
            .put(JSONArray(t.days.map { JSONArray(listOf(it.day.toEpochDay(),it.key,it.millis,it.opens,it.left,it.excludedMillis)) }))
            .put(JSONArray(t.spans.map {JSONArray(listOf(it.start,it.end))}))
        val saved=next.withHistory(h,c)
        val reference=next.copy(key=2,snapshot=receipt.toString())
        require(listOf(saved,reference).all { it.snapshot.toByteArray().size<1500000 })
        dao.transfer(saved,reference)
        return t.source+" · "+java.util.Date(t.at)
    }
    suspend fun load(): Triple<Config,RuntimeRow,List<LogRow>> {
        val p = ctx.settings.data.first()
        val cfg=Config(decode(p[rules]?:"[]"),p[enabled]?:false)
        return Triple(cfg, dao.state() ?: RuntimeRow(), dao.recent())
    }
    suspend fun persist(expected:Config,cfg:Config) {
        ctx.settings.edit { p ->
            val saved=Config(decode(p[rules]?:"[]"),p[enabled]?:false)
            // Null legacy schedules and explicit migrated periods are equivalent.
            val canonical=expected.copy(rules=expected.rules.map { it.copy(schedules=it.periods) })
            val prior=saved.copy(rules=saved.rules.map { it.copy(schedules=it.periods) })
            check(canPersist(Strict.scope,prior,canonical,cfg))
            p[rules]=encode(cfg)
            p[enabled]=cfg.enabled
        }
        if(Metrics.enabled)Metrics.write(true)
    }
    suspend fun record(state:RuntimeRow,h:History,row:LogRow?,cfg:Config) {
        val saved=state.withHistory(h,cfg)
        if(row==null)dao.save(saved) else dao.record(saved,row)
        if(Metrics.enabled)Metrics.write(false)
    }
}
