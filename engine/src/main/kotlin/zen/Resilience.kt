package zen

import java.time.*
import kotlin.math.abs

/** A change to the civil clock is not elapsed usage. Stay on the projected
 * quota day until the original midnight at most. Schedules use wall time.
 * An ordinary zone change within the same date adopts the new local midnight.
 * There is no trusted time source across a boot. */
data class QuotaAnchor(val boot:Int,val elapsed:Long,val local:ZonedDateTime) {
    fun resolve(currentBoot:Int,now:Long,wall:ZonedDateTime):ZonedDateTime {
        if(boot<0 || boot!=currentBoot || now<elapsed)return wall
        val projected=local.plus(Duration.ofMillis(now-elapsed))
        if(projected.toLocalDate()!=local.toLocalDate())return wall
        val shifted=abs(Duration.between(projected,wall).toMillis())>120000L
        return if(shifted || projected.toLocalDate()!=wall.toLocalDate())projected else wall
    }
}

// Stale editors must never overwrite a newer durable configuration.
fun canPersist(lock:ScopeLock?,saved:Config,expected:Config,next:Config):Boolean =
    saved==expected && lock?.appsReason(saved,next)==null

enum class AppStop { USER, INTERRUPTED }
fun Config.afterStop(cause:AppStop)=if(cause==AppStop.USER)copy(enabled=false) else this
