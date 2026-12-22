package org.example.focus

import android.app.Application
import android.content.ComponentCallbacks
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.media.MediaRouter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import zen.VideoEvidence

/** Process lifetime, passive callbacks on the main looper. No discovery, capture or device IDs. */
internal class ProjectionObserver(
    private val app:Application,
    private val transition:(Boolean,Long,Long)->Unit
):DisplayManager.DisplayListener,ComponentCallbacks {
    private val displays by lazy { app.getSystemService(DisplayManager::class.java) }
    private val router by lazy { app.getSystemService(MediaRouter::class.java) }
    private val video=MediaRouter.ROUTE_TYPE_LIVE_VIDEO
    private var running=false
    private var since:Long?=null
    private var lastDuration:Long?=null
    private var sessions=0
    private val routes=object:MediaRouter.SimpleCallback(){
        override fun onRouteSelected(r:MediaRouter,type:Int,info:MediaRouter.RouteInfo)=refresh()
        override fun onRouteUnselected(r:MediaRouter,type:Int,info:MediaRouter.RouteInfo)=refresh()
        override fun onRouteChanged(r:MediaRouter,info:MediaRouter.RouteInfo)=refresh()
        override fun onRouteRemoved(r:MediaRouter,info:MediaRouter.RouteInfo)=refresh()
        override fun onRoutePresentationDisplayChanged(r:MediaRouter,info:MediaRouter.RouteInfo)=refresh()
    }
    fun start(){
        if(running)return
        try {
            displays.registerDisplayListener(this,Handler(Looper.getMainLooper()))
            router.addCallback(video,routes,0)
            app.registerComponentCallbacks(this)
            running=true
            refresh()
        }catch(_:RuntimeException){
            running=false
            runCatching { displays.unregisterDisplayListener(this) }
            runCatching { router.removeCallback(routes) }
            Metrics.projection.value="Unavailable · counting"
        }
    }
    override fun onDisplayAdded(id:Int)=refresh()
    override fun onDisplayRemoved(id:Int)=refresh()
    override fun onDisplayChanged(id:Int){ if(id!=Display.DEFAULT_DISPLAY)refresh() }
    override fun onConfigurationChanged(config:Configuration)=refresh()
    override fun onLowMemory()=Unit
    private fun desktop(c:Configuration)=(c.uiMode and Configuration.UI_MODE_TYPE_MASK)==Configuration.UI_MODE_TYPE_DESK
    private fun evidence():Pair<VideoEvidence,Int> {
        val external=displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
        val route=router.getSelectedRoute(video)
        val selected=route!==router.defaultRoute && (route.supportedTypes and video)!=0
        val id=if(selected)route.presentationDisplay?.displayId else null
        val match=external.firstOrNull { it.displayId==id && it.displayId!=Display.DEFAULT_DISPLAY &&
            it.isValid && (it.flags and Display.FLAG_PRIVATE)==0 }
        val description=route.description?.toString().orEmpty()
        val desk=desktop(app.resources.configuration) || description.contains("Samsung DeX",true) ||
            (match!=null && desktop(app.createDisplayContext(match).resources.configuration))
        return VideoEvidence(Build.MANUFACTURER.equals("samsung",true),selected,route.isConnecting,
            route.isEnabled,route.deviceType==MediaRouter.RouteInfo.DEVICE_TYPE_TV,
            description.contains("Smart View",true),match!=null,match?.state==Display.STATE_ON,desk) to external.size
    }
    fun refresh(){
        if(!running)return
        val now=SystemClock.elapsedRealtime()
        val wall=System.currentTimeMillis()
        val sample=runCatching { evidence() }.getOrNull()
        val v=sample?.first
        val exclude=v?.exclude==true
        if(exclude!=(since!=null)){
            if(exclude){since=now;sessions++}
            else {lastDuration=now-since!!;since=null}
            transition(exclude,now,wall)
        }
        Metrics.projection.value=buildString {
            append(v?.decision?:"Unavailable")
            append(if(exclude)" · excluding" else " · counting")
            if(v!=null)append("\nPresentations ${sample?.second} · TV ${v.television} · match ${v.matched} · on ${v.active}")
            append("\nSessions $sessions")
            lastDuration?.let { append(" · last ${it/1000}s") }
        }
    }
}
