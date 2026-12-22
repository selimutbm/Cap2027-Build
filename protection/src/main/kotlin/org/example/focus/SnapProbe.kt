package org.example.focus

import android.app.usage.UsageEvents
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import zen.*

internal object SnapProbe {
    @Volatile var current:SnapWindow?=null
    fun observe(name:String) {
        val window=current ?: return
        val now=SystemClock.elapsedRealtime()
        if(now-window.elapsed<SnapWindow.LIMIT)window.observe(name,now)
    }
}

// One retrospective query after the user's return. Never ask for interaction extras.
internal fun Context.snapEvents(session:SnapSession,start:Long,end:Long):List<SnapEvent> {
    val manager=getSystemService(UsageStatsManager::class.java)!!
    val events=if(Build.VERSION.SDK_INT>=35) {
        manager.queryEvents(UsageEventsQuery.Builder(start,end)
            .setPackageNames(SnapWindow.PKG).setEventTypes(1,2,23).build())
    } else manager.queryEvents(start,end)
    val result=mutableListOf<SnapEvent>()
    val event=UsageEvents.Event()
    while(events!=null && events.hasNextEvent() && result.size<=96){
        if(!events.getNextEvent(event))break
        if(event.packageName!=SnapWindow.PKG)continue
        when(event.eventType){
            1,2,23 -> result.add(SnapEvent(event.timeStamp-start,event.eventType,session.alias(event.className)))
        }
    }
    return result
}
