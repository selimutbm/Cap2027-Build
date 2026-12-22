package org.example.focus

import android.app.Application
import android.widget.Toast
import android.content.*
import android.os.*
import android.provider.Settings
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import zen.*
import java.util.UUID

open class ZenApplication: Application() {
    lateinit var coordinator: Coordinator
        private set
    override fun onCreate() {
        super.onCreate()
        Strict.init(this)
        coordinator=Coordinator(this)
    }
}

data class Dashboard(val config:Config=Config(),val access:Access=Access(),val ready:Boolean=false,
    val running:Boolean=false,val status:String="Loading",val totals:RuntimeRow=RuntimeRow(),
    val events:List<LogRow> = emptyList(),val history:History=History(),val cutover:String?=null)

/** Single writer on the main looper. Disk operations run in order, never on a service callback. */
class Coordinator(private val app:Application) {
    private val now get()=SystemClock.elapsedRealtime()
    private val engine=Engine(Settings.Global.getInt(app.contentResolver,Settings.Global.BOOT_COUNT,-1)) {
        UUID.randomUUID().toString()
    }
    val insights=Insights(app)
    private val loaded=java.util.concurrent.CountDownLatch(1)
    @Volatile private var openProjection:Long?=null
    private var currentGate:Gate?=null
    private var importing=false
    fun evidenceUnavailable(){ Metrics.incident("Local insights unavailable") }
    private fun evidence(block:()->Unit){
        try { block() } catch(e:Exception){evidenceUnavailable()}
    }
    private fun complete(outcome:Outcome){
        val g=currentGate?:return
        currentGate=null
        val wall=System.currentTimeMillis()
        val spent=(now-g.start).coerceAtLeast(0)
        writes.trySend { evidence { insights.close(g.id,wall,outcome,spent) } }
    }
    // Historical reads are on Cap's IO worker. Never move a 16-day scan onto the live cursor.
    fun exclusions():ProjectionTimeline {
        check(loaded.await(5,java.util.concurrent.TimeUnit.SECONDS) && ui.value.ready)
        val spans=ui.value.history.projections
        val begin=openProjection
        val end=System.currentTimeMillis()
        return ProjectionTimeline(if(begin!=null && end>begin)spans+ProjectionSpan(begin,end) else spans)
    }
    private val projection=ProjectionObserver(app){ active,time,epoch ->
        if(engine.projectionChanged(active,time,epoch)){
            openProjection=if(active)epoch else null
            checkpoint(true)
        }
    }
    fun refreshProjection()=projection.refresh()
    private val window=PauseWindow(app)
    private val store=Storage(app)
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val writes=Channel<suspend ()->Unit>(Channel.UNLIMITED)
    private val state=MutableStateFlow(Dashboard())
    val ui=state.asStateFlow()
    private val cfg get()=state.value.config
    private var service:WatchService?=null
    private var expiry:Job?=null
    private var loss:Job?=null
    private var foregroundUi=false
    private var failed=false
    private var stopPending=false
    private var shownId:String?=null
    var revision=0L
        private set
    val needsFastChecks get()=engine.onTarget || engine.gate!=null
    val monitoring get()=state.value.running && cfg.active && !foregroundUi && !failed
    val mode get()=cfg.mode
    init {
        scope.launch {
            try {
                val (c,s,logs)=withContext(Dispatchers.IO){ store.load() }
                val h=withContext(Dispatchers.IO){s.history(c)}
                val cutover=withContext(Dispatchers.IO){ store.cutover() }
                engine.restore(h)
                engine.configure(c,now)
                state.value=Dashboard(c,app.access(),true,false,"Off",s.copy(snapshot=""),logs,h,cutover)
                projection.start()
                loaded.countDown()
                writes.trySend { evidence {insights.recover()} }
                if (stopPending) stop()
                else if (service!=null) attached(service!!)
                else if (foregroundUi && c.active) startIfReady()
                for (write in writes) withContext(Dispatchers.IO) { write() }
            } catch (e:Exception) {
                failed=true
                interrupt()
                state.value=state.value.copy(running=false,ready=false,status="Local storage unavailable")
                service?.finishWatching()
            }
        }
    }

