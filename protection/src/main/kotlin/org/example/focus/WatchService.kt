package org.example.focus

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.*
import kotlinx.coroutines.*
import zen.*

class WatchService: Service() {
    private val coordinator get()=(application as ZenApplication).coordinator
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var loop:Job?=null
    private val screen=object:BroadcastReceiver() {
        override fun onReceive(c:Context,intent:Intent) {
            coordinator.refreshProjection()
            if(intent.action==Intent.ACTION_TIMEZONE_CHANGED || intent.action==Intent.ACTION_TIME_CHANGED) {
                Strict.checkTime()
                coordinator.systemCheck()
            } else coordinator.interrupt()
            if(intent.action==Intent.ACTION_SCREEN_OFF)Strict.checkTime()
            startLoop()
        }
    }
    override fun onCreate() {
        super.onCreate()
        val filter=IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF);addAction(Intent.ACTION_SCREEN_ON);addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED);addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if(Build.VERSION.SDK_INT>=33) registerReceiver(screen,filter,RECEIVER_NOT_EXPORTED)
        else registerReceiver(screen,filter)
    }

    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(intent?.action=="stop") {
            if(Strict.scope?.apps==true){Strict.explain();return START_STICKY}
            coordinator.stop()
            finishWatching()
            return START_NOT_STICKY
        }
        val nm=getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("watch","Active restriction",NotificationManager.IMPORTANCE_LOW))
        val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
        val stop=PendingIntent.getService(this,1,Intent(this,WatchService::class.java).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)
        val note=Notification.Builder(this,"watch").setSmallIcon(R.drawable.ic_status)
            .setContentTitle("Cap2027 is active").setContentText("Usage monitoring • On-device only")
            .setOngoing(true).setContentIntent(open)
            .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?,"Stop",stop).build()).build()
        try {
            if(Build.VERSION.SDK_INT>=34) startForeground(52027,note,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(52027,note)
        } catch (_:Exception) {
            coordinator.stop("Android refused the service")
            stopSelf();return START_NOT_STICKY
        }
        // Android can redeliver a null intent after a process death. The
        // coordinator restores only an enabled rule with both required grants.
        if(Metrics.app==0L)Metrics.app=Metrics.now()
        coordinator.attached(this)
        startLoop()
        return START_STICKY
    }
    private fun startLoop() {
        loop?.cancel()
        Metrics.resetInterval()
        if (!getSystemService(PowerManager::class.java).isInteractive) return
        loop=scope.launch {
            var revision=-1L
            var reader:UsageReader?=null
            var recent=0L
            var asleep=false
            while(isActive) {
                val safe=safeScreen()
                if(!safe && !asleep) coordinator.interrupt()
                asleep=!safe
                if (!safe || !coordinator.monitoring) coordinator.refresh()
                val period=Sampling.delayMs(coordinator.mode,safe && coordinator.monitoring,
                    coordinator.needsFastChecks,SystemClock.elapsedRealtime()<recent)
                if(period==null) {
                    if(reader!=null)Metrics.resetInterval()
                    reader=null
                    delay(if(coordinator.needsFastChecks) 220 else 950)
                    continue
                }
                if(revision!=coordinator.revision || reader==null) {
                    revision=coordinator.revision
                    reader=UsageReader(this@WatchService)
                }
                val current=reader
                try {
                    if(Metrics.enabled)Metrics.poll()
                    val change=withContext(Dispatchers.IO) { current.read() }
                    if(change!=null && coordinator.revision==revision) {
                        recent=SystemClock.elapsedRealtime()+2400
                        coordinator.signal(change.pkg,Source.USAGE,change.at,change.crossed)
                    }
                } catch(e:CancellationException) {throw e}
                catch(_:Exception){coordinator.stop("Usage access unavailable");return@launch}
                coordinator.systemCheck()
                delay(period)
            }
        }
    }
    fun finishWatching() {
        loop?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    override fun onDestroy() {
        Metrics.app=0L
        scope.cancel()
        unregisterReceiver(screen)
        coordinator.detached(this)
        super.onDestroy()
    }
    override fun onBind(intent:Intent?) = null
}
