package zen

import zen.web.*
import java.util.BitSet

enum class Guard { ENGINE, MEMBERS, WAIT, SESSION, QUOTAS, HOURS, VPN, DOMAINS, EXCEPTIONS }
data class ScopeLock(
    val fields:Set<Guard>,val categories:Set<Category> = emptySet(),
    val allRules:Boolean=true,val ids:Set<String> = emptySet()
) {
    val rules get()=fields.any { it in setOf(Guard.MEMBERS,Guard.WAIT,Guard.SESSION,Guard.QUOTAS,Guard.HOURS) }
    val apps get()=Guard.ENGINE in fields || rules
    val web get()=categories.isNotEmpty() || fields.any {it==Guard.VPN || it==Guard.DOMAINS || it==Guard.EXCEPTIONS}
    val protectNames get()=Guard.DOMAINS in fields || Category.CUSTOM in categories
    val protectExceptions get()=Guard.EXCEPTIONS in fields || categories.isNotEmpty() || protectNames

    private fun isProtected(r:Rule)=allRules || r.id in ids
    private fun blocked(config:Config,pkg:String):BitSet {
        val bits=BitSet(10080)
        for(r in config.rules)if(r.enabled && isProtected(r) && pkg in r.apps)bits.or(r.absoluteHours())
        return bits
    }
    private fun looser(a:Int,b:Int)=a>0 && (b==0 || b>a)
    fun appsReason(old:Config,next:Config):String? {
        if(!apps)return null
        if(old.enabled && !next.enabled || old.active && !next.active)return "This would stop app protection."
        if(!rules)return null
        val indexed=next.rules.associateBy { it.id }
        for(r in old.rules){
            if(!allRules && r.id !in ids)continue
            val n=indexed[r.id]?:return "Removing or replacing a rule can reset its limits."
            if(r==n)continue
            if(r.enabled && !n.enabled || !n.apps.containsAll(r.apps))return "This removes a protected app or rule."
            if(Guard.WAIT in fields && r.waitSeconds>n.waitSeconds)return "This shortens the wait."
            if(Guard.SESSION in fields && r.allowSeconds!=null && (n.allowSeconds==null || r.allowSeconds<n.allowSeconds))return "This extends access."
            if(Guard.QUOTAS in fields && (looser(r.opens,n.opens) || looser(r.minutes,n.minutes)))return "This increases a daily limit."
            // A protected limit is useless if its active hours can be reduced.
            val dependsOnHours=Guard.WAIT in fields || Guard.SESSION in fields || Guard.QUOTAS in fields
            if(Guard.HOURS in fields || dependsOnHours || (!r.strict && n.strict)){
                // Only protected groups can supply replacement coverage. Otherwise
                // an unprotected group could later be removed to undo the lock.
                for(pkg in r.apps){
                    val after=blocked(next,pkg)
                    if(Guard.HOURS in fields){
                        val lost=blocked(old,pkg)
                        lost.andNot(after)
                        if(!lost.isEmpty)return "This reduces scheduled blocking."
                    }
                    val normal=r.regularHours()
                    normal.andNot(n.regularHours())
                    // An unlocked schedule could disappear in the next edit.
                    if(Guard.HOURS in fields)normal.andNot(after)
                    if(!normal.isEmpty)return "Some protected times would be lost."
                }
            }
        }
        return null
    }
    fun webReason(old:Policy,next:Policy,requested:Boolean,nextRequested:Boolean=requested):String? {
        if(!web)return null
        if(requested && !nextRequested)return "The VPN switch is protected."
        if(requested && old.enabled.isNotEmpty() && next.enabled.isEmpty())return "This would stop Web protection."
        if(old.enabled.any {it !in next.enabled && (it in categories || it==Category.CUSTOM && protectNames)})
            return "This disables a protected category."
        if(protectNames && !next.custom.containsAll(old.custom))return "This removes a blocked domain."
        if(protectExceptions && !old.exceptions.containsAll(next.exceptions))return "An exception can override a protected block."
        return null
    }
}

data class Anchor(val boot:Int,val elapsed:Long,val wall:Long) {
    fun age(now:Anchor):Long {
        if(boot==now.boot && now.elapsed>=elapsed)return now.elapsed-elapsed
        // Across boot, uptime is a conservative lower bound. Never trust a wall jump alone.
        return now.elapsed.coerceAtLeast(0)
    }
    fun drift(now:Anchor)=boot==now.boot && kotlin.math.abs(now.wall-wall-(now.elapsed-elapsed))>120000L
}
data class Commitment(val scope:ScopeLock,val delay:Long,val minimum:Long,val origin:Anchor,
    val request:Anchor?=null,val recovery:Boolean=false) {
    fun remaining(now:Anchor):Long {
        val hold=(minimum-origin.age(now)).coerceAtLeast(0)
        val wait=if(recovery)maxOf(delay,86400000L) else delay
        return maxOf(hold,wait-(request?.age(now)?:0))
    }
    fun ready(now:Anchor)=request!=null && remaining(now)==0L
    fun rebase(now:Anchor,held:Long,waited:Long):Commitment {
        if(origin.boot==now.boot && now.elapsed>=origin.elapsed)return this
        // Preserve the last recorded progress plus uptime, discount unobserved downtime.
        return copy(origin=now.copy(elapsed= -held,wall=now.wall-now.elapsed-held),
            request=request?.let { now.copy(elapsed= -waited,wall=now.wall-now.elapsed-waited) })
    }
}
