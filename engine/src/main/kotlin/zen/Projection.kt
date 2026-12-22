package zen

/** Android-independent classifier. A presentation display alone is never sufficient. */
data class VideoEvidence(
    val samsung:Boolean, val selected:Boolean, val connecting:Boolean, val enabled:Boolean,
    val television:Boolean, val smartViewLabel:Boolean, val matched:Boolean,
    val active:Boolean, val desktop:Boolean
) {
    val exclude get()=samsung && !desktop && selected && !connecting && enabled &&
        matched && active && (television || smartViewLabel)
    val decision get()=when {
        desktop -> "Desktop"
        connecting -> "Connecting"
        !selected || !enabled -> "No active video route"
        !matched -> "No matching presentation"
        !active -> "Display inactive"
        !samsung || !(television || smartViewLabel) -> "Unverified route"
        else -> "Likely Smart View"
    }
}

/** Half-open interval. Use a single clock domain per timeline. */
data class ProjectionSpan(val start:Long,val end:Long) {
    init { require(end>=start) }
}

/** Build once per history revision. Subtract the union before any aggregation. */
class ProjectionTimeline(spans:List<ProjectionSpan>) {
    val intervals:List<ProjectionSpan> = buildList<ProjectionSpan> {
        for(span in spans.sortedBy { it.start }){
            if(span.start==span.end)continue
            val last=lastOrNull()
            if(last==null || last.end<span.start)add(span)
            else if(span.end>last.end)set(lastIndex,ProjectionSpan(last.start,span.end))
        }
    }
    /** Exact fragments for the statistical journal, using the same normalized spans. */
    fun retained(start:Long,end:Long):List<ProjectionSpan> = buildList {
        var next=start
        for(i in firstAfter(start) until intervals.size){
            val gap=intervals[i]
            if(gap.start>=end)break
            if(next<gap.start)add(ProjectionSpan(next,gap.start))
            next=maxOf(next,gap.end)
        }
        if(next<end)add(ProjectionSpan(next,end))
    }
    fun countedMillis(start:Long,end:Long):Long {
        if(end<=start)return 0
        var left=end-start
        for(i in firstAfter(start) until intervals.size){
            val span=intervals[i]
            if(span.start>=end)break
            left-=minOf(end,span.end)-maxOf(start,span.start)
        }
        return left
    }
    private fun firstAfter(start:Long):Int {
        var low=0
        var high=intervals.size
        while(low<high){
            val mid=(low+high) ushr 1
            if(intervals[mid].end<=start)low=mid+1 else high=mid
        }
        return low
    }
}

/** Live charging uses elapsed time only. Only observed portions enter wall-clock history. */
internal class ProjectionLog {
    private var start:Long?=null
    private var epoch=0L
    private var recent=ProjectionTimeline(emptyList())
    private var archive=emptyList<ProjectionSpan>()
    fun restore(saved:List<ProjectionSpan>){archive=ProjectionTimeline(saved).intervals}
    fun change(active:Boolean,now:Long,wall:Long):Boolean {
        if(active==(start!=null))return false
        if(active){
            start=now
            epoch=wall
        } else {
            val from=start!!
            if(now<from)return false
            // Engine samples at most five seconds. Retain the tail for late UsageEvents.
            recent=ProjectionTimeline(recent.intervals.filter { it.end>now-5000 }+ProjectionSpan(from,now))
            archive=snapshot(now)
            start=null
        }
        return true
    }
    fun excluded(from:Long,to:Long):Long {
        val stop=start?.coerceIn(from,to)?:to
        return to-from-recent.countedMillis(from,stop)
    }
    fun snapshot(now:Long):List<ProjectionSpan> {
        val from=start?:return archive
        if(now<=from)return archive
        val span=ProjectionSpan(epoch,epoch+(now-from))
        if(archive.isEmpty() || archive.last().end<epoch)return archive+span
        return ProjectionTimeline(archive+span).intervals
    }
}

/** One opportunity per gate, shared by the overlay and its activity replacement. */
class WaitFeedback(private val gate:Gate) {
    private var consumed=false
    fun take(now:Long,visible:Boolean,allowed:Boolean,preference:Boolean):Boolean {
        if(consumed || now<gate.ready)return false
        consumed=true
        return gate.reason==null && gate.ready>gate.start && visible && allowed && preference
    }
}
