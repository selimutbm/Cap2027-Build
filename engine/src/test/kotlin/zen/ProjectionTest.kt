package zen

import org.junit.Assert.*
import org.junit.Test
import java.time.ZonedDateTime

class ProjectionTest {
    private val video=VideoEvidence(true,true,false,true,true,false,true,true,false)
    @Test fun activeSamsungPresentationNeedsIndependentSignals(){
        assertTrue(video.exclude)
        assertTrue(video.copy(television=false,smartViewLabel=true).exclude)
        listOf(video.copy(selected=false),video.copy(connecting=true),video.copy(enabled=false),
            video.copy(matched=false),video.copy(active=false),video.copy(samsung=false),
            video.copy(desktop=true),video.copy(television=false)).forEach { assertFalse(it.exclude) }
    }
    @Test fun ninetyMinutesExcludedAcrossApps(){
        val minute=60000L
        val t=ProjectionTimeline(listOf(ProjectionSpan(10*minute,100*minute)))
        assertEquals(20*minute,t.countedMillis(0,110*minute))
        assertEquals(10*minute,t.countedMillis(0,40*minute))
        assertEquals(0L,t.countedMillis(40*minute,60*minute))
        assertEquals(10*minute,t.countedMillis(60*minute,110*minute))
    }
    @Test fun overlapsDuplicatesBoundariesAndReconnect(){
        val t=ProjectionTimeline(listOf(ProjectionSpan(9,12),ProjectionSpan(2,5),
            ProjectionSpan(2,5),ProjectionSpan(4,6),ProjectionSpan(6,7)))
        assertEquals(2,t.intervals.size)
        assertEquals(5L,t.countedMillis(1,14))
        assertEquals(2L,t.countedMillis(7,9))
        assertEquals(0L,t.countedMillis(4,7))
        assertEquals(0L,t.countedMillis(3,3))
    }
    private var time=ZonedDateTime.parse("2026-12-20T23:59:58Z")
    private val base=Config(listOf(Rule("r","R",setOf("a","b"),waitSeconds=0,allowSeconds=null,minutes=1)),true)
    private var n=0
    private val e by lazy { Engine(1,{time}) { (++n).toString() }.apply { configure(base,0) } }
    private fun grant(pkg:String,t:Long){
        assertEquals(Result.SHOW,e.focus(pkg,Source.USAGE,t,t))
        assertEquals(Result.ACCEPT,e.accept(e.gate!!.id,t))
    }
    @Test fun midnightAndGroupKeepProtectionCost(){
        grant("a",0)
        e.projectionChanged(true,500,500)
        e.projectionChanged(false,3000,3000)
        time=time.plusSeconds(4)
        e.tick(4000)
        val rows=e.snapshot().rows
        for(k in listOf("a","group/r")){
            val days=rows.filter{it.key==k}.sortedBy{it.day}
            assertEquals(listOf(500L,1000L),days.map { it.statisticsMillis })
            assertEquals(4000L,(days[0]+days[1]).millis)
            assertEquals(1500L,(days[0]+days[1]).statisticsMillis)
        }
    }
    @Test fun lateSwitchAndLockDoNotEraseTheReconnectGap(){
        grant("a",0)
        assertTrue(e.projectionChanged(true,100,100))
        assertFalse(e.projectionChanged(true,150,150))
        e.projectionChanged(false,400,400)
        e.focus("b",Source.USAGE,300,450)
        e.accept(e.gate!!.id,450)
        e.projectionChanged(true,600,600)
        e.interrupt(800)
        e.projectionChanged(false,1100,1100)
        grant("b",1200)
        e.tick(1500)
        val rows=e.snapshot().rows
        assertEquals(100L,rows.single{it.key=="a"}.statisticsMillis)
        assertEquals(450L,rows.single{it.key=="b"}.statisticsMillis)
        assertEquals(550L,rows.single{it.key=="group/r"}.statisticsMillis)
    }
    @Test fun restartNeverExtrapolatesAPriorSession(){
        grant("a",0)
        e.projectionChanged(true,100,10100)
        e.tick(500)
        val h=e.snapshot(500)
        val next=Engine(1,{time}){"new"}
        next.restore(h)
        next.configure(base,1000)
        next.projectionChanged(true,1100,11100)
        val saved=next.snapshot(1500)
        assertEquals(700L,ProjectionTimeline(saved.projections).countedMillis(10000,11500))
        assertEquals(100L,saved.rows.single{it.key=="a"}.statisticsMillis)
        assertEquals(300L,Daily(time.toLocalDate(),"old",300).statisticsMillis)
    }
    @Test fun projectionCannotBypassQuota(){
        time=time.minusHours(1)
        grant("a",0)
        e.projectionChanged(true,0,0)
        for(i in 1..12){time=time.plusSeconds(5);e.tick(i*5000L)}
        assertEquals("Daily time limit reached",e.gate!!.reason)
        val row=e.snapshot().rows.single{it.key=="group/r"}
        assertEquals(60000L,row.millis)
        assertEquals(0L,row.statisticsMillis)
        assertEquals(1,row.opens)
    }
}
