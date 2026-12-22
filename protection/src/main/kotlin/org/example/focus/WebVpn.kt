package org.example.focus

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.net.*
import android.os.*
import android.system.OsConstants
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import zen.web.*
import java.io.*
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger

class WebVpn:VpnService() {
    private val cm by lazy { getSystemService(ConnectivityManager::class.java) }
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var tunnel:ParcelFileDescriptor?=null
    private var runner:Job?=null
    @Volatile private var generation=-1L
    @Volatile private var lists:Map<Category,List<Table>> = emptyMap()
    @Volatile private var closed=false
    private var privateDns=false
    private var registered=false
    private val decisions=Decisions()
    private fun denied(name:String)=decisions.denied(name,Web.state.value.policy,lists,Metrics.now(),if(Metrics.enabled)Metrics::decision else null)
    private var lastOk=0L
    private var expiry:Job?=null
    private fun status(s:String) {
        if(!closed)Web.service.value=s
    }
    private val path=NetworkPath<Network>()
    private class Link(val route:NetworkPath.Route<Network>){
        val changed=CompletableDeferred<Unit>()
        val selectedAt=Metrics.now()
    }
    private val links=MutableStateFlow(Link(path.route))
    private var transport="None"
    private var captive=false
    private var validated=false
    private var conflict=false
    private var restricted=false
    private var state="Tunnel open · waiting for DNS"
    private fun render(){
        Metrics.transport=transport
        status(when {
            tunnel==null -> "Starting…"
            conflict -> "VPN conflict · check settings"
            restricted -> "Network restricted"
            path.selected==null -> "No network"
            captive -> "Network sign-in required"
            path.route.network==null -> "Waiting for network"
            state.startsWith("DNS error") -> state
            privateDns -> "Private DNS · check coverage"
            !validated -> "Network not validated"
            else -> state
        })
    }
    private fun publish(){
        if(closed)return
        val old=links.value
        if(old.route!=path.route){
            val next=Link(path.route)
            links.value=next
            old.changed.complete(Unit)
            expiry?.cancel()
            expiry=null
            state="Tunnel open · waiting for DNS"
            if(old.route.network!=null && path.selected==null)Metrics.incident("Network lost")
        }
        render()
    }
    // A default callback may describe our own VPN even when the VPN UID is
    // excluded. Use it as a wake-up only. Observe physical candidates passively
    // so a handover under a stable VPN also wakes us. Do not request a radio.
    private val main=Handler(Looper.getMainLooper())
    private var pending=false
    private var observingPhysical=false
    private val suspended=mutableSetOf<Network>()
    private fun scheduleLink(){
        if(closed || pending)return
        pending=true
        main.post {
            pending=false
            if(!closed)refreshLink()
        }
    }
    private fun refreshLink(attempt:Int=0){
        if(closed)return
        val n=cm.activeNetwork
        val c=n?.let { cm.getNetworkCapabilities(it) }
        val l=n?.let { cm.getLinkProperties(it) }
        val vpn=c?.hasTransport(NetworkCapabilities.TRANSPORT_VPN)==true
        if(n==null || c==null || l==null || vpn || n!=cm.activeNetwork){
            path.selected?.let { path.lost(it) }
            restricted=false;conflict=vpn;transport=if(vpn)"VPN" else "None"
            publish()
            if(attempt<2 && n!=null)main.postDelayed({refreshLink(attempt+1)},if(attempt==0)120L else 500L)
            return
        }
        if(n!=path.selected)Metrics.newLink()
        path.available(n)
        restricted=n in suspended
        path.blocked(n,restricted)
        conflict=false
        privateDns=l.privateDnsServerName!=null
        captive=c.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
        validated=c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        transport=when {
            c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile"
            c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Other"
        }
        path.capabilities(n,c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
        path.properties(n,Triple(l.dnsServers.toList(),l.privateDnsServerName,l.isPrivateDnsActive))
        publish()
    }
    private open inner class LinkCallback:ConnectivityManager.NetworkCallback(){
        override fun onAvailable(n:Network)=scheduleLink()
        override fun onLost(n:Network){suspended.remove(n);scheduleLink()}
        override fun onLinkPropertiesChanged(n:Network,l:LinkProperties)=scheduleLink()
        override fun onCapabilitiesChanged(n:Network,c:NetworkCapabilities)=scheduleLink()
    }
    private val callback=LinkCallback()
    private val physical=object:LinkCallback(){
        override fun onBlockedStatusChanged(n:Network,blocked:Boolean){
            if(blocked)suspended.add(n) else suspended.remove(n)
            scheduleLink()
        }
    }
    private fun unsubscribe(){
        main.removeCallbacksAndMessages(null)
        if(registered)runCatching {cm.unregisterNetworkCallback(callback)}.onSuccess { registered=false }
        if(observingPhysical)runCatching {cm.unregisterNetworkCallback(physical)}.onSuccess { observingPhysical=false }
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(closed){stopSelf(startId);return START_NOT_STICKY}
        Web.init(this)
        if(intent?.action=="web.stop" && Web.state.value.requested && Strict.scope?.web==true){
            Strict.explain()
            if(runner!=null)return START_STICKY
        }
        if(!Web.state.value.requested || (intent?.action=="web.stop" && Strict.scope?.web!=true)){
            stopWeb("Off",false)
            return START_NOT_STICKY
        }
        try {
            val nm=getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("dns","Web protection",NotificationManager.IMPORTANCE_LOW))
            val stop=PendingIntent.getService(this,42,Intent(this,WebVpn::class.java).setAction("web.stop"),PendingIntent.FLAG_IMMUTABLE)
            val open=PendingIntent.getActivity(this,42,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
            val note=Notification.Builder(this,"dns").setContentTitle("Cap2027 · Web protection")
                .setContentText("Local DNS tunnel").setSmallIcon(R.drawable.ic_status).setContentIntent(open)
                .setOngoing(true).addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?,"Stop",stop).build()).build()
            if(Build.VERSION.SDK_INT>=34)startForeground(54027,note,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(54027,note)
            if(runner!=null)return START_STICKY
            check(prepare(this)==null)
            status("Starting…")
            cm.registerDefaultNetworkCallback(callback,main)
            registered=true
            val request=NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build()
            cm.registerNetworkCallback(request,physical,main)
            observingPhysical=true
            runner=scope.launch {
                try {
                    val (stamp0,loaded)=withContext(Dispatchers.IO){Feeds.snapshot(applicationContext)}
                    lists=loaded;generation=stamp0
                    // Only the synthetic resolver is routed. The VPN process uses the native default
                    // network for raw DNS and feed HTTPS, never the TUN it is serving.
                    val fd=Builder().setSession("Cap2027 DNS").setMtu(Dns.MTU)
                        .addAddress("10.111.42.1",32).addDnsServer("10.111.42.2")
                        .addRoute("10.111.42.2",32).allowFamily(OsConstants.AF_INET6)
                        .addDisallowedApplication(packageName).setBlocking(true).establish()?:error("No VPN grant")
                    Strict.begin("VPN")
                    tunnel=fd
                    Web.live=lists
                    Metrics.vpn=Metrics.now()
                    refreshLink()
                    launch {
                        Web.state.map { it.updated }.distinctUntilChanged().collect { stamp ->
                            if(stamp!=generation){
                                try {
                                    val (version,fresh)=withContext(Dispatchers.IO){Feeds.snapshot(applicationContext)}
                                    lists=fresh;Web.live=fresh;generation=version
                                } catch(e:CancellationException){throw e}
                                catch(_:Exception){
                                    Metrics.incident("Reload failed")
                                    Web.update.value="Reload failed · previous lists kept"
                                }
                            }
                        }
                    }
                    withContext(Dispatchers.IO){readLoop(fd)}
                    if(!closed)stopWeb("Tunnel interrupted",true)
                } catch(e:CancellationException){throw e}
                catch(_:Exception){if(!closed)stopWeb("DNS stopped · retry",true)}
            }
        } catch(_:Exception){stopWeb("VPN unavailable",true);return START_NOT_STICKY}
        return START_STICKY
    }