    private fun record(kind:String,source:String=cfg.mode.name,ms:Long=-1) {
        if(failed || !state.value.ready) return
        val s=state.value.totals
        val h=engine.snapshot(now)
        val stats=s.copy(
            attempts=s.attempts+if(kind=="attempt") 1 else 0,
            interventions=s.interventions+if(kind=="shown") 1 else 0,
            accepted=s.accepted+if(kind=="allowed") 1 else 0,
            abandoned=s.abandoned+if(kind=="abandoned") 1 else 0)
        val entry=LogRow(time=System.currentTimeMillis(),kind=kind,via=source,latency=ms)
        state.value=state.value.copy(totals=stats,history=h,events=(listOf(entry)+state.value.events).take(120))
        val atRecord=cfg
        writes.trySend { store.record(stats,h,entry,atRecord) }
    }
    private var lastSave=0L
    private fun checkpoint(force:Boolean=false) {
        if(importing || failed || (!engine.dirty && openProjection==null) || !state.value.ready || (!force && now-lastSave<15000))return
        lastSave=now
        val h=engine.snapshot(now)
        val totals=state.value.totals
        state.value=state.value.copy(history=h)
        val atRecord=cfg
        writes.trySend {store.record(totals,h,null,atRecord)}
    }
    fun resumed() {
        projection.refresh()
        foregroundUi=true
        interrupt()
        refresh()
        if(state.value.ready && cfg.active && !state.value.running) startIfReady()
    }
    fun paused(){ interrupt(); foregroundUi=false }
    fun refresh() {
        // Notification state is only useful for the settings screen.
        val a=app.access(if(foregroundUi)null else state.value.access.notifications)
        if (a!=state.value.access) state.value=state.value.copy(access=a)
        if(state.value.running && a.problem(cfg.mode)!=null) stop("Permission or service unavailable")
    }

