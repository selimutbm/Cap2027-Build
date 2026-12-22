package zen

import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test
import java.io.*

class GlobalTest {
    private var time=ZonedDateTime.parse("2026-12-21T11:00:00Z")
    private val rule=globalRule(setOf("a","b"),1)
    private var n=0
    private fun start(vararg rules:Rule,h:History=History())=Engine(1,{time}){(++n).toString()}.apply{
        restore(h);configure(Config(rules.toList(),true),0)
    }
    private fun Engine.enter(pkg:String,t:Long)=focus(pkg,Source.USAGE,t,t)
    @Test fun noPromptAndShared(){
        val e=start(rule)
        e.projectionChanged(true,0,1)
        assertEquals(Result.IGNORE,e.enter("a",0))
        for(i in 1..11)e.enter(if(i%2==0)"a" else "b",i*5000L)
        e.tick(60000)
        assertEquals(DAILY_TIME_REACHED,e.gate?.reason)
        val g=e.snapshot().rows.single{it.key=="group/"+GLOBAL_ID}
        assertEquals(60000L,g.millis)
        assertEquals(0,g.opens)
        assertEquals(0L,g.statisticsMillis)
    }
    @Test fun selectionAndRestart(){
        val e=start(rule)
        e.enter("a",0);e.tick(3000)
        e.configure(Config(listOf(rule.copy(enabled=false)),false),3000)
        val saved=e.snapshot()
        val r=start(globalRule(setOf("c"),1),h=saved)
        r.enter("c",3100);r.tick(4100)
        assertEquals(4000L,r.snapshot().rows.single{it.key=="group/"+GLOBAL_ID}.millis)
    }
    @Test fun midnight(){
        time=time.withHour(23).withMinute(59).withSecond(58)
        val e=start(rule)
        e.enter("a",0);time=time.plusSeconds(3);e.tick(3000)
        assertEquals(listOf(2000L,1000L),e.snapshot().rows.filter{it.key=="group/"+GLOBAL_ID}.map{it.millis})
    }
    @Test fun minimumAndWait(){
        val e=start(rule,Rule("x","",setOf("a"),waitSeconds=5,allowSeconds=120))
        e.enter("a",0)
        val gate=e.gate!!
        assertEquals(60,gate.allow)
        assertEquals(Result.IGNORE,e.accept(gate.id,4999))
        assertEquals(Result.ACCEPT,e.accept(gate.id,5000))
        for(i in 2..13)e.tick(i*5000L)
        assertEquals(DAILY_TIME_REACHED,e.gate?.reason)
    }
    @Test fun strictAndBackup(){
        val lock=ScopeLock(setOf(Guard.QUOTAS))
        val old=Config(listOf(rule),true)
        listOf(rule.copy(enabled=false),rule.copy(minutes=3),rule.copy(apps=setOf("a"))).forEach {
            assertNotNull(lock.appsReason(old,Config(listOf(it),true)))
        }
        val b=Backup(old.rules,zen.web.Policy())
        val out=ByteArrayOutputStream()
        b.write(out)
        assertEquals(b,Backup.read(ByteArrayInputStream(out.toByteArray())))
        assertFalse(b.canRestoreRules(old,true,rule.apps))
        assertNull(Config().rules.firstOrNull{it.global})
    }
}

class ProfileTest {
    @Test fun splitHoursPreserveVisits(){
        val d=UsageDay(Coverage("1970-01-01","UTC",false,false,4000000),listOf(
            ScreenSlice(3599000,3601000,setOf("a","b")), ScreenSlice(3601000,3602000,setOf("a")),
            ScreenSlice(3603000,3604000,setOf("a"))))
        val a=d.profiles().getValue("a")
        assertEquals(2,a.starts)
        assertEquals(1000L,a.hours[0])
        assertEquals(3000L,a.hours[1])
        assertEquals(3000L,a.longest)
        assertEquals(4000L,d.unionMillis(setOf("a","b"),0,4000000))
    }
}
