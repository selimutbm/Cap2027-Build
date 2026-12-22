package zen

import org.junit.Assert.*
import org.junit.Test
import java.time.ZonedDateTime

class HapticTest {
    private var time=ZonedDateTime.parse("2026-12-20T14:59:55Z")
    private val e=Engine(1,{time}){"id"}
    private fun waitGate(periods:List<BlockPeriod> = emptyList()):Gate {
        e.configure(Config(listOf(Rule("r","R",setOf("a"),schedules=periods)),true),0)
        e.focus("a",Source.USAGE,0,0)
        return e.gate!!
    }
    @Test fun deadlineOnceAcrossViewsNoGrant(){
        val g=waitGate()
        val pulse=WaitFeedback(g)
        assertFalse(pulse.take(9999,true,true,true))
        time=time.plusSeconds(10)
        assertTrue(pulse.take(10000,true,e.stillAvailable(g,10000),true))
        assertFalse(pulse.take(10000,true,true,true))
        assertFalse(pulse.take(11000,true,true,true))
        assertNull(e.lease)
        assertEquals(g,e.gate)
    }
    @Test fun mutedHiddenAndZeroDoNotReplay(){
        val g=waitGate()
        for(i in 0..2){
            val p=WaitFeedback(g)
            assertFalse(p.take(10000,i!=0,i!=1,i!=2))
            assertFalse(p.take(10001,true,true,true))
        }
        assertFalse(WaitFeedback(g.copy(ready=0)).take(0,true,true,true))
        assertFalse(WaitFeedback(g.copy(reason="Denied")).take(10000,true,true,true))
    }
    @Test fun abandonedWait(){
        val g=waitGate()
        e.abandon(g.id,9000)
        assertFalse(e.stillAvailable(g,10000))
    }
    @Test fun scheduleStartsDuringWait(){
        val g=waitGate(listOf(BlockPeriod(900,910)))
        time=time.plusSeconds(10)
        assertFalse(e.stillAvailable(g,10000))
        assertEquals(Result.SHOW,e.accept(g.id,10000))
        assertNull(e.lease)
    }
}
