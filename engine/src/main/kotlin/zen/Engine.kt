package zen

import java.time.*

enum class Mode { USAGE }
enum class Source { USAGE, TIMER, SYSTEM }

// Stable ledger key across membership, amount and enablement edits. Encoded by ZEN1.
const val GLOBAL_ID="00000000-0000-4000-8000-000000000001"
val Rule.global get()=id==GLOBAL_ID
fun globalRule(packages:Set<String>,minutes:Int,enabled:Boolean=true)=
    Rule(GLOBAL_ID,"Global daily limit",packages,enabled,0,null,minutes=minutes,schedules=emptyList())

data class Rule(
    val id:String, val name:String, val apps:Set<String>,
    val enabled:Boolean=true, val waitSeconds:Int=10, val allowSeconds:Int?=300,
    val opens:Int=0, val minutes:Int=0, val days:Int=127,
    val start:Int=0, val end:Int=0, val strict:Boolean=false,
    val schedules:List<BlockPeriod>?=null
) {
    // Null represents the pre-0.6.4 format. An explicit empty list stays empty.
    val periods:List<BlockPeriod> get()=schedules ?: if(strict)listOf(BlockPeriod(start,end,days)) else emptyList()
    init {
        if(global)require(minutes>0 && waitSeconds==0 && opens==0 && allowSeconds==null &&
            !strict && periods.isEmpty() && days==127 && start==end)
        require(id.isNotBlank() && days in 1..127)
        require(waitSeconds in 0..86400 && (allowSeconds==null || allowSeconds in 1..86400))
        require(minutes in 0..1440 && opens in 0..9999 && start in 0..1439 && end in 0..1439)
    }
    fun applies(t:LocalDateTime):Boolean {
        val minute=t.hour*60+t.minute
        val day=when {
            start==end -> t
            start<end -> if(minute in start until end)t else return false
            minute>=start -> t
            minute<end -> t.minusDays(1)
            else -> return false
        }
        return enabled && (days and (1 shl (day.dayOfWeek.value-1)))!=0
    }
}
data class Config(val rules:List<Rule> = emptyList(),val enabled:Boolean=false) {
    init { require(rules.all { it.apps.isNotEmpty() } && rules.map { it.id }.distinct().size==rules.size) }
    val active get()=enabled && rules.any { it.enabled }
    val mode get()=Mode.USAGE
}
data class Lease(val id:String,val target:String,val boot:Int,val until:Long?,val rules:Set<String>,val untilExit:Boolean=false) {
    fun validAt(now:Long)=until?.let { it>now } ?: untilExit
}
const val DAILY_TIME_REACHED="Daily time limit reached"
data class Gate(val id:String,val start:Long,val ready:Long,val source:Source,val observed:Long,
    val target:String,val allow:Int?,val reason:String?,val rules:Set<String>,val blockLabel:String?=null,val quotaDay:LocalDate?=null)
enum class Result { IGNORE, SHOW, HIDE, ACCEPT, ABANDON }

data class Daily(val day:LocalDate,val key:String,val millis:Long=0,val opens:Int=0,val left:Int=0,val excludedMillis:Long=0) {
    val statisticsMillis get()=(millis-excludedMillis).coerceAtLeast(0)
    operator fun plus(other:Daily)=copy(millis=millis+other.millis,opens=opens+other.opens,left=left+other.left,excludedMillis=excludedMillis+other.excludedMillis)
}
data class History(val rows:List<Daily> = emptyList(),val leases:List<Lease> = emptyList(),val anchor:QuotaAnchor?=null,val projections:List<ProjectionSpan> = emptyList())

