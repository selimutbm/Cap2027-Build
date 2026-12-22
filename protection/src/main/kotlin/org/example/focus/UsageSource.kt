package org.example.focus

import android.app.usage.*
import android.os.Build

/** One platform boundary. Each consumer owns its cursor and its own time window. */
object UsageSource {
    @JvmStatic fun query(manager:UsageStatsManager,begin:Long,end:Long,live:Boolean):UsageEvents? {
        if(live && Build.VERSION.SDK_INT>=35)try {
            return manager.queryEvents(UsageEventsQuery.Builder(begin,end).setEventTypes(
                UsageEvents.Event.ACTIVITY_RESUMED,UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED).build())
        } catch(_:IllegalArgumentException){} catch(_:UnsupportedOperationException){}
        return manager.queryEvents(begin,end)
    }
}
