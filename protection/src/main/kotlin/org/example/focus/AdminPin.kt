package org.example.focus

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import zen.*
import zen.AdminAction.*

internal object AdminPin {
    private const val alias="zen.admin.verifier.v1"
    private lateinit var db:SharedPreferences
    private val mutex=Mutex()
    val revision=MutableStateFlow(0)
    val enabled get()=db.contains("verifier")
    private var recovery:Commitment?=null
    private var storageError=false
    private fun anchor(prefix:String)=Anchor(db.getInt(prefix+"Boot",-1),db.getLong(prefix,0),db.getLong(prefix+"Wall",0))
    private fun SharedPreferences.Editor.anchor(prefix:String,a:Anchor)=putInt(prefix+"Boot",a.boot)
        .putLong(prefix,a.elapsed).putLong(prefix+"Wall",a.wall)
    private fun save(e:SharedPreferences.Editor){
        storageError=!e.commit()
        check(!storageError)
    }
    fun init(app:Context){
        db=app.getSharedPreferences("admin-pin-v1",Context.MODE_PRIVATE)
        if(enabled && db.contains("request")){
            val now=Strict.time()
            val c=Commitment(ScopeLock(emptySet()),db.getLong("delay",0),db.getLong("minimum",0),
                anchor("origin"),anchor("request"),true)
            recovery=c.rebase(now,db.getLong("held",0),db.getLong("waited",0))
            checkpoint()
        }
    }
    fun checkpoint(){
        val c=recovery?:return
        val now=Strict.time()
        db.edit().anchor("origin",c.origin).anchor("request",c.request!!)
            .putLong("held",c.origin.age(now)).putLong("waited",c.request!!.age(now)).apply()
    }
    fun remaining()=recovery?.remaining(Strict.time())
    fun waitMs(strict:Boolean=false):Long {
        val k=if(strict)"strict" else "admin"
        val duration=AdminGuard.cooldown(db.getInt(k+"errors",0))
        return (duration-anchor(k+"attempt").age(Strict.time())).coerceAtLeast(0)
    }
    // Reserve each attempt before comparison, including Strict Mode reuse.
    private fun checkCode(strict:Boolean,test:()->Boolean):Boolean {
        val k=if(strict)"strict" else "admin"
        if(waitMs(strict)>0)return false
        save(db.edit().anchor(k+"attempt",Strict.time()).putInt(k+"errors",(db.getInt(k+"errors",0)+1).coerceAtMost(9)))
        if(!test())return false
        save(db.edit().remove(k+"errors"))
        return true
    }
    suspend fun strictVerify(code:String):Boolean=mutex.withLock {
        try { withContext(Dispatchers.IO){checkCode(true){Strict.verify(code)}} }
        catch(e:CancellationException){throw e}
        catch(_:Exception){false}
    }

    // Only the salted, device-bound MAC is stored. The APK signing key is unrelated.
    private fun tag(code:String,salt:ByteArray,create:Boolean):ByteArray {
        val store=KeyStore.getInstance("AndroidKeyStore").apply {load(null)}
        val key=store.getKey(alias,null) as? SecretKey ?: run {
            check(create)
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256,"AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN).build())
                generateKey()
            }
        }
        val derived=Strict.derive(code,salt)
        return try {Mac.getInstance("HmacSHA256").apply {init(key)}.doFinal(derived)}
            finally {derived.fill(0)}
    }
    private fun encode(code:String):String {
        val salt=ByteArray(16).also{SecureRandom().nextBytes(it)}
        return Base64.encodeToString(salt+tag(code,salt,true),Base64.NO_WRAP)
    }
    private fun matches(code:String):Boolean {
        val v=Base64.decode(db.getString("verifier",""),Base64.NO_WRAP)
        return v.size==48 && MessageDigest.isEqual(v.copyOfRange(16,48),tag(code,v.copyOf(16),false))
    }

    // Called from a visible dialog. Never return a reusable removal capability.
    suspend fun submit(ctx:Context,action:AdminAction,old:String,next:String,repeat:String,
                       visible:()->Boolean):String?=mutex.withLock {
        try {
            val strict=Strict.current.value
            val has=enabled
            if(storageError)return@withLock "Storage unavailable. Reopen Cap2027."
            if(action==REUSE && (strict==null || !Strict.pin))return@withLock "Strict PIN unavailable."
            if((action==SET || action==CHANGE) && !AdminGuard.valid(next,repeat))
                return@withLock "Enter the same 6–12 digits twice."
            val verify=action==REUSE || has && action in listOf(REMOVE,CHANGE,CLEAR)
            val verified=verify && withContext(Dispatchers.IO){
                checkCode(action==REUSE) { if(action==REUSE)Strict.verify(old) else matches(old) }
            }
            if(verify && !verified)return@withLock if(waitMs(action==REUSE)>0)"Too many attempts." else "Incorrect PIN."
            if(!AdminGuard.allowed(action,has,strict!=null,verified,remaining()==0L))
                return@withLock "Check Strict Mode or recovery."
            val secret=when(action){
                REUSE,SET,CHANGE -> withContext(Dispatchers.IO){encode(if(action==REUSE)old else next)}
                else -> null
            }
            currentCoroutineContext().ensureActive()
            if(!visible() || Strict.current.value!==strict || enabled!=has)return@withLock "Please retry."
            when(action){
                REMOVE -> if(!FocusAdmin.remove(ctx,verified))return@withLock "Check Device admin apps in Settings."
                RECOVER -> {
                    if(recovery!=null)return@withLock "Recovery already requested."
                    val c=AdminGuard.recovery(Strict.time(),strict)
                    save(db.edit().anchor("origin",c.origin).anchor("request",c.request!!)
                        .putLong("minimum",c.minimum).putLong("delay",c.delay)
                        .putLong("held",c.origin.age(Strict.time())).putLong("waited",0))
                    recovery=c
                }
                else -> {
                    val edit=db.edit().remove("request").remove("requestBoot").remove("requestWall")
                    if(action!=CANCEL)edit.putString("verifier",secret).remove("adminerrors")
                    save(edit)
                    recovery=null
                }
            }
            revision.value++
            null
        } catch(e:CancellationException){throw e}
        catch(_:Exception){"Could not verify or save. Check storage or use recovery."}
    }
}
