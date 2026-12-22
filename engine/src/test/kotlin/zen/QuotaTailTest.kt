package zen

import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test
import zen.presentation.accessSeconds
import zen.presentation.budgetFor

class QuotaTailTest {
    private val t=ZonedDateTime.parse("2026-12-21T11:00:00Z")
    private val day=t.toLocalDate()
    private val rule=Rule("ig","Instagram",setOf("ig"),minutes=1,waitSeconds=10,allowSeconds=5)
    private var id=0
    private fun start(left:Long,vararg rules:Rule):Engine = Engine(1,{t}){(++id).toString()}.apply {
        restore(History(listOf(Daily(day,"group/ig",60000-left))))
        configure(Config(rules.toList(),true),0)
        assertEquals(Result.SHOW,focus("ig",Source.USAGE,100,100))
    }
    private fun terminal(e:Engine) {
        val g=e.gate!!
        assertEquals("Daily time limit reached",g.reason)
        assertEquals(g.start,g.ready)
        assertNull(g.allow)
        val b=budgetFor(g,e.config,e.snapshot(),day)!!
        assertEquals(0L,b.left)
        assertEquals("0",b.value)
        assertNull(accessSeconds(g,b))
        assertFalse(WaitFeedback(g).take(g.ready,true,true,true))
        assertEquals(Result.IGNORE,e.accept(g.id,g.ready+10000))
        assertNull(e.lease)
    }
    @Test fun noSecondWaitAtSessionExpiry(){
        // Five seconds of access, then just 80 ms of daily budget remain.
        val e=start(5080,rule)
        val first=e.gate!!
        assertEquals(Result.ACCEPT,e.accept(first.id,first.ready))
        assertEquals(Result.IGNORE,e.tick(first.ready+4999))
        assertEquals(Result.SHOW,e.tick(first.ready+5000))
        terminal(e)
        val row=e.snapshot().rows.single { it.key=="group/ig" }
        assertEquals(59920L,row.millis)
        assertEquals(1,row.opens)
        assertEquals(Result.IGNORE,e.tick(first.ready+15500))
    }
    @Test fun tailsAcrossReloadAndOpenEndedAccess(){
        for(left in listOf(0L,1L,80L,999L,1000L)){
            val e=start(left,rule.copy(allowSeconds=null))
            terminal(e)
            val h=e.snapshot()
            assertEquals(60000-left,h.rows.single().millis)
            assertEquals(0,h.rows.single().opens)
            val again=Engine(1,{t}){"restored"}
            again.restore(h)
            again.configure(e.config,11000)
            again.focus("ig",Source.USAGE,11100,11100)
            terminal(again)
        }
    }
    @Test fun shortBudgetStillUsableAboveThreshold(){
        val e=start(1001,rule)
        val g=e.gate!!
        assertNull(g.reason)
        assertEquals(Result.IGNORE,e.accept(g.id,g.ready-1))
        assertEquals(Result.ACCEPT,e.accept(g.id,g.ready))
        assertEquals(g.ready+1001,e.lease!!.until)
        assertEquals(Result.IGNORE,e.tick(g.ready+1000))
        assertEquals(Result.SHOW,e.tick(g.ready+1001))
        terminal(e)
        assertEquals(60000L,e.snapshot().rows.single { it.key=="group/ig" }.millis)
    }
    @Test fun openEndedSessionKeepsItsLastSecond(){
        val e=start(5000,rule.copy(allowSeconds=null))
        val g=e.gate!!
        e.accept(g.id,g.ready)
        assertEquals(Result.IGNORE,e.tick(g.ready+4100))
        assertNull(e.gate)
        assertEquals(Result.SHOW,e.tick(g.ready+5000))
        terminal(e)
    }
    @Test fun sharedQuotaAndWaitCanComeFromDifferentRules(){
        val other=rule.copy(id="other",minutes=2)
        val shared=rule.copy(apps=setOf("ig","video"),waitSeconds=0)
        for(e in listOf(start(250,shared,other),start(250,other,shared)))terminal(e)
    }
    @Test fun deliberateOneSecondAccessIsNotDailyExhaustion(){
        val e=start(60000,rule.copy(allowSeconds=1))
        val g=e.gate!!
        assertNull(g.reason)
        assertEquals(1,g.allow)
        assertEquals(Result.ACCEPT,e.accept(g.id,g.ready))
        assertEquals(g.ready+1000,e.lease!!.until)
    }
}
