package zen.web

import com.google.common.net.InternetDomainName
import java.net.IDN
import java.nio.ByteBuffer
import java.util.Locale

enum class Category(val label:String) {
    ADULT("Adult content"), BET("Gambling"), RISK("Malware & phishing"),
    ADS("Ads & Trackers"), SOCIAL("Social media"), CUSTOM("Custom websites")
}

object Domains {
    private val label=Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")
    fun normalize(input:String):String? = runCatching {
        val s=IDN.toASCII(input.trim().removeSuffix("."),IDN.USE_STD3_ASCII_RULES).lowercase(Locale.ROOT)
        require(s.length<=253 && '.' in s && s.split('.').all { label.matches(it) })
        require(s.substringAfterLast('.').any { it in 'a'..'z' })
        require(!InternetDomainName.from(s).isPublicSuffix)
        s
    }.getOrNull()
    private val shared=setOf("google.com","googleapis.com","googleusercontent.com","gstatic.com","microsoft.com",
        "apple.com","github.com","githubusercontent.com","cloudflare.com","cloudfront.net","amazonaws.com",
        "example.com","example.org","example.net","android.com","samsung.com","paypal.com","live.com")
    fun safeFeedMatch(s:String)=s !in shared && normalize(s)==s
}

// A seekable, newline-delimited ASCII table. All reads are absolute and thread-safe.
class Table(private val bytes:ByteBuffer) {
    operator fun contains(name:String):Boolean {
        var low=0
        var high=bytes.limit()
        while(low<high) {
            var start=(low+high) ushr 1
            while(start>low && bytes.get(start-1).toInt()!=10)start--
            var pos=start
            var cmp=0
            while(pos<high && bytes.get(pos).toInt()!=10){
                val i=pos-start
                if(cmp==0)cmp=if(i>=name.length)1 else bytes.get(pos).toInt()-name[i].code
                pos++
            }
            if(cmp==0)cmp=pos-start-name.length
            if(cmp==0)return true
            if(cmp<0)low=pos+1 else high=start
        }
        return false
    }
}

data class Policy(val enabled:Set<Category> = emptySet(),val custom:Set<String> = emptySet(),
    val exceptions:Set<String> = emptySet()) {
    fun denied(name:String,feeds:Map<Category,List<Table>>) = reason(name,feeds)!=null

    fun reason(name:String,feeds:Map<Category,List<Table>>):Category? {
        var host=name.lowercase(Locale.ROOT).removeSuffix(".")
        var match:Category?=null
        while('.' in host) {
            if(host in exceptions)return null
            if(match==null) {
                if(Category.CUSTOM in enabled && host in custom) match=Category.CUSTOM
                else if(Category.SOCIAL in enabled && host in social) match=Category.SOCIAL
                else for(c in enabled){
                    if(feeds[c]?.any { host in it }==true && Domains.safeFeedMatch(host)){
                        match=c
                        break
                    }
                }
                if(match!=null && exceptions.isEmpty())return match
            }
            host=host.substringAfter('.')
        }
        return match
    }
    companion object {
        val social=setOf("facebook.com","fb.com","messenger.com","instagram.com","threads.net","threads.com",
            "snapchat.com","tiktok.com","twitter.com","x.com","t.co","reddit.com","redd.it","linkedin.com",
            "pinterest.com","tumblr.com","bsky.app","mastodon.social","discord.com","discord.gg",
            "youtube.com","youtu.be","twitch.tv","vk.com","weibo.com","quora.com","beReal.com".lowercase(Locale.ROOT))
    }
}

// Only decisions are memoized. Never reuse IPs, DNS packets or their TTL.
class Decisions {
    private var last:Policy?=null
    private var tables:Map<Category,List<Table>>?=null
    private val cache=object:LinkedHashMap<String,Boolean>(128,0.75f,true) {
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,Boolean>?)=size>128
    }
    private var reset=0L
    @Synchronized fun denied(name:String,p:Policy,data:Map<Category,List<Table>>,now:Long,onLookup:((Boolean)->Unit)?=null):Boolean {
        if(p!==last || data!==tables || now>=reset){
            cache.clear()
            last=p
            tables=data
            reset=now+15000
        }
        val cached=cache[name]
        onLookup?.invoke(cached!=null)
        return cached?:p.denied(name,data).also{cache[name]=it}
    }
}
