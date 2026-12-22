package zen

import org.junit.Assert.*
import org.junit.Test
import java.time.*

class ScheduleTest {
    private val base=Rule("r","Social",setOf("app","other"),waitSeconds=0,allowSeconds=600)
    private fun rules(vararg blocks:BlockPeriod)=base.copy(schedules=blocks.toList())
    private val morning=BlockPeriod(540,720,31)
    private val night=BlockPeriod(1320,420,1)
    private val mon=ZonedDateTime.parse("2026-12-21T00:00:00Z")
    private var now=mon.plusHours(10)
    private var index=0
    private fun engine(vararg rules:Rule)=Engine(3,{now}){(++index).toString()}.apply{
        configure(Config(rules.toList(),true),0)
    }
    private fun open(e:Engine,n:Long=0)=e.focus("app",Source.USAGE,n,n)
    private fun week(vararg slots:BlockPeriod)=BlockWeek(listOf(rules(*slots)))
    @Test fun halfOpenWeekdaysAndMultipleSlots(){
        val w=week(morning,BlockPeriod(840,1020,31),BlockPeriod(720,840,enabled=false))
        for((m,v) in listOf(539 to false,540 to true,719 to true,720 to false,840 to true,1020 to false))
            assertEquals(v,w.blocked(mon.plusMinutes(m.toLong())))
        assertFalse(w.blocked(now.plusDays(5)))
        assertTrue(week(morning.copy(days=96)).blocked(now.plusDays(5)))
    }
    @Test fun overnightBelongsToStartDay(){
        val w=week(night)
        assertFalse(w.blocked(mon.plusHours(6)))
        assertTrue(w.blocked(mon.plusHours(22)))
        assertTrue(w.blocked(mon.plusHours(30)))
        assertFalse(w.blocked(mon.plusHours(31)))
        assertFalse(w.blocked(mon.plusHours(46)))
        assertEquals(mon.plusHours(31),w.changeAfter(mon.plusHours(23)))
    }
    @Test fun sundayWrapAndAdjacentRanges(){
        val w=week(night.copy(days=64),BlockPeriod(420,570,1),morning)
        assertEquals(mon.plusHours(12),w.changeAfter(mon.minusMinutes(15)))
        assertTrue(w.blocked(mon))
    }
    @Test fun mergedAcrossGroups(){
        val g=rules(BlockPeriod(660,870)).copy(id="second",apps=setOf("app"))
        val cfg=Config(listOf(rules(morning),g),true)
        val index=ScheduleIndex(cfg)
        assertEquals("Schedule ends 14:30",index.label("app",now))
        assertEquals("Schedule ends 12:00",index.label("other",now))
        val e=engine(*cfg.rules.toTypedArray())
        open(e)
        val first=e.gate!!
        now=now.plusHours(2)
        assertEquals(Result.IGNORE,e.tick(1))
        assertEquals(first,e.gate)
        assertEquals(Result.IGNORE,e.accept(first.id,2))
    }
    @Test fun fullWeekAndLegacy(){
        val legacy=base.copy(strict=true,start=1320,end=420,days=1)
        val cfg=Config(listOf(legacy),true)
        assertEquals("Blocked until Tue 07:00",ScheduleIndex(cfg).label("app",mon.plusHours(23)))
        assertNull(ScheduleIndex(cfg).label("app",now))
        assertEquals("Blocked all week",ScheduleIndex(Config(listOf(base.copy(strict=true)),true)).label("app",now))
        assertNull(week(BlockPeriod(0,720),BlockPeriod(720,0)).changeAfter(now))
        assertFalse(BlockWeek(listOf(legacy.copy(schedules=emptyList()))).blocked(mon.plusHours(23)))
    }
    @Test fun blockInterruptsSessionAndKeepsQuota(){
        now=mon.plusHours(9).minusSeconds(1)
        val e=engine(rules(morning).copy(opens=1))
        open(e)
        assertEquals(Result.ACCEPT,e.accept(e.gate!!.id,0))
        assertEquals(1000L,e.lease!!.until)
        now=mon.plusHours(9)
        assertEquals(Result.SHOW,e.tick(1000))
        assertNull(e.lease)
        assertNotNull(e.gate!!.blockLabel)
        now=mon.plusHours(12)
        assertEquals(Result.SHOW,e.tick(10801000))
        assertEquals("Daily opening limit reached",e.gate!!.reason)
        val entry=e.snapshot().rows.single{it.key=="group/r"}
        assertEquals(1000L,entry.millis)
        assertEquals(1,entry.opens)
    }
    @Test fun noLeaseRevivalAfterBackground(){
        now=mon.plusMinutes(539)
        val e=engine(rules(BlockPeriod(540,541)))
        open(e)
        e.accept(e.gate!!.id,0)
        e.interrupt(1000)
        now=mon.plusMinutes(542)
        assertEquals(Result.SHOW,open(e,180000))
        assertNull(e.lease)
        assertNull(e.gate!!.reason)
    }
    @Test fun fallBackRepeatsLocalMinutes(){
        val t=ZonedDateTime.parse("2026-10-25T02:45:00+02:00[Europe/Rome]")
        val w=week(BlockPeriod(120,150))
        assertFalse(w.blocked(t))
        assertEquals(t.plusMinutes(15),w.changeAfter(t))
        assertEquals(t.plusMinutes(45),w.changeAfter(t.plusMinutes(15)))
    }
    @Test fun springGap(){
        val t=ZonedDateTime.parse("2026-03-29T01:55:00+01:00[Europe/Rome]")
        assertEquals(t.plusMinutes(5),week(BlockPeriod(60,150)).changeAfter(t))
        assertEquals(t.plusMinutes(5),week(BlockPeriod(135,210)).changeAfter(t))
        assertEquals(210,week(BlockPeriod(135,210)).changeAfter(t.plusMinutes(5))!!.let{it.hour*60+it.minute})
    }
    @Test fun zoneAndDateChanges(){
        val e=engine(rules(morning).copy(strict=true))
        open(e)
        assertNotNull(e.gate!!.blockLabel)
        now=now.withZoneSameInstant(ZoneId.of("America/New_York"))
        assertEquals(Result.HIDE,e.tick(1))
        now=mon.plusDays(1).plusHours(10)
        assertEquals(Result.SHOW,e.tick(2))
    }
    @Test fun normalWaitAfterEnd(){
        val e=engine(rules(morning).copy(waitSeconds=8))
        open(e)
        now=mon.plusHours(12)
        assertEquals(Result.SHOW,e.tick(7000))
        assertNull(e.lease)
        assertEquals(15000L,e.gate!!.ready)
        assertEquals(Result.IGNORE,e.accept(e.gate!!.id,14999))
    }
    private val scope=ScopeLock(setOf(Guard.HOURS))
    private fun change(a:Rule,b:Rule)=scope.appsReason(Config(listOf(a),true),Config(listOf(b),true))
    @Test fun strictModeUnion(){
        val before=rules(night,morning)
        assertNull(change(before,rules(night.copy(start=1300,days=3),morning,BlockPeriod(540,541))))
        assertNull(change(rules(morning,BlockPeriod(560,610,31)),rules(morning)))
        assertNull(change(rules(morning),rules(morning.copy(end=650),morning.copy(start=635))))
        assertNull(change(rules(morning.copy(enabled=false)),rules(morning)))
        for(next in listOf(rules(),rules(night),rules(night.copy(days=2),morning),
            rules(night,morning.copy(enabled=false)),rules(night.copy(end=419),morning)))
            assertNotNull(change(before,next))
    }
    @Test fun strictCrossGroupCoveragePerApp(){
        val a=rules(morning)
        val b=a.copy(id="b")
        fun verdict(lock:ScopeLock,other:Rule)=lock.appsReason(Config(listOf(a,other),true),Config(listOf(rules(),other),true))
        assertNull(verdict(scope,b))
        assertNotNull(verdict(scope,b.copy(apps=setOf("app"))))
        assertNotNull(verdict(scope.copy(allRules=false,ids=setOf("r")),b))
        assertNotNull(change(a,a.copy(strict=true)))
    }
}
