package zen.web

/** One writer (Android's default callback). An epoch also distinguishes A -> B -> A. */
class NetworkPath<N:Any> {
    data class Route<N>(val network:N?,val epoch:Long)
    var selected:N?=null
        private set
    var route=Route<N>(null,0)
        private set
    private var usable=false
    private var suspended=false
    private var dns:Any?=null

    fun available(n:N) {
        if(selected==n)return
        selected=n
        usable=false
        suspended=false
        dns=null
        update()
    }
    fun lost(n:N) {
        if(n!=selected)return
        selected=null
        dns=null
        usable=false
        update()
    }
    fun capabilities(n:N,internet:Boolean){
        if(n!=selected)return
        usable=internet
        update()
    }
    fun blocked(n:N,value:Boolean){
        if(n!=selected)return
        suspended=value
        update()
    }
    fun properties(n:N,fingerprint:Any){
        if(n!=selected || dns==fingerprint)return
        dns=fingerprint
        update(true)
    }
    private fun update(changed:Boolean=false){
        val next=selected?.takeIf{usable && !suspended && dns!=null}
        if(next!=route.network || (next!=null && changed))route=Route(next,route.epoch+1)
    }
}

/** One shared deadline per loss, not an extra delay per packet when already offline. */
object Handover {
    const val LOSS_MS=450L
    const val ERROR_MS=150L
    fun remaining(epoch:Long,selectedAt:Long,now:Long):Long {
        if(epoch==0L || now<selectedAt)return 0L
        return (LOSS_MS-(now-selectedAt)).coerceAtLeast(0L)
    }
}
