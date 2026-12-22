package zen

import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test
import zen.presentation.*

class AccessTest {
    private val rule=Rule("g","Focus",setOf("app","second"),waitSeconds=0,allowSeconds=null)
    private var time=ZonedDateTime.parse("2026-12-21T11:00:00Z")
    private var count=0
    private fun engine(vararg rules:Rule)=Engine(3,{time}){(++count).toString()}.apply{
        configure(Config(rules.toList(),true),0)
    }
    private fun Engine.open(ms:Long=0){
        assertEquals(Result.SHOW,focus("app",Source.USAGE,ms,ms))
        assertEquals(Result.ACCEPT,accept(gate!!.id,ms))
    }
    @Test fun noArtificialDeadline(){
        val e=engine(rule)
        e.open()
        assertNull(e.lease!!.until)
        assertTrue(e.snapshot().leases.isEmpty())
        assertEquals(Result.IGNORE,e.tick(90000000))
        assertNotNull(e.lease)
    }
    @Test fun threeOpenings(){
        val e=engine(rule.copy(opens=3))
        repeat(3){ i->
            val t=i*100L
            e.open(t)
            assertNotNull(e.lease)
            e.focus("home",Source.USAGE,t+50,t+50)
        }
        e.focus("second",Source.USAGE,500,500)
        assertEquals("Daily opening limit reached",e.gate!!.reason)
        assertNull(e.lease)
    }
    @Test fun temporaryPause(){
        val e=engine(rule.copy(opens=1,minutes=1))
        e.open()
        e.pauseUsage(500)
        e.tick(8000)
        assertEquals(Result.IGNORE,e.focus("app",Source.USAGE,8020,8020))
        assertEquals(500L,e.snapshot().rows.first{it.key=="app"}.millis)
        assertNotNull(e.lease)
    }
    @Test fun timeAlone(){
        val e=engine(rule.copy(minutes=1))
        e.open()
        repeat(12){e.tick((it+1)*5000L)}
        assertEquals("Daily time limit reached",e.gate!!.reason)
        assertNull(e.lease)
    }
    @Test fun exactRemainingCaption(){
        val e=engine(rule.copy(minutes=30,opens=5))
        e.restore(History(listOf(Daily(time.toLocalDate(),"group/g",600000))))
        e.focus("app",Source.USAGE,0,0)
        assertEquals(1200,accessSeconds(e.gate!!,null))
    }
    @Test fun emptyLimitsWaitOnly(){
        val e=engine(rule.copy(waitSeconds=10))
        e.focus("app",Source.USAGE,0,0)
        assertNull(e.gate!!.allow)
        assertNull(e.gate!!.reason)
        assertEquals(Result.IGNORE,e.accept(e.gate!!.id,9999))
        assertEquals(Result.ACCEPT,e.accept(e.gate!!.id,10000))
        assertEquals(0L,e.snapshot().rows.first().millis)
    }
    @Test fun mixedGroups(){
        val cap=rule.copy(id="finite",allowSeconds=300,minutes=30,opens=5)
        for(e in listOf(engine(rule,cap),engine(cap,rule))){
            e.open()
            assertEquals(300000L,e.lease!!.until)
            assertEquals(Result.IGNORE,e.tick(299999))
            assertEquals(Result.SHOW,e.tick(300000))
        }
    }
    @Test fun scheduleWins(){
        val e=engine(rule.copy(schedules=listOf(BlockPeriod(661,671))))
        e.open()
        time=time.plusMinutes(1)
        assertEquals(Result.SHOW,e.tick(60000))
        assertNotNull(e.gate!!.blockLabel)
    }
    @Test fun outsideHoursAndDisabled(){
        val e=engine(rule.copy(start=720,end=900),rule.copy(id="off",enabled=false))
        assertEquals(Result.IGNORE,e.focus("app",Source.USAGE,0,0))
        time=time.plusHours(1)
        assertEquals(Result.SHOW,e.tick(1))
        assertEquals(Result.HIDE,e.focus("elsewhere",Source.USAGE,2,2))
    }
    @Test fun protectedSession(){
        val lock=ScopeLock(setOf(Guard.SESSION))
        val limited=Config(listOf(rule.copy(allowSeconds=300)),true)
        val free=Config(listOf(rule),true)
        assertNotNull(lock.appsReason(limited,free))
        assertNull(lock.appsReason(free,limited))
    }
    @Test fun timeRoundTrip(){
        for(kind in DurationKind.values()){
            for(t in kind.minimum..kind.maximum step (if(kind==DurationKind.DAILY)60 else 1)){
                val unit=kind.best(t)
                assertEquals(t,kind.convert(t/unit.seconds,unit))
            }
        }
        assertEquals(604800,DurationKind.UNLOCK.convert(7,TimeScale.DAY))
        assertFalse(TimeScale.SECOND in DurationKind.DAILY.scales)
    }
    @Test fun pulseOnlyAtDeadline(){
        assertEquals(0,completionAlpha(-1))
        assertEquals(124,completionAlpha(180))
        assertEquals(0,completionAlpha(360))
        assertEquals(0,completionAlpha(1200))
    }
}
