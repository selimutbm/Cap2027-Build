package zen

import org.junit.Assert.*
import org.junit.Test
import java.time.*
import zen.presentation.*

class PauseDisplayTest {
    private val now=ZonedDateTime.parse("2026-12-19T13:00:00Z")
    private val today=now.toLocalDate()
    private val app=Rule("app","Clock",setOf("clock"),minutes=10)
    private val group=Rule("group","Social",setOf("clock","chat"),minutes=60,allowSeconds=240,waitSeconds=15)
    private fun open(rules:List<Rule>,vararg rows:Daily):Engine {
        val engine=Engine(1,{now}){"g"}
        engine.restore(History(rows.toList()))
        engine.configure(Config(rules,true),0)
        assertEquals(Result.SHOW,engine.focus("clock",Source.USAGE,1000,1000))
        return engine
    }
    private fun budget(e:Engine)=budgetFor(e.gate!!,e.config,e.snapshot(),today)
    @Test fun exactWaitAndDeliberateTap(){
        val e=open(listOf(app,group))
        val g=e.gate!!
        assertEquals(16000L,g.ready)
        for(ms in 0L..15000L step 17L)
            assertEquals(ms/15000f,waitFraction(g,ms+1000),.000001f)
        assertTrue(waitFraction(g,15999)<1f)
        assertEquals(Result.IGNORE,e.accept(g.id,15999))
        assertEquals(1f,waitFraction(g,16000),0f)
        assertNull(e.lease)
        assertEquals(Result.ACCEPT,e.accept(g.id,16000))
        assertEquals(240000L,e.lease!!.until!!-16000)
    }
    @Test fun zeroWaitAndUnlimited(){
        val e=open(listOf(app.copy(minutes=0,waitSeconds=0)))
        val g=e.gate!!
        assertNull(budget(e))
        assertEquals(1f,waitFraction(g,1000),0f)
        assertEquals(300,accessSeconds(g,null))
        assertNull(e.lease)
    }
    @Test fun intactShortBudget(){
        val e=open(listOf(app.copy(minutes=2)))
        assertEquals(1f,budget(e)!!.fraction,0f)
        assertEquals(120,accessSeconds(e.gate!!,budget(e)))
    }
    @Test fun leastRemainingNotLowestFraction(){
        val e=open(listOf(app,group),Daily(today,"group/app",420000),
            Daily(today,"group/group",3360000),Daily(today,"clock",9999999))
        val b=budget(e)!!
        assertEquals(app,b.rule)
        assertEquals(0.3f,b.fraction,.00001f)
        assertEquals(180,accessSeconds(e.gate!!,b))
    }
    @Test fun sharedTimeAndRounding(){
        val e=open(listOf(app,group),Daily(today,"group/group",3550800),Daily(today.minusDays(1),"group/app",600000))
        val b=budget(e)!!
        assertEquals(group,b.rule)
        assertEquals(49200L,b.left)
        assertEquals("50",b.value)
        assertEquals("sec left",b.unit)
        assertEquals(e.gate!!.allow,accessSeconds(e.gate!!,b))
    }
    @Test fun onlyActiveBudgets(){
        val e=open(listOf(group,app.copy(start=10,end=11)),Daily(today,"group/group",90500))
        val b=budget(e)!!
        assertEquals(group,b.rule)
        assertEquals("58:30",b.value)
        assertEquals(240,accessSeconds(e.gate!!,b))
    }
    @Test fun hardStops(){
        val e=open(listOf(app),Daily(today,"group/app",600000))
        assertEquals(0f,budget(e)!!.fraction,0f)
        for(x in listOf(e,open(listOf(app.copy(strict=true))),
            open(listOf(app.copy(opens=1)),Daily(today,"group/app",opens=1)))) {
            assertNotNull(x.gate!!.reason)
            assertNull(accessSeconds(x.gate!!,budget(x)))
            assertEquals(Result.IGNORE,x.accept(x.gate!!.id,999999))
        }
    }
}
