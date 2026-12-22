package org.example.focus

import java.time.*
import android.os.SystemClock
import org.json.*
import zen.*

/** IO worker only. No raw slices, credential, domain names, PIN or SQL over the bridge. */
object ScreenReport {
    private fun epoch(date:LocalDate,zone:ZoneId)=date.atStartOfDay(zone).toInstant().toEpochMilli()
    private fun date(time:Long,zone:ZoneId)=Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
    private fun changes(before:List<Rule>,after:List<Rule>):Pair<String,String>?{
        val a=before.associateBy{it.id}
        val b=after.associateBy{it.id}
        val id=(a.keys+b.keys).filter{a[it]!=b[it]}.singleOrNull()?:return null
        val x=a[id]?:return null
        val y=b[id]?:return null
        if(!x.enabled || !y.enabled || x.apps!=y.apps)return null
        val kind=when {
            x.copy(waitSeconds=y.waitSeconds)==y -> "wait"
            x.copy(minutes=y.minutes)==y -> "minutes"
            x.copy(opens=y.opens)==y -> "opens"
            x.copy(allowSeconds=y.allowSeconds)==y -> "access"
            x.copy(schedules=y.periods)==y -> "schedule"
            else -> return null
        }
        return id to kind
    }
    @JvmStatic fun read(app:ZenApplication,start:String,days:Int):String {
        require(days in 1..31)
        val zone=ZoneId.systemDefault()
        val first=LocalDate.parse(start)
        val now=ZonedDateTime.now()
        require(first.year in 2000..2100 && first<=now.toLocalDate())
        val from=first.minusDays(14)
        val until=minOf(first.plusDays(days.toLong()),now.toLocalDate().plusDays(1))
        val c=app.coordinator
        val mask=c.exclusions()
        val d=c.ui.value
        check(d.ready)
        Web.init(app)
        val policy=Web.state.value.policy
        val report=JSONObject().put("v",1).put("running",d.running).put("enabled",d.config.enabled)
            .put("web",Web.live!=null).put("webPending",Web.state.value.requested)
            .put("cats",JSONArray(policy.enabled.map{it.name})).put("exceptions",policy.exceptions.size)
            .put("custom",policy.custom.size).put("strict",Strict.scope!=null)
        val quota=d.history.anchor?.resolve(Strict.time().boot,SystemClock.elapsedRealtime(),now)?.toLocalDate()?:now.toLocalDate()
        val today=d.history.rows.filter{it.day==quota}.associateBy{it.key}
        val rules=JSONArray()
        for(r in d.config.rules.take(200)){
            val row=today["group/"+r.id]
            rules.put(JSONObject().put("id",r.id).put("global",r.global).put("name",r.name.take(100))
                .put("apps",JSONArray(r.apps.take(500))).put("on",r.enabled)
                .put("scheduled",r.periods.any{it.enabled}).put("blocked",BlockWeek(listOf(r)).blocked(now))
                .put("active",!r.strict && r.applies(now.toLocalDateTime())).put("onlySchedule",r.strict)
                .put("wait",r.waitSeconds).put("access",r.allowSeconds?:JSONObject.NULL)
                .put("opens",r.opens).put("minutes",r.minutes).put("used",row?.millis?:0L)
                .put("grants",row?.opens?:0))
        }
        report.put("rules",rules)
        val effective=JSONObject()
        if(d.running){
            val active=d.config.rules.take(200).filter{it.enabled}
            val blocked=active.filter{BlockWeek(listOf(it)).blocked(now)}.toSet()
            val regular=active.filter{!it.strict && it.applies(now.toLocalDateTime())}.toSet()
            fun balance(r:Rule)=r.minutes*60000L-(today["group/"+r.id]?.millis?:0L)
            val index=mutableMapOf<String,MutableList<Rule>>()
            for(r in active)for(pkg in r.apps.take(500))index.getOrPut(pkg){mutableListOf()}.add(r)
            for((pkg,rulesForApp) in index.entries.take(1000)){
                val current=rulesForApp.filter{it in regular}
                val schedule=rulesForApp.firstOrNull{it in blocked}
                val exhausted=current.firstOrNull{it.minutes>0 && balance(it)<=0L ||
                    it.opens>0 && (today["group/"+it.id]?.opens?:0)>=it.opens}
                val list=JSONArray()
                fun note(kind:String,rule:Rule?){if(rule!=null)list.put(JSONArray().put(kind).put(rule.id))}
                when {
                    schedule!=null -> note("schedule",schedule)
                    exhausted!=null -> note("quota",exhausted)
                    else -> {
                        note("wait",current.filter{it.waitSeconds>0}.maxByOrNull{it.waitSeconds})
                        note("access",current.filter{it.allowSeconds!=null}.minByOrNull{it.allowSeconds!!})
                        note("balance",current.filter{it.minutes>0}.minByOrNull{balance(it)})
                    }
                }
                if(list.length()>0)effective.put(pkg,list)
            }
        }
        report.put("effective",effective)
        val profiles=JSONObject()
        var day=from
        while(day<until){
            val data=c.insights.read(day.toString())
            if(data!=null){
                val a=epoch(day,zone)
                val b=epoch(day.plusDays(1),zone)
                val m=data.coverage
                val clean=!m.partialStart && !m.partialEnd && m.zone==zone.id && b-a==86400000L &&
                    mask.countedMillis(a,b)==b-a && m.observedUntil>=b
                val apps=JSONObject()
                val sums=data.profiles()
                if(sums.size<=256){
                    for((pkg,v) in sums)apps.put(pkg,JSONArray().put(v.starts).put(v.longest).put(JSONArray(v.hours.toList())))
                    profiles.put(day.toString(),JSONObject().put("clean",clean).put("apps",apps))
                }
            }
            day=day.plusDays(1)
        }
        report.put("profiles",profiles)
        val db=c.insights.readableDatabase
        val lower=epoch(from,zone).toString()
        val upper=epoch(until,zone).toString()
        val counts=linkedMapOf<Triple<String,String,String>,IntArray>()
        var truncated=false
        // Only a replaced unresolved screen is folded into its successor. A voluntary choice is final.
        var lastPkg=""
        var ended=0L
        var prev:List<IntArray> = emptyList()
        db.rawQuery("SELECT wall,pkg,groupsJson,outcome,ended,reason FROM attempts WHERE wall>=? AND wall<? ORDER BY wall,rowid LIMIT 10001",arrayOf(lower,upper)).use { rows->
            if(rows.count>10000)truncated=true
            else while(rows.moveToNext()){
                val at=rows.getLong(0)
                val pkg=rows.getString(1)
                if(counts.size>5000){truncated=true;break}
                val dt=date(at,zone).toString()
                val groups=JSONArray(rows.getString(2))
                val outcome=rows.getString(3)
                if(pkg==lastPkg && at-ended in 0L..1000L)prev.forEach{it[0]--}
                val keys=listOf("","@"+pkg)+List(groups.length()){groups.getString(it)}
                val records=keys.map { key->
                    val summary=counts.getOrPut(Triple(dt,key,pkg)){IntArray(5)}
                    summary[0]++
                    when(outcome){
                        "GRANTED"->summary[1]++
                        "ABANDONED"->summary[2]++
                        "BLOCKED"->{summary[3]++;if(rows.getString(5)==DAILY_TIME_REACHED)summary[4]++}
                    }
                    summary
                }
                prev=if(outcome=="INTERRUPTED" && !rows.isNull(4))records else emptyList()
                lastPkg=pkg
                ended=rows.getLong(4)
            }
        }
        val attempts=JSONArray()
        if(counts.size>5000)truncated=true
        if(!truncated)counts.forEach{(key,v)->if(v[0]>0)attempts.put(JSONArray().put(key.first).put(key.second).put(key.third).put(JSONArray(v.toList())))}
        report.put("attempts",attempts).put("truncated",truncated)
        val edits=JSONArray()
        db.rawQuery("SELECT wall,enabled,rules FROM edits WHERE wall<? ORDER BY wall DESC,rev DESC LIMIT 101",arrayOf(upper)).use { rows->
            var next:List<Rule>?=null
            var enabled=false
            var at=0L
            while(rows.moveToNext()){
                val list=decode(rows.getString(2))
                if(next!=null){
                    val change=if(enabled && rows.getInt(1)==1)changes(next!!,list) else null
                    edits.put(JSONArray().put(date(at,zone).toString()).put(change?.first?:"").put(change?.second?:""))
                }
                enabled=rows.getInt(1)==1
                at=rows.getLong(0)
                next=list
                if(at<lower.toLong())break
            }
            if(next!=null && at>=lower.toLong())edits.put(JSONArray().put(date(at,zone).toString()).put("").put(""))
        }
        report.put("edits",edits)
        return report.toString().also{require(it.length<=1800000)}
    }
}
