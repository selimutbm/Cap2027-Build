package org.example.focus

import android.app.usage.*
import android.content.*
import android.os.*
import zen.*

data class Observation(val pkg:String?,val at:Long,val crossed:Boolean=false)
class UsageReader(ctx:Context) {
    private val own=ctx.packageName
    private val ime=android.provider.Settings.Secure.getString(ctx.contentResolver,
        android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')
    private val manager=ctx.getSystemService(UsageStatsManager::class.java)
    private var cursor=UsageCursor()
    private var from=System.currentTimeMillis()-2300
    private var mono=SystemClock.elapsedRealtime()-2300

    // Worker thread only. Return the final transition of a batch, never replay the entire timeline.
    fun read():Observation? {
        val end=System.currentTimeMillis()
        val now=SystemClock.elapsedRealtime()
        if (kotlin.math.abs((end-from)-(now-mono))>1500) {
            cursor=UsageCursor()
            from=end; mono=now
            return Observation(null,now)
        }
        val begin=maxOf(from-3000,end-6000)
        val events=UsageSource.query(manager,begin,end+1,true) ?: return null
        val event=UsageEvents.Event()
        var last:Observation?=null
        var latestApp:String?=null
        var crossed=false
        while(events.hasNextEvent()) {
            events.getNextEvent(event)
            val resumed=event.eventType==UsageEvents.Event.ACTIVITY_RESUMED
            if (!resumed && event.eventType!=UsageEvents.Event.ACTIVITY_PAUSED &&
                event.eventType!=UsageEvents.Event.ACTIVITY_STOPPED) continue
            val pkg=event.packageName ?: continue
            val cls=event.className.orEmpty()
            if(pkg==own && cls==PauseActivity::class.java.name)continue
            val transient=pkg==ime || pkg=="android" || pkg=="com.android.systemui" ||
                pkg=="com.android.permissioncontroller" || pkg=="com.google.android.permissioncontroller"
            if(cursor.update(event.timeStamp,pkg,cls,resumed)){
                if(resumed && !transient){
                    if(latestApp!=null && latestApp!=pkg)crossed=true
                    latestApp=pkg
                }
                last=Observation(if(resumed && !transient)pkg else null,now-(end-event.timeStamp).coerceAtLeast(0),crossed)
            }
        }
        from=end; mono=now
        return last
    }
}
