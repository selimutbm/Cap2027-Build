package zen

/** Labels are user choices, never inferred from foreground or DNS. */
enum class SnapStep(val label:String) {
    CAMERA("Camera"), CHAT("Chat"), FRIEND("Friends’ stories"), DISCOVER("Discover"),
    SPOTLIGHT("Spotlight"), MAP("Snap Map"), MEMORIES("Memories"), HUB("Stories screen")
}

class SnapSession {
    private val classes=mutableMapOf<String,String>()
    fun alias(name:String?):String {
        if(name.isNullOrBlank())return "?"
        return classes[name] ?: if(classes.size>=64)"?" else "A${classes.size+1}".also { classes[name]=it }
    }
}

data class SnapEvent(val ms:Long,val kind:Int,val id:String)
data class SnapResult(val step:SnapStep,val trail:String,val detail:String)

/** One bounded observation. Only fixed public buckets ever enter the buffer. */
class SnapWindow(val step:SnapStep,val wall:Long,val elapsed:Long,val dns:Boolean) {
    companion object {
        const val LIMIT=45000L
        const val PKG="com.snapchat.android"
        fun bucket(name:String):String?=when(name.lowercase().trimEnd('.')) {
            "story-feed.api.snapchat.com" -> "feed"
            "story.snapchat.com" -> "story"
            "bolt-gcdn.sc-cdn.net" -> "bolt"
            "cf-st.sc-cdn.net" -> "cf"
            "snap-attachments.snapchat.com" -> "attachments"
            else -> {
                val n=name.lowercase().trimEnd('.')
                when {
                    n.endsWith(".api.snapchat.com") -> "api"
                    n=="snapchat.com" || n.endsWith(".snapchat.com") -> "snap"
                    n=="sc-cdn.net" || n.endsWith(".sc-cdn.net") -> "cdn"
                    n=="sc-static.net" || n.endsWith(".sc-static.net") -> "static"
                    else -> null
                }
            }
        }
    }
    private val hits=mutableListOf<Pair<Long,String>>()
    private var overflow=false
    private var closed=false
    @Synchronized fun observe(name:String,now:Long) {
        if(!dns || closed || now-elapsed !in 0L until LIMIT)return
        val group=bucket(name)?:return
        if(hits.size<256)hits.add((now-elapsed) to group) else overflow=true
    }
    fun valid(end:Long,now:Long)=now-elapsed in 1L..LIMIT &&
        kotlin.math.abs((end-wall)-(now-elapsed))<=500L

    @Synchronized fun finish(duration:Long,events:List<SnapEvent>,available:Boolean):SnapResult? {
        closed=true
        if(duration !in 1L..LIMIT || events.size>96)return null
        val ordered=events.filter { it.ms in 0L until duration && it.kind in setOf(1,2,23) }.sortedBy{it.ms}
        val resumed=ordered.filter{it.kind==1}
        if(resumed.isEmpty())return null
        val counts=sortedMapOf<String,Int>()
        var index=0
        var active:String?=null
        for((at,group) in hits.sortedBy{it.first}) {
            while(index<ordered.size && ordered[index].ms<=at) {
                val e=ordered[index++]
                if(e.kind==1)active=e.id else if(active==e.id)active=null
            }
            if(active!=null && active!="?" && at<duration)counts[group]=(counts[group]?:0)+1
        }
        val trace=ordered.joinToString(" "){
            val kind=when(it.kind){1->"R";2->"P";else->"S"}
            "${it.ms/100}:$kind${it.id}"
        }
        val network=when {
            !dns -> "off"
            !available -> "interrupted"
            overflow -> "overflow"
            else -> counts.toString()
        }
        return SnapResult(step,resumed.joinToString(" → "){it.id},"${step.name} t=${duration/100} events=$trace dns=$network")
    }
}

fun snapReport(results:List<SnapResult>)=buildString {
    appendLine("Zen2027 0.6.0-exp | Snapchat | labels selected manually")
    appendLine("100ms bins since launch request. R resume, P pause, S stop. A# per-session class, ? unknown.")
    appendLine("DNS buckets during estimated foreground only. Device-wide, no caller attribution. {} = no matching observations.")
    results.forEachIndexed { index,item -> appendLine("${index+1} ${item.detail}") }
    appendLine("Shared resumed classes (not proof of identical content):")
    results.flatMap{r->r.trail.split(" → ").filter{it!="?"}.map{it to r.step.name}}
        .groupBy({it.first},{it.second}).forEach{(id,steps)->
            if(steps.distinct().size>1)appendLine("$id ${steps.distinct().joinToString()}")
        }
}