    private fun readLoop(fd:ParcelFileDescriptor) {
        val input=FileInputStream(fd.fileDescriptor)
        val output=FileOutputStream(fd.fileDescriptor)
        val buffer=ByteArray(Dns.MTU)
        val active=AtomicInteger()
        val direct=Executor { it.run() }
        fun send(data:ByteArray,start:Long,blocked:Boolean=false){
            if(closed)return
            try {synchronized(output){if(!closed){output.write(data);if(start!=0L)Metrics.sent(start,blocked)}}}
            catch(_:IOException){scope.launch { if(!closed)stopWeb("Tunnel interrupted",true) }}
        }
        while(!closed){
            val length=input.read(buffer)
            if(length<0)return
            val q=Dns.parse(buffer,length)?:continue
            SnapProbe.observe(q.name)
            val link=links.value
            val start=if(Metrics.enabled)Metrics.query() else 0L
            if(denied(q.name)){
                send(q.errorPacket(3),start,true)
                continue
            }
            if(active.get()>=64){
                Metrics.failure("Busy")
                send(q.errorPacket(2),start)
                continue
            }
            if(link.route.network==null && Handover.remaining(link.route.epoch,link.selectedAt,Metrics.now())==0L){
                Metrics.failure("Offline")
                send(q.errorPacket(2),start)
                continue
            }
            active.incrementAndGet()
            scope.launch(Dispatchers.IO){
                var current=link
                try {
                    // A change wakes only requests bound to the obsolete route. One retry,
                    // under the original deadline, never a periodic connectivity probe.
                    var handled=false
                    val raw=withTimeoutOrNull(6000) {
                        if(current.route.network==null){
                            val left=Handover.remaining(current.route.epoch,current.selectedAt,Metrics.now())
                            val ready=withTimeoutOrNull(left){links.first { it.route.network!=null }}
                            if(ready==null){
                                Metrics.failure("Offline")
                                send(q.errorPacket(2),start)
                                handled=true
                                return@withTimeoutOrNull null
                            }
                            current=ready
                            if(denied(q.name)){send(q.errorPacket(3),start,true);handled=true;return@withTimeoutOrNull null}
                        }
                        val first=resolve(current,q,direct)
                        // DnsResolver can report a lost upstream before ConnectivityManager.
                        // Only retry on a different route, never on a valid DNS response.
                        if(first.isEmpty() && current===links.value){
                            withTimeoutOrNull(Handover.ERROR_MS){current.changed.await()}
                        }
                        if(current===links.value)first else {
                            delay(120)
                            current=links.first { it.route.network!=null }
                            if(denied(q.name)){send(q.errorPacket(3),start,true);handled=true;return@withTimeoutOrNull null}
                            Metrics.retry()
                            resolve(current,q,direct)
                        }
                    }
                    if(closed || handled)return@launch
                    if(current!==links.value || raw==null || raw.size<12){
                        Metrics.failure(when {
                            current!==links.value -> "Transition"
                            raw==null -> "Timeout"
                            else -> "Resolver"
                        })
                        send(q.errorPacket(2),start)
                        health(current,false)
                    }else{
                        var blocked=denied(q.name)
                        val reply=if(blocked)q.errorPacket(3)
                            else q.answer(raw){ val hit=denied(it);if(hit)blocked=true;hit }
                        if(current!==links.value){
                            Metrics.failure("Transition")
                            send(q.errorPacket(2),start)
                        }else{
                            val rcode=reply[31].toInt() and 15
                            val ok=rcode==0 || rcode==3
                            if(!ok)Metrics.failure("Response")
                            send(reply,start,blocked)
                            health(current,ok)
                        }
                    }
                } catch(e:CancellationException){throw e}
                catch(_:Exception){Metrics.failure("Resolver");send(q.errorPacket(2),start);health(current,false)}
                finally {active.decrementAndGet()}
            }
        }
    }
    private suspend fun resolve(link:Link,q:Dns,direct:Executor):ByteArray {
        val n=link.route.network?:return ByteArray(0)
        if(links.value!==link)return ByteArray(0)
        val signal=CancellationSignal()
        try {
            val response=CompletableDeferred<ByteArray>()
            DnsResolver.getInstance().rawQuery(n,q.query,DnsResolver.FLAG_NO_CACHE_LOOKUP or
                DnsResolver.FLAG_NO_CACHE_STORE,direct,signal,object:DnsResolver.Callback<ByteArray>{
                    override fun onAnswer(answer:ByteArray,rcode:Int){response.complete(answer)}
                    override fun onError(error:DnsResolver.DnsException){response.complete(ByteArray(0))}
                })
            return kotlinx.coroutines.selects.select {
                link.changed.onAwait { ByteArray(0) }
                response.onAwait { it }
            }
        } catch(e:CancellationException){throw e}
        catch(_:Exception){return ByteArray(0)}
        finally {signal.cancel()}
    }
    private fun health(link:Link,ok:Boolean) {
        scope.launch {
            if(link!==links.value || closed)return@launch
            if(!ok){
                expiry?.cancel()
                expiry=null
                state="DNS error · check network"
                render()
            } else {
                lastOk=Metrics.now()
                if(expiry?.isActive!=true) {
                    state="DNS traffic observed"
                    render()
                    expiry=scope.launch {
                        do {
                            val remaining=90000L-(Metrics.now()-lastOk)
                            if(remaining<=0)break
                            delay(remaining)
                        } while(isActive)
                        state="Tunnel open · waiting for DNS"
                        render()
                    }
                }
            }
        }
    }
    override fun onRevoke(){scope.launch {stopWeb("VPN permission lost",true)}}
    private fun stopWeb(message:String,unexpected:Boolean) {
        if(closed)return
        closed=true
        Strict.end("VPN",if(unexpected)message else "stopped by user")
        if(unexpected)Metrics.incident(message)
        Web.live=null;Metrics.vpn=0L
        if(unexpected)Web.interrupted()
        else if(Web.state.value.requested)Web.edit { it.copy(requested=false) }
        // The system can keep a bound VPN service alive after stopService.
        runner?.cancel()
        unsubscribe()
        scope.cancel()
        Metrics.transport="None"
        runCatching {tunnel?.close()}
        Web.service.value=message
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    override fun onDestroy(){
        if(!closed){
            closed=true
            Web.live=null;Metrics.vpn=0L
            if(Web.state.value.requested){
                Strict.end("VPN","service interrupted")
                Metrics.incident("VPN service lost")
                Web.edit {it.copy(interruption=System.currentTimeMillis())}
                Web.service.value="Interrupted · restart"
            } else Web.service.value="Off"
        }
        unsubscribe()
        runCatching {tunnel?.close()}
        scope.cancel()
        Metrics.transport="None"
        super.onDestroy()
    }
}
