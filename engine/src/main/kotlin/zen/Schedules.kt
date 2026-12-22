package zen

import java.time.*
import java.time.format.DateTimeFormatter
import java.util.BitSet
import java.util.Locale

/** Local civil time. Days select the start of overnight spans, Monday = bit 0. */
data class BlockPeriod(val start:Int,val end:Int,val days:Int=127,val enabled:Boolean=true,val name:String=""){
    init { require(start in 0..1439 && end in 0..1439 && days in 1..127) }
    internal fun addTo(bits:BitSet){
        if(!enabled)return
        for(day in 0..6)if(days and (1 shl day)!=0){
            val a=day*1440
            if(start==end)bits.set(a,a+1440)
            else if(start<end)bits.set(a+start,a+end)
            else {
                bits.set(a+start,a+1440)
                val b=(a+1440)%WEEK
                bits.set(b,b+end)
            }
        }
    }
}

private const val WEEK=10080
private fun ZonedDateTime.index()=(dayOfWeek.value-1)*1440+hour*60+minute
internal fun Rule.absoluteHours()=BitSet(WEEK).also { bits ->
    periods.forEach { it.addTo(bits) }
}
internal fun Rule.regularHours()=BitSet(WEEK).also {
    if(!strict)BlockPeriod(start,end,days).addTo(it)
}

/** Reuse the union across polls. Advance to a boundary or an offset change,
 * whichever happens first, including the repeated hour in autumn. */
class BlockWeek(rules:List<Rule>){
    private val bits=BitSet(WEEK)
    init { rules.filter{it.enabled}.forEach { rule->rule.periods.forEach { it.addTo(bits) } } }
    fun blocked(time:ZonedDateTime)=bits[time.index()]
    fun changeAfter(time:ZonedDateTime):ZonedDateTime? {
        val active=blocked(time)
        if(bits.isEmpty || bits.nextClearBit(0)>=WEEK)return null
        var point=time
        while(true){
            val i=point.index()
            var j=if(active)bits.nextClearBit(i) else bits.nextSetBit(i)
            if(j<0 || j>=WEEK)j=WEEK+if(active)bits.nextClearBit(0) else bits.nextSetBit(0)
            val boundary=point.withSecond(0).withNano(0).plusMinutes((j-i).toLong())
            val transition=point.zone.rules.nextTransition(point.toInstant())
            if(transition==null || transition.instant>boundary.toInstant())return boundary
            point=transition.instant.atZone(point.zone)
            if(blocked(point)!=active)return point
        }
    }
}

class ScheduleIndex(private val config:Config){
    private val weeks=mutableMapOf<String,BlockWeek>()
    fun forApp(pkg:String)=weeks.getOrPut(pkg){BlockWeek(config.rules.filter{pkg in it.apps})}
    fun label(pkg:String,now:ZonedDateTime):String? {
        val week=forApp(pkg)
        if(!week.blocked(now))return null
        val end=week.changeAfter(now)?:return "Blocked all week"
        val regular=config.rules.any { !it.strict && pkg in it.apps && it.applies(end.toLocalDateTime()) }
        val pattern=if(end.toLocalDate()==now.toLocalDate())"HH:mm" else "EEE HH:mm"
        return (if(regular)"Schedule ends " else "Blocked until ")+end.format(DateTimeFormatter.ofPattern(pattern,Locale.ENGLISH))
    }
    fun summary(r:Rule,now:ZonedDateTime):String? {
        if(!config.enabled || !r.enabled)return null
        val labels=r.apps.mapNotNull { label(it,now) }
        if(labels.isEmpty())return null
        if(labels.size!=r.apps.size)return "${labels.size} of ${r.apps.size} apps blocked"
        return labels.distinct().singleOrNull()?:"All apps blocked · different end times"
    }
}