/** Monotonic durations, local civil days. Single writer, no Android dependency. */
class Engine(private val boot:Int, private val wall:()->ZonedDateTime={ZonedDateTime.now()}, private val newId:()->String) {
    var config=Config()
        private set
    var gate:Gate?=null
        private set
    private var schedules=ScheduleIndex(config)
    private var blockMinute:ZonedDateTime?=null
    private var target:String?=null
    private val grants=mutableMapOf<String,Lease>()
    private val ledger=mutableMapOf<Pair<LocalDate,String>,Daily>()
    val onTarget get()=target!=null
    val lease get()=target?.let { grants[it] }
    private var lastSignal=-1L
    private var suppressUntil=-1L
    private var sampled=0L
    private var previous=wall()
    private var quota:QuotaAnchor?=null
    private fun quotaTime(now:Long,t:ZonedDateTime):ZonedDateTime {
        val anchor=quota
        val effective=anchor?.resolve(boot,now,t)?:t
        if(anchor==null || boot!=anchor.boot || now<anchor.elapsed ||
            effective.toLocalDate()!=anchor.local.toLocalDate() || effective.zone!=anchor.local.zone){
            quota=QuotaAnchor(boot,now,effective)
            dirty=true
        }
        return effective
    }
    private var tracked=listOf<Rule>()
    var dirty=false
        private set

    private val projection=ProjectionLog()
    fun projectionChanged(active:Boolean,now:Long,epoch:Long):Boolean {
        if(!projection.change(active,now,epoch))return false
        dirty=true
        return true
    }
    fun snapshot(now:Long=sampled):History {
        dirty=false
        return History(ledger.values.toList(),grants.values.filterNot { it.untilExit },quota,projection.snapshot(now))
    }
    fun restore(data:History) {
        quota=data.anchor
        projection.restore(data.projections)
        data.rows.forEach { ledger[it.day to it.key]=it }
        data.leases.filterNot { it.untilExit }.forEach { grants[it.target]=it }
    }
    fun configure(next:Config,now:Long) {
        interrupt(now)
        val old=config
        config=next
        schedules=ScheduleIndex(next)
        blockMinute=null
        grants.entries.removeAll { (pkg,l) ->
            !next.active || boot<0 || l.boot!=boot || !l.validAt(now) ||
            !next.rules.any { it.enabled && pkg in it.apps } ||
            (old.active && old.rules.filter { pkg in it.apps }!=next.rules.filter { pkg in it.apps })
        }
        dirty=true
    }
    private fun update(day:LocalDate,key:String,edit:(Daily)->Daily) {
        val index=day to key
        ledger[index]=edit(ledger[index]?:Daily(day,key))
        dirty=true
    }
    private fun keys(pkg:String,rules:List<Rule>)=listOf(pkg)+rules.map { "group/"+it.id }