    fun change(c:Config) {
        if(importing || !state.value.ready || !Strict.allowApp(cfg,c))return
        if(cfg==c && !state.value.running && c.active){startIfReady();return}
        if(cfg.active && !c.active)Strict.end("Apps","stopped by user")
        commitConfig(c)
    }
    fun restoreRules(backup:Backup,selectable:Set<String>):Boolean {
        if(!state.value.ready || state.value.running || Strict.pendingRules!=0 ||
            !backup.canRestoreRules(cfg,Strict.scope!=null,selectable))return false
        val next=Config(backup.rules)
        if(!Strict.allowApp(cfg,next))return false
        commitConfig(next) {
            Toast.makeText(app,"Rules restored · App protection remains off",Toast.LENGTH_LONG).show()
        }
        return true
    }
    fun importHistory(data:Transfer):Boolean{
        val s=ui.value
        if(importing || !canTransfer(s) || data.at>System.currentTimeMillis() ||
            !data.matches(s.config) || s.cutover!=null || s.history.rows.isNotEmpty() ||
            s.history.leases.isNotEmpty() || s.totals.attempts!=0L || openProjection!=null)return false
        val (attempts,shown,accepted,left)=data.totals
        val totals=RuntimeRow(attempts=attempts,interventions=shown,accepted=accepted,abandoned=left,snapshot="")
        val history=History(rows=data.days,projections=ProjectionTimeline(data.spans+s.history.projections).intervals)
        Strict.pendingRules++
        importing=true
        writes.trySend {
            val receipt=runCatching {store.transfer(data,totals,history,s.config)}.getOrNull()
            withContext(Dispatchers.Main.immediate){
                if(receipt!=null){
                    engine.restore(history)
                    state.value=state.value.copy(history=history,totals=totals,cutover=receipt)
                }
                Strict.pendingRules--
                importing=false
                checkpoint(true)
                Toast.makeText(app,if(receipt!=null)"Imported once · protection remains off" else "History unchanged",Toast.LENGTH_LONG).show()
            }
        }
        return true
    }
    private fun commitConfig(c:Config,onSaved:(()->Unit)?=null) {
        val applied=System.currentTimeMillis()
        val old=cfg
        if(old==c)return
        interrupt()
        engine.configure(c,now)
        state.value=state.value.copy(config=c)
        Strict.pendingRules++
        writes.trySend {
            try {
                store.persist(old,c)
                evidence { insights.revision(applied,c) }
                if(onSaved!=null)withContext(Dispatchers.Main.immediate){onSaved()}
            }
            finally { withContext(Dispatchers.Main.immediate){Strict.pendingRules--} }
        }
        record(if(c.active) "rule updated" else "disabled")
        if(!c.active) {
            state.value=state.value.copy(running=false,status=if(c.enabled)"Rule off" else "Off")
            service?.finishWatching()
        } else startIfReady()
    }
    fun stop(reason:String="Stopped") {
        if(reason=="Stopped" && Strict.scope?.apps==true){Strict.explain();return}
        if(!state.value.ready) { stopPending=true; return }
        if(reason!="Stopped")Metrics.incident("App service interrupted")
        Strict.end("Apps",if(reason=="Stopped")"stopped by user" else reason)
        val cause=if(reason=="Stopped")AppStop.USER else AppStop.INTERRUPTED
        val after=cfg.afterStop(cause)
        if(after!=cfg)commitConfig(after)
        else {
            // Permission loss, display failure and start denial are not user edits.
            interrupt()
            service?.finishWatching()
        }
        state.value=state.value.copy(status=reason,running=false)
    }
    private fun startIfReady() {
        refresh()
        if(!cfg.active || failed) return
        val issue=state.value.access.problem(cfg.mode)
        if(issue!=null){state.value=state.value.copy(status=issue); return}
        
        if(service!=null && state.value.running) {attached(service!!);return}
        state.value=state.value.copy(status="Starting")
        runCatching { app.startForegroundService(Intent(app,WatchService::class.java)) }
            .onFailure { stop("Could not start. Open Cap2027 and try again.") }
    }
    fun attached(s:WatchService) {
        service=s
        if(!state.value.ready) return
        refresh()
        if(!cfg.active || state.value.access.problem(cfg.mode)!=null) {
            s.finishWatching();return
        }
        Strict.begin("Apps")
        state.value=state.value.copy(running=true,status="Active")
        record("started")
        armExpiry()
    }
    fun detached(s:WatchService) {
        if(service!==s)return
        service=null
        Strict.end("Apps","service interrupted")
        interrupt()
        if(state.value.running)Metrics.incident("App service lost")
        if(state.value.running) state.value=state.value.copy(running=false,status="Service stopped")
    }
    fun interrupt() {
        complete(Outcome.INTERRUPTED)
        revision++
        loss?.cancel();expiry?.cancel();armed=null
        engine.interrupt(now)
        checkpoint(true)
        window.close()
    }
    fun attachPause(activity:PauseActivity,id:String?):Boolean {
        if(!monitoring || id==null || engine.gate?.id!=id || !app.safeScreen())return false
        loss?.cancel()
        // Keep the existing overlay if Android cannot host its replacement.
        return window.attach(activity)
    }
    fun pauseStopped(activity:PauseActivity){
        if(window.owns(activity))interrupt()
    }
    fun backFromPause(activity:PauseActivity){
        if(window.owns(activity))engine.gate?.let { decide(it,false) }
    }
    fun systemCheck() {
        refresh()
        // WatchService checked the screen before reading. With nothing to tick or
        // interrupt there is no second screen check to perform after that read.
        if(monitoring && !engine.onTarget && engine.gate==null){checkpoint();return}
        if (!monitoring || !app.safeScreen()) {
            if(engine.onTarget || engine.gate!=null) interrupt()
            return
        }
        apply(engine.tick(now))
        checkpoint()
    }
    fun signal(pkg:String?, source:Source, observed:Long, crossed:Boolean=false) {
        if(!monitoring)return
        if(!app.safeScreen()){ interrupt();return }
        if(pkg==null && window.hosted)return
        if(engine.lease?.untilExit==true && crossed)apply(engine.focus(null,source,observed,now))
        if(pkg==null && engine.lease?.untilExit==true){
            engine.pauseUsage(observed.coerceAtMost(now))
            return
        }
        if(pkg==null) {
            loss?.cancel()
            loss=scope.launch {delay(140);if(monitoring) apply(engine.focus(null,source,observed,now))}
            return
        }
        loss?.cancel()
        apply(engine.focus(pkg,source,observed,now))
        if(engine.lease?.id!=armed)armExpiry()
    }
    private var armed:String?=null
    private fun armExpiry(){
        armed=engine.lease?.id
        expiry?.cancel()
        val lease=engine.lease ?: return
        val deadline=lease.until?:return
        expiry=scope.launch {
            delay((deadline-now).coerceAtLeast(1L))
            if(monitoring && app.safeScreen()) apply(engine.tick(now,lease.id))
        }
    }
    private fun apply(result:Result){
        when(result){
            Result.HIDE -> { complete(Outcome.INTERRUPTED); window.close() }
            Result.SHOW -> {
                val g=engine.gate ?: return
                refresh()
                if(!monitoring || !app.safeScreen() || !app.isSelectable(g.target)){ interrupt();return }
                loss?.cancel()
                if(currentGate?.id!=g.id){
                    complete(Outcome.INTERRUPTED)
                    currentGate=g
                    val wall=System.currentTimeMillis()
                    writes.trySend { evidence { insights.open(g,wall) } }
                }
                if(!window.hosted){
                    shownId=null
                    record("attempt",g.source.name)
                } else shownId=g.id
                runCatching {
                    val feedback=WaitFeedback(g)
                    window.show(g.target,g,cfg,state.value.history,
                        feedback={ time,visible,preference ->
                            val allowed=monitoring && loss?.isActive!=true && app.safeScreen() &&
                                engine.stillAvailable(g,time) && app.access(false).problem(mode)==null
                            val send=feedback.take(time,visible,allowed,preference)
                            if(visible && allowed)Metrics.feedback(send)
                            send
                        },
                        accept={ decide(g,true) },leave={ decide(g,false) },
                        drawn={ countShown(g) },handoff={
                            // A queued transfer is only valid for this live foreground gate.
                            if(monitoring && engine.onTarget && engine.gate?.id==g.id &&
                                !window.hosted && app.safeScreen()){
                                runCatching {
                                    app.startActivity(Intent(app,PauseActivity::class.java)
                                        .putExtra("gate",g.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or
                                            Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS))
                                }.onFailure { Metrics.incident("Pause activity unavailable") }
                            }
                        })
                }.onFailure { record("display failed");stop("Could not display the pause") }
            }
            else -> Unit
        }
    }
    private fun countShown(g:Gate) {
        if(engine.gate?.id==g.id && shownId!=g.id){
            shownId=g.id
            record("shown",g.source.name,(now-g.observed).coerceAtLeast(0))
        }
    }
    private fun decide(g:Gate,accept:Boolean) {
        refresh()
        if(!monitoring || !app.safeScreen()){interrupt();return}
        countShown(g)
        if (accept) {
            val decision=engine.accept(g.id,now)
            if(decision!=Result.ACCEPT){apply(decision);return}
            complete(Outcome.GRANTED)
            record("allowed",g.source.name);window.close();armExpiry()
        } else if(!accept && engine.abandon(g.id,now)==Result.ABANDON){
            complete(Outcome.ABANDONED)
            record("abandoned",g.source.name)
            runCatching {
                app.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { stop("Home unavailable") }
            window.close()
        }
    }
    fun report():String {
        val s=state.value
        return buildString {
            appendLine("Cap2027 5.0 Alpha / Android API ${Build.VERSION.SDK_INT} / ${cfg.mode}")
            appendLine("monitoring=${s.running} permissions=${s.access}")
            appendLine("attempts=${s.totals.attempts} shown=${s.totals.interventions} allowed=${s.totals.accepted} abandoned=${s.totals.abandoned}")
            appendLine(Metrics.report())
            appendLine("unix_ms,event,source_or_mode,signal_to_frame_ms")
            s.events.forEach { appendLine("${it.time},${it.kind},${it.via},${it.latency.takeIf { ms -> ms>=0 } ?: ""}") }
        }
    }
}
