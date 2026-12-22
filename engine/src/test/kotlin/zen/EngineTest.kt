package zen

import org.junit.Assert.*
import org.junit.Test

class EngineTest {
    private var next = 0
    private val base = Config(listOf(Rule("r","A",setOf("a"),waitSeconds=2,allowSeconds=5)),true)
    private val e = Engine(7) { (++next).toString() }.apply { configure(base,0) }
    private fun a(t:Long=10) = e.focus("a", Source.USAGE,t,t)
    private fun grant() { a(); assertEquals(Result.ACCEPT,e.accept("1",2010)) }

    @Test fun gateAfterSignal() { assertEquals(Result.SHOW,a()); assertEquals(2010L,e.gate!!.ready) }
    @Test fun oneGateForRepeatedResume() { a(); assertEquals(Result.IGNORE,e.focus("a",Source.USAGE,11,1900));assertEquals(1,next) }
    @Test fun repeatedActivity() { a();a(100);a(210);assertEquals(2010L,e.gate!!.ready) }
    @Test fun staleUsage() { a(500);e.focus("b",Source.USAGE,300,800);assertNotNull(e.gate) }
    @Test fun homeCancels() { a();assertEquals(Result.HIDE,e.focus("home",Source.USAGE,11,11));assertNull(e.gate) }
    @Test fun cannotSkip() { a();assertEquals(Result.IGNORE,e.accept("1",2009));assertNull(e.lease) }
    @Test fun singleAcceptance() { grant();assertEquals(Result.IGNORE,e.accept("1",2011));assertEquals(7010L,e.lease!!.until) }
    @Test fun returnDuringGrant() { grant();e.focus("b",Source.USAGE,3050,3070);assertEquals(Result.IGNORE,a(7009)) }
    @Test fun expiryWithoutExit() { grant();assertEquals(Result.SHOW,e.tick(7010,"1"));assertEquals("2",e.gate!!.id) }
    @Test fun expiryOutside() { grant();e.interrupt(4000);assertEquals(Result.IGNORE,e.tick(7011));assertEquals(Result.SHOW,a(9000)) }
    @Test fun oldTimerCannotInterrupt() { grant();e.tick(7010);e.accept("2",9010);assertEquals(Result.IGNORE,e.tick(15000,"1"));assertEquals("2",e.lease!!.id) }
    @Test fun grantSurvivesProcess() { grant();e.configure(base,2300);assertEquals(Result.IGNORE,a(2301)) }
    @Test fun rebootDropsGrant() { grant();val other = Engine(8) {"b"};other.restore(e.snapshot());other.configure(base,100);other.focus("a",Source.USAGE,101,101);assertNull(other.lease) }
    @Test fun newTargetDropsGrant() { grant();e.configure(Config(listOf(Rule("b","B",setOf("b"))),true),3000);assertNull(e.lease) }
    @Test fun lockInvalidatesGate() { a();e.interrupt(20);assertEquals(Result.IGNORE,e.accept("1",2300)) }
    @Test fun lateSignalAfterLock() { e.interrupt(200);assertEquals(Result.IGNORE,e.focus("a",Source.USAGE,199,210)) }
    @Test fun stopClears() { grant();e.configure(base.copy(enabled=false),3000);assertNull(e.lease);assertEquals(Result.IGNORE,a(3100)) }
    @Test fun inactiveRule() { e.configure(Config(),1);assertEquals(Result.IGNORE,a()) }
    @Test fun revokedPermission() { a();e.interrupt(50);assertEquals(Result.IGNORE,e.tick(4400));assertNull(e.gate) }
    @Test fun abandonOnce() { a();assertEquals(Result.ABANDON,e.abandon("1",30));assertEquals(Result.IGNORE,e.abandon("1",31));assertEquals(Result.IGNORE,a(35));assertNull(e.lease) }
    @Test fun rapidTransitions() { repeat(50){val t=it*20L;a(t);e.focus("b",Source.USAGE,t+1,t+1)};assertFalse(e.onTarget);assertEquals(50,next) }
    @Test fun zeroWait() {e.configure(Config(listOf(base.rules.first().copy(waitSeconds=0)),true),1);a();assertEquals(Result.ACCEPT,e.accept("1",10))}
    @Test fun noPollingAsleep() { assertNull(Sampling.delayMs(Mode.USAGE,false,true,true)) }
    @Test fun adaptive() { assertTrue(Sampling.delayMs(Mode.USAGE,true,true,false)!! < Sampling.delayMs(Mode.USAGE,true,false,false)!!) }
    @Test fun lateBatch() {val c=UsageCursor();assertTrue(c.update(101,"b","x",true));assertFalse(c.update(100,"a","x",true))}
    @Test fun cursorIgnoresOldPauses() {val c=UsageCursor();assertTrue(c.update(12,"a","a",true));assertTrue(c.update(13,"b","b",true));assertFalse(c.update(14,"a","a",false));assertTrue(c.update(15,"b","b",false))}
    @Test fun cursorOverlapAndEqualTimes() {val c=UsageCursor();assertTrue(c.update(12,"a","a",true));assertFalse(c.update(12,"a","a",true));assertTrue(c.update(12,"b","b",true));assertFalse(c.update(11,"a","a",true))}

