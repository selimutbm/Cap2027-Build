package org.example.focus

import android.content.*
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import android.widget.Toast
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Date
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.flow.MutableStateFlow
import zen.*
import zen.web.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

object Strict {
    private lateinit var db:SharedPreferences
    private lateinit var app:Context
    private var boot=-1
    val current=MutableStateFlow<Commitment?>(null)
    val notice=MutableStateFlow("")
    val log=MutableStateFlow<List<String>>(emptyList())
    val scope get()=current.value?.scope
    val pin get()=db.contains("pin")
    fun time()=Anchor(boot,SystemClock.elapsedRealtime(),System.currentTimeMillis())
    private fun read(key:String)=Anchor(db.getInt("boot",-1),db.getLong(key,0),db.getLong(key+"Wall",0))
    private fun names(key:String)=db.getStringSet(key,emptySet()).orEmpty().toSet()
    fun init(ctx:Context){
        app=ctx.applicationContext
        db=app.getSharedPreferences("commitment-v1",Context.MODE_PRIVATE)
        boot=Settings.Global.getInt(app.contentResolver,Settings.Global.BOOT_COUNT,-1)
        AdminPin.init(app)
        log.value=db.getString("log","").orEmpty().lines().filter {it.isNotBlank()}
        if(db.getBoolean("strict",false)){
            val profile=ScopeLock(names("fields").map{Guard.valueOf(it)}.toSet(),
                names("categories").map{Category.valueOf(it)}.toSet(),db.getBoolean("all",true),names("ids"))
            val c=Commitment(profile,db.getLong("delay",60000),db.getLong("minimum",0),read("start"),
                if(db.getBoolean("pending",false))read("request") else null,db.getBoolean("recovery",false))
            val now=time()
            val next=c.rebase(now,db.getLong("held",0),db.getLong("waited",0))
            current.value=next
            if(next!=c){
                save(next)
                event("Restart · timing resumed conservatively")
            }
        }
        for(k in listOf("Apps","VPN"))if(db.getBoolean(k,false))end(k,"previous process ended · time unknown")
        checkTime()
    }
    private fun save(c:Commitment,secret:String?=null):Boolean{
        val n=time()
        val e=db.edit().putBoolean("strict",true).putInt("boot",boot)
            .putLong("start",c.origin.elapsed).putLong("startWall",c.origin.wall)
            .putLong("request",c.request?.elapsed?:0L).putLong("requestWall",c.request?.wall?:0L)
            .putBoolean("pending",c.request!=null).putBoolean("recovery",c.recovery)
            .putLong("minimum",c.minimum).putLong("delay",c.delay)
            .putLong("held",c.origin.age(n)).putLong("waited",c.request?.age(n)?:0)
            .putBoolean("all",c.scope.allRules).putStringSet("ids",c.scope.ids)
            .putStringSet("categories",c.scope.categories.map{it.name}.toSet())
            .putStringSet("fields",c.scope.fields.map{it.name}.toSet())
        if(secret!=null)if(secret.isEmpty())e.remove("pin") else e.putString("pin",secret)
        if(!e.commit())return deny("Could not save. Check free space.")
        current.value=c
        return true
    }
    // Main-thread barrier between the ordered DataStore writer and lock creation.
    var pendingRules by androidx.compose.runtime.mutableIntStateOf(0)
    fun activate(c:Commitment,secret:String):Boolean {
        if(pendingRules!=0)return deny("Rules are still saving. Please retry.")
        if(current.value!=null || !save(c,secret))return false
        event("Strict Mode enabled")
        return true
    }
    fun request(recover:Boolean){
        val c=current.value?:return
        if(c.request==null && save(c.copy(request=time(),recovery=recover)))event(if(recover)"Recovery requested" else "Unlock requested")
    }
    fun cancel(){
        val c=current.value?:return
        if(save(c.copy(request=null,recovery=false)))event("Request cancelled")
    }
    fun finish(expected:Commitment,verified:Boolean):Boolean {
        if(current.value!==expected || !expected.ready(time()) || (pin && !expected.recovery && !verified))return false
        if(!db.edit().putBoolean("strict",false).remove("pin").remove("ids").remove("fields")
            .remove("categories").putBoolean("pending",false).commit())return deny("Could not save. Check free space.")
        current.value=null
        event("Strict Mode released")
        return true
    }
    internal fun derive(code:String,salt:ByteArray):ByteArray {
        val spec=PBEKeySpec(code.toCharArray(),salt,150000,256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
    fun hash(code:String):String {
        if(code.isEmpty())return ""
        val salt=ByteArray(16).also {SecureRandom().nextBytes(it)}
        return Base64.encodeToString(salt+derive(code,salt),Base64.NO_WRAP)
    }
    fun verify(code:String):Boolean {
        val v=Base64.decode(db.getString("pin",""),Base64.NO_WRAP)
        return v.size==48 && MessageDigest.isEqual(v.copyOfRange(16,48),derive(code,v.copyOf(16)))
    }
    fun deny(reason:String):Boolean {notice.value=reason;return false}
    fun allowApp(old:Config,next:Config):Boolean=scope?.appsReason(old,next)?.let {deny(it)}?:true
    fun allowWeb(old:WebPrefs,next:WebPrefs):Boolean {
        if(old.policy==next.policy && old.requested==next.requested)return true
        return scope?.webReason(old.policy,next.policy,old.requested,next.requested)?.let {deny(it)}?:true
    }
    fun explain(){Toast.makeText(app,"Protected · open Strict Mode to request changes",Toast.LENGTH_LONG).show()}
    fun event(reason:String){
        val rows=(listOf(Date().toString()+" · "+reason)+log.value).take(16)
        log.value=rows
        db.edit().putString("log",rows.joinToString("\n")).apply()
    }
    fun begin(key:String){
        if(!db.getBoolean(key,false))db.edit().putBoolean(key,true).apply()
    }
    fun end(key:String,reason:String) {
        if(db.getBoolean(key,false)){
            db.edit().putBoolean(key,false).apply()
            event("$key · $reason")
        }
    }
    fun checkTime(){
        AdminPin.checkpoint()
        val c=current.value?:return
        val now=time()
        val zone=java.util.TimeZone.getDefault().id
        if(db.getString("zone",zone)!=zone)event("Time zone changed")
        val shift=c.origin.drift(now)
        if(shift && !db.getBoolean("shift",false))event("Clock changed · elapsed time retained")
        db.edit().putBoolean("shift",shift).putString("zone",zone)
            .putLong("held",c.origin.age(now)).putLong("waited",c.request?.age(now)?:0).apply()
    }
}