    // Only charge visible, unoccluded intervals. Never infer usage during process loss.
    private fun sample(now:Long,t:ZonedDateTime) {
        val pkg=target
        if(!parked && pkg!=null && gate==null && now>sampled && now-sampled<=5000 && sampled>=suppressUntil) {
            val until=if(tracked.isEmpty())now else lease?.let { minOf(now,it.until?:now) }?:sampled
            var remaining=until-sampled
            var point=previous
            while(remaining>0) {
                val midnight=point.toLocalDate().plusDays(1).atStartOfDay(point.zone)
                val interval=minOf(remaining,Duration.between(point,midnight).toMillis().coerceAtLeast(1))
                val part=tracked.fold(interval){ limit,r ->
                    if(r.minutes==0)limit else minOf(limit,(r.minutes*60000L-
                        (ledger[point.toLocalDate() to "group/"+r.id]?.millis?:0)).coerceAtLeast(0))
                }
                val from=until-remaining
                val excluded=projection.excluded(from,from+part)
                keys(pkg,tracked).forEach { k -> update(point.toLocalDate(),k){
                    it.copy(millis=it.millis+part,excludedMillis=it.excludedMillis+excluded)
                } }
                remaining-=interval
                point=midnight
            }
        }
        sampled=now
        previous=quotaTime(now,t)
    }
    private fun leaveTarget() {
        lease?.takeIf { it.untilExit }?.let { grants.remove(it.target);dirty=true }
    }
    // A pause without another resumed app is not evidence of a new opening.
    private var parked=false
    fun pauseUsage(now:Long) {
        if(lease?.untilExit==true && !parked){ sample(maxOf(now,sampled),wall());parked=true }
    }
    fun interrupt(now:Long):Result {
        sample(now,wall())
        lastSignal=maxOf(now,lastSignal)
        leaveTarget();parked=false
        target=null
        tracked=emptyList()
        suppressUntil=-1
        return hide()
    }
    fun focus(pkg:String?,source:Source,observed:Long,now:Long):Result {
        if(!config.active || observed<lastSignal || observed>now)return Result.IGNORE
        val t=wall()
        val next=pkg?.takeIf { p -> config.rules.any { it.enabled && p in it.apps } }
        if(next!=target && observed in sampled..now) {
            sample(observed,t.minusNanos((now-observed)*1000000))
            sampled=now
            previous=quotaTime(now,t)
        } else sample(now,t)
        lastSignal=observed
        if(next!=target){ leaveTarget();suppressUntil=-1 }
        parked=false
        target=next
        return evaluate(now,t,source,observed)
    }
    private fun hide():Result {
        if(gate==null)return Result.IGNORE
        gate=null
        return Result.HIDE
    }
    private fun evaluate(now:Long,t:ZonedDateTime,source:Source,observed:Long):Result {
        val pkg=target?:return hide()
        val day=previous.toLocalDate()
        val week=schedules.forApp(pkg)
        if(week.blocked(t)){
            if(grants.remove(pkg)!=null)dirty=true
            if(now<suppressUntil)return hide()
            val old=gate
            val minute=t.withSecond(0).withNano(0)
            if(old?.target==pkg && old.blockLabel!=null && blockMinute==minute)return Result.IGNORE
            val label=schedules.label(pkg,t)!!
            blockMinute=minute
            if(old?.target==pkg && old.blockLabel==label)return Result.IGNORE
            tracked=config.rules.filter { it.enabled && pkg in it.apps && BlockWeek(listOf(it)).blocked(t) }
            gate=Gate(newId(),now,now,source,observed,pkg,0,"Blocked by schedule",tracked.map{it.id}.toSet(),label)
            return Result.SHOW
        }
        tracked=config.rules.filter { !it.strict && pkg in it.apps && it.applies(t.toLocalDateTime()) }.sortedBy { it.id }
        if(tracked.isEmpty() || now<suppressUntil)return hide()
        val ids=tracked.map { it.id }.toSet()
        val valid=lease?.let { it.validAt(now) && it.rules.containsAll(ids) }==true
        var budget=tracked.mapNotNull { it.allowSeconds }.minOrNull()?.times(1000L)
        var lastDailySecond=false
        var exhausted=false
        for(r in tracked) {
            val stat=ledger[day to "group/"+r.id]
            if(r.minutes>0){
                val left=r.minutes*60000L-(stat?.millis?:0L)
                if(left<=1000L)lastDailySecond=true
                budget=minOf(budget?:left,left)
            }
            if(r.opens>0 && (stat?.opens?:0)>=r.opens) exhausted=true
        }
        // Preserve the last millisecond of a live grant. Only a NEW timed wait
        // is pointless when the tightest daily budget would display one second.
        if(valid && (budget==null || budget>0))return hide()
        val wait=tracked.maxOf { it.waitSeconds }
        val reason=when {
            budget!=null && budget<=0 -> DAILY_TIME_REACHED
            lastDailySecond && wait>0 -> DAILY_TIME_REACHED
            exhausted -> "Daily opening limit reached"
            else -> null
        }
        // A ceiling alone must never show a Continue prompt or mint a recorded grant.
        // Re-evaluate the live shared balance on every sample, even for this passive lease.
        if(reason==null && tracked.size==1 && tracked.first().global){
            grants[pkg]=Lease(newId(),pkg,boot,null,ids,true)
            return hide()
        }
        if(grants.remove(pkg)!=null)dirty=true
        val old=gate
        val caption=if(reason!=null)null else budget?.let { ((it+999)/1000).toInt() }
        if(old!=null && old.target==pkg && old.rules==ids && old.reason==reason && old.allow==caption && old.quotaDay==day)return Result.IGNORE
        gate=Gate(newId(),now,if(reason==null)now+wait*1000L else now,source,observed,
            pkg,caption,reason,ids,quotaDay=day)
        return Result.SHOW
    }
    fun tick(now:Long,expectedLease:String?=lease?.id):Result {
        if(expectedLease!=lease?.id)return Result.IGNORE
        if(!onTarget || parked)return Result.IGNORE
        val t=wall()
        sample(now,t)
        return evaluate(now,t,Source.TIMER,now)
    }
    // A gate already represents a checked budget. No usage accrues while it is visible.
    fun stillAvailable(g:Gate,now:Long):Boolean {
        if(gate!==g || g.reason!=null || target!=g.target || parked || now<g.ready)return false
        val t=wall()
        if(schedules.forApp(g.target).blocked(t))return false
        if(quota?.resolve(boot,now,t)?.toLocalDate()!=g.quotaDay)return false
        return config.rules.filter { !it.strict && g.target in it.apps && it.applies(t.toLocalDateTime()) }
            .map { it.id }.toSet()==g.rules
    }
    fun accept(id:String,now:Long):Result {
        val g=gate?:return Result.IGNORE
        if(id!=g.id || g.reason!=null || now<g.ready || target!=g.target)return Result.IGNORE
        val t=wall()
        sample(now,t)
        val check=evaluate(now,t,Source.TIMER,now)
        if(check!=Result.IGNORE)return check
        keys(g.target,tracked).forEach { k -> update(previous.toLocalDate(),k){ it.copy(opens=it.opens+1) } }
        // A background lease must not survive an entire scheduled interruption.
        val boundary=schedules.forApp(g.target).changeAfter(t)
        // Round only the label. Never grant the rounded-up partial second.
        val cap=tracked.mapNotNull { it.allowSeconds }.minOrNull()
        val end=boundary?.let { Duration.between(t,it).toMillis().coerceAtLeast(1L) }
        // Open-ended grants are memory-only. Their budget is charged on visible samples.
        val session=cap?.let { seconds ->
            tracked.fold(seconds*1000L){ limit,r ->
                val used=ledger[previous.toLocalDate() to "group/"+r.id]?.millis?:0L
                if(r.minutes==0)limit else minOf(limit,r.minutes*60000L-used)
            }
        }
        val span=listOfNotNull(end,session).minOrNull()
        grants[g.target]=Lease(g.id,g.target,boot,span?.let { now+it },g.rules,cap==null)
        gate=null
        return Result.ACCEPT
    }
    fun abandon(id:String,now:Long):Result {
        val g=gate?:return Result.IGNORE
        if(g.id!=id)return Result.IGNORE
        val day=quotaTime(now,wall()).toLocalDate()
        keys(g.target,tracked).forEach { k -> update(day,k){ it.copy(left=it.left+1) } }
        gate=null
        suppressUntil=now+900
        return Result.ABANDON
    }
}

/** Only an active target and its transitions are retained. */
class UsageCursor {
    var lastMillis = Long.MIN_VALUE
        private set
    private var seen = mutableSetOf<String>()
    private var current: String? = null
    fun update(time: Long, pkg: String, activity: String, resumed: Boolean): Boolean {
        if (time < lastMillis) return false
        if (time > lastMillis) { seen.clear(); lastMillis = time }
        if (!seen.add("$pkg/$activity/$resumed")) return false
        if (resumed) { current = "$pkg/$activity"; return true }
        if (current != "$pkg/$activity") return false
        current = null
        return true
    }
}

object Sampling {
    fun delayMs(mode: Mode, interactive: Boolean, busy: Boolean, recent: Boolean): Long? =
        when {
            !interactive -> null
            busy || recent -> 220L
            else -> 650L
        }
}
