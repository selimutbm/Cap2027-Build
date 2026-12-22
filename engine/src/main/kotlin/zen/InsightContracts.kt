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
