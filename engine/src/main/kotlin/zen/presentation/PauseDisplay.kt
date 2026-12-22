package zen.presentation

import java.time.LocalDate
import zen.DAILY_TIME_REACHED
import zen.Config
import zen.Gate
import zen.History
import zen.Rule

/** Read-only projection of the snapshot taken when an attempt is recorded. */
data class DailyBudget(val rule:Rule,val left:Long,val total:Long){
    val fraction get()=left.toFloat()/total
    val seconds get()=((left+999)/1000).toInt()
    val value get()=when {
        seconds==0 || seconds%60==0 -> (seconds/60).toString()
        seconds<60 -> seconds.toString()
        else -> "${seconds/60}:"+ (seconds%60).toString().padStart(2,'0')
    }
    val unit get()=if(seconds in 1..59)"sec left" else "min left"
}

fun budgetFor(gate:Gate,config:Config,history:History,day:LocalDate):DailyBudget? {
    val candidates=config.rules.filter { it.id in gate.rules && it.minutes>0 }
    if(candidates.isEmpty())return null
    val used=history.rows.asSequence().filter { it.day==day && it.key.startsWith("group/") }
        .associate { it.key to it.millis }
    val budget=candidates.map { rule ->
        val total=rule.minutes*60000L
        val spent=used["group/"+rule.id]?:0L
        DailyBudget(rule,(total-spent).coerceIn(0L,total),total)
    }.minWithOrNull(compareBy<DailyBudget>{it.left}.thenBy{it.rule.id})
    // Show usable time on a terminal gate. Never round up or overwrite the raw usage.
    return if(gate.reason==DAILY_TIME_REACHED)budget?.copy(left=0L) else budget
}

// The first opening can have no history row yet. Include the intact cap too.
fun accessSeconds(gate:Gate,budget:DailyBudget?):Int? {
    if(gate.reason!=null)return null
    return listOfNotNull(gate.allow,budget?.seconds).minOrNull()?.takeIf { it>0 }
}

fun waitFraction(gate:Gate,now:Long):Float = when {
    now>=gate.ready -> 1f
    now<=gate.start -> 0f
    else -> ((now-gate.start).toDouble()/(gate.ready-gate.start)).toFloat().coerceAtMost(0.99999994f)
}
