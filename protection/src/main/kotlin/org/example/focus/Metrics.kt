package org.example.focus

import android.os.SystemClock
import java.util.Locale
import java.util.Date

object Metrics {
    val projection=kotlinx.coroutines.flow.MutableStateFlow("Checking")
    private var requested=0
    private var muted=0
    @Synchronized fun feedback(sent:Boolean){ if(sent)requested++ else muted++ }
    @Volatile private var until=0L
    val enabled get()=until!=0L && now()<until
    @Volatile var app=0L
    @Volatile var vpn=0L
    @Volatile var transport="None"
    @Volatile var loadMs=-1L
    private var links=0L
    private var retries=0L
    private var failures=0L
    private var timeouts=0L
    private var busy=0L
    private var polls=0L
    private var intervals=0L
    private var total=0L
    private var last=0L
    private var requests=0L
    private var blocked=0L
    private var answered=0L
    private var micros=0L
    private var decisions=0L
    private var hits=0L
    private var saves=0L
    private var edits=0L
    private var since=0L
    private val samples=LongArray(256)
    private val pauses=ArrayDeque<String>()
    private val incidents=ArrayDeque<String>()
    fun now()=SystemClock.elapsedRealtime()
    @Synchronized fun enable(value:Boolean){
        until=0
        polls=0;intervals=0;total=0;last=0
        requests=0;blocked=0;answered=0;micros=0
        hits=0;decisions=0;saves=0;edits=0
        pauses.clear()
        since=if(value)SystemClock.elapsedRealtimeNanos() else 0
        if(value)until=now()+900000L
    }
    @Synchronized fun pause(summary:String){
        if(!enabled)return
        if(pauses.size==6)pauses.removeFirst()
        pauses.addLast(summary)
    }
    @Synchronized fun incident(reason:String){
        if(incidents.size==6)incidents.removeFirst()
        incidents.addLast(Date().toString()+" · "+reason)
    }
    @Synchronized fun newLink(){links++}
    @Synchronized fun retry(){retries++}
    @Synchronized fun failure(kind:String){
        failures++
        if(kind=="Timeout")timeouts++
        if(kind=="Busy")busy++
        if(failures==1L || failures%100==0L)incident("DNS · "+kind)
    }
    @Synchronized fun write(config:Boolean){
        if(enabled)if(config)edits++ else saves++
    }
    @Synchronized fun decision(hit:Boolean){
        if(enabled){decisions++;if(hit)hits++}
    }
    @Synchronized fun resetInterval(){last=0}
    @Synchronized fun poll(){
        if(!enabled)return
        val t=now()
        if(last>0){total+=t-last;intervals++}
        last=t
        polls++
    }
    @Synchronized fun query():Long {
        if(!enabled)return 0
        requests++
        return SystemClock.elapsedRealtimeNanos()
    }
    @Synchronized fun sent(start:Long,denied:Boolean){
        if(!enabled || start==0L || start<since)return
        if(denied)blocked++
        val us=(SystemClock.elapsedRealtimeNanos()-start)/1000
        samples[(answered%256).toInt()]=us
        answered++
        micros+=us
    }
    @Synchronized fun report():String=buildString {
        fun uptime(start:Long)=if(start==0L)"Off" else "${(now()-start)/1000} s"
        appendLine("Smart View · "+projection.value)
        appendLine("Wait haptics · $requested requested · $muted view-disabled")
        appendLine("App service · "+uptime(app))
        appendLine("VPN · "+Web.service.value+" · "+uptime(vpn))
        val stamp=Web.state.value.updated
        appendLine("Lists · "+if(stamp>0L)Date(stamp).toString() else "Bundled")
        if(vpn!=0L)appendLine("Link · $transport · last load $loadMs ms")
        appendLine("Since launch · $links link selections · $retries retries")
        appendLine("DNS failures · $failures incl. $timeouts timeouts · $busy busy")
        if(since!=0L){
            if(!enabled)appendLine("Last session · ended")
            appendLine("Usage reads · $polls")
            appendLine("Mean polling interval · "+if(intervals>0)"${total/intervals} ms" else "—")
            appendLine("Room commits · $saves · rule edits $edits")
            appendLine("DNS · $requests received · $blocked blocked")
            appendLine("Decision hits · $hits/$decisions")
            if(answered>0){
                val a=samples.copyOf(minOf(answered,256L).toInt()).sortedArray()
                fun p(q:Int)=a[(q*a.size-1)/100]
                appendLine("DNS P50/95/99 µs · ${p(50)} / ${p(95)} / ${p(99)} (last ${a.size})")
                appendLine(String.format(Locale.US,"Mean DNS reply · %.2f ms",micros/1000.0/answered))
            }
            val mem=Runtime.getRuntime()
            appendLine("Java heap · ${(mem.totalMemory()-mem.freeMemory())/1048576} MiB")
            pauses.forEach { appendLine("Continue · "+it) }
        }
        incidents.forEach { appendLine(it) }
    }.trimEnd()
}