    private var time=java.time.ZonedDateTime.parse("2026-12-18T12:00:00Z")
    private val group=Rule("g","Group",setOf("a","b"),waitSeconds=0,allowSeconds=120)
    private fun start(vararg rules:Rule)=Engine(42,{time}){ (++next).toString() }.apply {
        configure(Config(rules.toList(),true),0)
    }
    private fun Engine.open(p:String,t:Long):Result=focus(p,Source.USAGE,t,t)
    private fun Engine.unlock(p:String,t:Long) {
        assertEquals(Result.SHOW,open(p,t))
        assertEquals(Result.ACCEPT,accept(gate!!.id,t))
    }
    @Test fun crossMidnightFriday(){
        val r=group.copy(days=16,start=1320,end=360)
        fun check(s:String)=r.applies(java.time.LocalDateTime.parse(s))
        assertFalse(check("2026-12-18T21:59"))
        assertTrue(check("2026-12-18T22:00"))
        assertTrue(check("2026-12-19T05:59"))
        assertFalse(check("2026-12-19T06:00"))
    }
    @Test fun combinedOrder(){
        val r=group.copy(id="a",waitSeconds=8,allowSeconds=20)
        for(x in listOf(start(group,r),start(r,group))){
            x.open("a",10)
            assertEquals(8010L,x.gate!!.ready)
            assertEquals(20,x.gate!!.allow)
        }
    }
    @Test fun strictWins(){
        val x=start(group,group.copy(id="night",strict=true))
        x.open("a",1)
        assertNotNull(x.gate!!.reason)
        assertEquals(Result.IGNORE,x.accept(x.gate!!.id,100))
    }
    @Test fun groupOpenLimitAndRollover(){
        val x=start(group.copy(opens=1))
        x.unlock("a",1)
        x.open("b",2)
        assertNotNull(x.gate!!.reason)
        assertEquals(Result.HIDE,x.open("a",3))
        x.open("b",4)
        time=time.plusDays(1)
        assertEquals(Result.SHOW,x.tick(86400004))
        assertNull(x.gate!!.reason)
    }
    @Test fun combinedTimeLimit(){
        val x=start(group.copy(minutes=1))
        x.unlock("a",0)
        for(i in 1L..8)x.tick(i*5000)
        x.unlock("b",40000)
        for(i in 9L..12)x.tick(i*5000)
        assertNotNull(x.gate!!.reason)
        assertEquals(60000L,x.snapshot().rows.single { it.key=="group/g" }.millis)
    }
    @Test fun preserveSeparateLeases(){
        val x=start(group)
        x.unlock("a",0)
        x.unlock("b",10)
        val y=start(group)
        y.restore(x.snapshot())
        y.configure(Config(listOf(group),true),20)
        assertEquals(Result.IGNORE,y.open("a",30))
        assertEquals(Result.IGNORE,y.open("b",40))
        assertEquals(2,y.snapshot().rows.single { it.key=="group/g" }.opens)
    }
    @Test fun midnightSplit(){
        time=time.withHour(23).withMinute(59).withSecond(59)
        val x=start(group)
        x.unlock("a",0)
        time=time.plusSeconds(3)
        x.tick(3000)
        assertEquals(listOf(1000L,2000L),x.snapshot().rows.filter { it.key=="a" }.map { it.millis })
    }
    @Test fun changeZone(){
        val x=start(group.copy(start=720,end=780))
        x.open("a",1)
        time=time.withZoneSameInstant(java.time.ZoneId.of("America/New_York"))
        assertEquals(Result.HIDE,x.tick(100))
    }
    @Test fun enteringStrictInterval(){
        val x=start(group,group.copy(id="lock",strict=true,start=721,end=780))
        x.unlock("a",0)
        time=time.plusMinutes(1)
        assertEquals(Result.SHOW,x.tick(1000))
        assertNotNull(x.gate!!.reason)
    }
    @Test fun hiddenTimeExcluded(){
        val x=start(group)
        x.open("a",0)
        x.tick(1000)
        x.abandon(x.gate!!.id,1200)
        x.interrupt(1250)
        assertEquals(0L,x.snapshot().rows.single { it.key=="a" }.millis)
        assertEquals(1,x.snapshot().rows.single { it.key=="a" }.left)
    }
}
