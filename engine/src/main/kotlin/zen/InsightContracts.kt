package zen

/** Net observations, never a quota input. Half-open epoch milliseconds. */
data class ScreenSlice(val start:Long,val end:Long,val packages:Set<String>)
data class Coverage(val date:String,val zone:String,val partialStart:Boolean,val partialEnd:Boolean,val observedUntil:Long)
data class UsageDay(val coverage:Coverage,val slices:List<ScreenSlice>) {
    fun unionMillis(selected:Set<String>,from:Long,to:Long):Long = slices.sumOf {
        if (it.packages.any(selected::contains)) (minOf(it.end,to)-maxOf(it.start,from)).coerceAtLeast(0L) else 0L
    }
}
enum class Outcome { OPEN, GRANTED, ABANDONED, BLOCKED, INTERRUPTED }
/** Reserved for Beta. null is off. Never derived from the informational target. */
data class SelectedLimit(val packages:Set<String>,val dailyMillis:Long) {
    init { require(packages.isNotEmpty() && dailyMillis>0) }
}
data class FutureLimits(val global:SelectedLimit?=null)

/** One continuous foreground interval, independent of grants. Concurrent apps form a union per key. */
class Sessions {
    val hours=LongArray(24)
    var starts=0
    var longest=0L
    var millis=0L
    private var last=-1L
    private var length=0L
    fun add(start:Long,end:Long,hour:Int){
        if(end<=last || end<=start)return
        if(start>last){starts++;length=0L}
        val part=end-maxOf(last,start)
        hours[hour]+=part
        millis+=part
        length+=part
        longest=maxOf(longest,length)
        last=end
    }
}
fun UsageDay.profiles():Map<String,Sessions>{
    val zone=java.time.ZoneId.of(coverage.zone)
    val map=mutableMapOf<String,Sessions>()
    for(slice in slices){
        var from=slice.start
        while(from<slice.end){
            val z=java.time.Instant.ofEpochMilli(from).atZone(zone)
            val until=minOf(slice.end,z.truncatedTo(java.time.temporal.ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli().coerceAtLeast(from+1))
            for(pkg in slice.packages)map.getOrPut(pkg){Sessions()}.add(from,until,z.hour)
            from=until
        }
    }
    return map
}
