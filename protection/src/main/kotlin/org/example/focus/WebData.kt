package org.example.focus

import android.app.job.*
import android.content.*
import android.os.StatFs
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import zen.web.*
import java.io.*
import java.net.URL
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.util.PriorityQueue
import java.util.zip.GZIPInputStream
import javax.net.ssl.HttpsURLConnection

data class WebPrefs(val policy:Policy=Policy(),val requested:Boolean=false,val automatic:Boolean=false,
    val updated:Long=0,val interruption:Long=0)
object Web {
    @Volatile var live:Map<Category,List<Table>>?=null
    val state=MutableStateFlow(WebPrefs())
    val service=MutableStateFlow("Off")
    val update=MutableStateFlow("")
    private lateinit var db:SharedPreferences
    private var ready=false
    @Synchronized fun init(ctx:Context) {
        if(ready)return
        db=ctx.applicationContext.getSharedPreferences("web-v1",Context.MODE_PRIVATE)
        fun strings(k:String)=db.getStringSet(k,emptySet()).orEmpty().toSet()
        state.value=WebPrefs(Policy(strings("categories").map { Category.valueOf(it) }.toSet(),
            strings("custom"),strings("exceptions")),db.getBoolean("on",false),db.getBoolean("auto",false),
            db.getLong("generation",0),db.getLong("interruption",0))
        if(state.value.requested)service.value="Stopped · restart"
        ready=true
    }
    // A system loss never changes categories, lists or exceptions.
    @Synchronized fun interrupted():Boolean {
        return write(state.value.copy(requested=false,interruption=System.currentTimeMillis()))
    }
    @Synchronized fun edit(change:(WebPrefs)->WebPrefs):Boolean {
        val n=change(state.value)
        if(!Strict.allowWeb(state.value,n))return false
        return write(n)
    }
    @Synchronized fun restore(backup:zen.Backup):Boolean {
        val p=state.value
        if(!backup.canRestoreWeb(p.policy,Strict.scope!=null,p.requested || live!=null))return false
        return edit { it.copy(policy=backup.web) }
    }
    private fun write(n:WebPrefs):Boolean {
        val ok=db.edit().putStringSet("categories",n.policy.enabled.map { it.name }.toSet())
            .putStringSet("custom",n.policy.custom).putStringSet("exceptions",n.policy.exceptions)
            .putBoolean("on",n.requested).putBoolean("auto",n.automatic)
            .putLong("generation",n.updated).putLong("interruption",n.interruption).commit()
        if(!ok)return Strict.deny("Could not save web settings. Check free space.")
        state.value=n
        return true
    }
    fun schedule(ctx:Context,on:Boolean) {
        val jobs=ctx.getSystemService(JobScheduler::class.java)
        if(!on)jobs.cancel(4040)
        else if(jobs.getPendingJob(4040)==null) {
            val job=JobInfo.Builder(4040,ComponentName(ctx,RefreshJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setRequiresCharging(true).setPeriodic(7*86400000L).setPersisted(true).build()
            if(jobs.schedule(job)!=JobScheduler.RESULT_SUCCESS){update.value="Scheduling unavailable";return}
        }
        edit{it.copy(automatic=on)}
    }
}

object Feeds {
    private val sources=mapOf("porn" to Category.ADULT,"gambling" to Category.BET,
        "malware" to Category.RISK,"phishing" to Category.RISK,"ads" to Category.ADS,"tracking" to Category.ADS)
    private fun root(ctx:Context)=File(ctx.noBackupFilesDir,"web4").apply { mkdirs() }
    private fun minCount(s:String)=when(s){"porn"->400000;"gambling"->95000;"malware"->1000000;"ads"->100000;"tracking"->60000;else->70000}
    private fun digest(file:File):String {
        val sha=MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val b=ByteArray(65536)
            while(true){val n=input.read(b);if(n<0)break;sha.update(b,0,n)}
        }
        return sha.digest().joinToString(""){"%02x".format(it)}
    }
    private fun map(file:File):Table=file.inputStream().channel.use {
        Table(it.map(FileChannel.MapMode.READ_ONLY,0,it.size()))
    }
    private fun builtin(ctx:Context,name:String):File {
        val dst=File(root(ctx),name)
        val info=ctx.assets.open("feeds.txt").bufferedReader().useLines { lines ->
            lines.first { it.startsWith("$name ") }.split(' ')
        }
        if(dst.length()!=info[2].toLong()){
            val tmp=File(root(ctx),"$name.tmp")
            // AAPT strips the .gz suffix and stores the original stream as a ZIP entry.
            // Also support packaging tools which preserve the gzip asset.
            val stream=try { ctx.assets.open(name) }
                catch(_:FileNotFoundException){ GZIPInputStream(ctx.assets.open("$name.gz")) }
            stream.use { src -> tmp.outputStream().use {src.copyTo(it,65536)} }
            check(tmp.length()==info[2].toLong() && tmp.renameTo(dst))
        }
        return dst
    }
    // Merge the two sorted tables once per generation, without a domain set on heap.
    private fun union(dir:File,a:File,b:File):File {
        val dst=File(dir,"ads-union-"+a.length()+"-"+b.length())
        if(dst.isFile && dst.length()>=maxOf(a.length(),b.length()))return dst
        val tmp=File(dir,"union.tmp")
        a.bufferedReader().use { left -> b.bufferedReader().use { right ->
            tmp.bufferedWriter().use { writer ->
                var x=left.readLine()
                var y=right.readLine()
                while(x!=null || y!=null) {
                    val aLine=x;val bLine=y
                    val line=if(aLine==null)bLine!! else if(bLine==null || aLine<=bLine)aLine else bLine
                    writer.write(line)
                    writer.newLine()
                    if(line==x)x=left.readLine()
                    if(line==y)y=right.readLine()
                }
            }
        }}
        check(tmp.renameTo(dst))
        return dst
    }
    // Publication and mapping use one lock. Never label an old mapping with a new stamp.
    @Synchronized fun snapshot(ctx:Context):Pair<Long,Map<Category,List<Table>>> {
        val t=Metrics.now()
        val tables=load(ctx)
        Metrics.loadMs=Metrics.now()-t
        return Web.state.value.updated to tables
    }
    @Synchronized fun load(ctx:Context):Map<Category,List<Table>> {
        fun read(dir:File?):Map<Category,List<Table>> {
            fun checked(name:String):File {
                if(dir==null)return builtin(ctx,name)
                return File(dir,name).also {check(digest(it)==File(dir,"$name.sha").readText())}
            }
            // Existing 0.4.0 generations contain only the original four tables.
            val bundled=dir==null || (!File(dir,"ads.sha").exists() && !File(dir,"tracking.sha").exists())
            val base=if(bundled)root(ctx) else dir!!
            fun ad(name:String)=if(bundled)builtin(ctx,name) else checked(name)
            val index=union(base,ad("ads"),ad("tracking"))
            return sources.filterValues {it!=Category.ADS}.entries.groupBy({it.value},{map(checked(it.key))}) +
                (Category.ADS to listOf(map(index)))
        }
        val gen=Web.state.value.updated
        if(gen!=0L)try{return read(File(root(ctx),gen.toString()))}catch(_:IOException){}catch(_:IllegalStateException){}
        if(gen!=0L) {
            check(Web.edit { it.copy(updated=0) })
            Web.update.value="Using bundled lists"
        }
        return read(null)
    }
    private val updating=java.util.concurrent.atomic.AtomicBoolean()
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    fun start(ctx:Context)=scope.launch { refresh(ctx.applicationContext) }

    suspend fun refresh(ctx:Context):Boolean=withContext(Dispatchers.IO) {
        if(!updating.compareAndSet(false,true))return@withContext false
        val current=Web.state.value.updated
        val next=maxOf(System.currentTimeMillis(),current+1)
        val dir=File(root(ctx),next.toString())
        try {
            Web.update.value="Updating…"
            check(StatFs(root(ctx).path).availableBytes>350_000_000L)
            check(dir.mkdir())
            for(name in sources.keys){
                ensureActive()
                val conn=URL("https://raw.githubusercontent.com/blocklistproject/Lists/master/alt-version/$name-nl.txt")
                    .openConnection() as HttpsURLConnection
                conn.connectTimeout=15000;conn.readTimeout=20000;conn.instanceFollowRedirects=false
                conn.setRequestProperty("Accept-Encoding","identity")
                try {
                    check(conn.responseCode==200 && conn.contentLengthLong<=120_000_000L)
                    val output=File(dir,name)
                    conn.inputStream.buffered(65536).use { build(it,dir,output,name,conn.contentLengthLong) }
                    val prev=File(File(root(ctx),current.toString()),name)
                    if(prev.exists())check(output.length() in prev.length()/2..prev.length()*2)
                    File(dir,"$name.sha").writeText(digest(output))
                    val candidate=map(output)
                    check(listOf("google.com","example.org","android.com","samsung.com","github.com","cloudflare.com").none {it in candidate})
                } finally {conn.disconnect()}
            }
            ensureActive()
            union(dir,File(dir,"ads"),File(dir,"tracking"))
            synchronized(Feeds) {
                check(Web.edit { it.copy(updated=next) })
                if(current!=0L)File(root(ctx),current.toString()).deleteRecursively()
            }
            Web.update.value="Lists updated"
            true
        } catch(e:Exception) {
            if(Web.state.value.updated!=next)dir.deleteRecursively()
            Web.update.value="Update failed · previous lists kept"
            if(e is CancellationException)throw e
            false
        } finally {updating.set(false)}
    }
    // External sort bounds heap usage even for multi-million-line feeds.
    private suspend fun build(input:InputStream,dir:File,dst:File,name:String,length:Long) {
        val parts=mutableListOf<File>()
        val batch=ArrayList<String>(40000)
        fun flush(){
            if(batch.isEmpty())return
            batch.sort()
            val f=File(dir,"run-"+parts.size)
            f.bufferedWriter().use { w -> batch.forEach { w.write(it);w.newLine() } }
            batch.clear();parts.add(f)
        }
        val row=StringBuilder()
        val block=ByteArray(65536)
        var size=0L
        var rows=0
        var rejected=0
        val pattern=Regex("(?:[a-z0-9][a-z0-9-]{0,62}\\.)+[a-z]{2,63}")
        fun line(){
            val s=row.toString().trim().lowercase()
            row.setLength(0)
            if(s.isEmpty() || s.startsWith("#"))return
            rows++
            if(s.length>253 || !pattern.matches(s)){rejected++;return}
            batch.add(s)
            if(batch.size==40000)flush()
        }
        while(true){
            currentCoroutineContext().ensureActive()
            val n=input.read(block)
            if(n<0)break
            size+=n
            check(size<=120_000_000 && rows<5_000_000)
            for(i in 0 until n){
                val c=block[i].toInt().toChar()
                if(c=='\n')line() else { check(row.length<4096);row.append(c) }
            }
        }
        if(row.isNotEmpty())line()
        check((length<0 || length==size) && rows>=minCount(name) && rejected*20<rows)
        flush()
        val readers=parts.map { it.bufferedReader() }
        var unique=0
        try {
            val heap=PriorityQueue<Pair<String,Int>>(compareBy { it.first })
            fun advance(i:Int){readers[i].readLine()?.let {heap.add(it to i)}}
            readers.indices.forEach { advance(it) }
            dst.bufferedWriter().use { w ->
                var last=""
                while(heap.isNotEmpty()){
                    val (s,i)=heap.remove()
                    if(s!=last){w.write(s);w.newLine();last=s;unique++}
                    advance(i)
                    if(unique%10000==0)currentCoroutineContext().ensureActive()
                }
            }
        } finally {readers.forEach { it.close() };parts.forEach {it.delete()} }
        check(unique>=minCount(name))
    }
}
class RefreshJob:JobService() {
    private var task:Job?=null
    override fun onStartJob(params:JobParameters):Boolean {
        Web.init(this)
        if(!Web.state.value.automatic)return false
        task=CoroutineScope(Dispatchers.Main).launch {
            Feeds.refresh(applicationContext)
            jobFinished(params,false)
        }
        return true
    }
    override fun onStopJob(params:JobParameters):Boolean {task?.cancel();return false}
}
