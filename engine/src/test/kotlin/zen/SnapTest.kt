package zen

import org.junit.Assert.*
import org.junit.Test

class SnapTest {
    private fun sample()=SnapWindow(SnapStep.FRIEND,4000,2000,true)
    private val events=listOf(SnapEvent(100,1,"A1"),SnapEvent(200,2,"A1"),
        SnapEvent(300,1,"A2"),SnapEvent(310,23,"A1"),SnapEvent(400,2,"A2"))
    @Test fun limited() {
        val w=sample()
        assertTrue(w.valid(49000,47000))
        assertFalse(w.valid(49001,47001))
        assertFalse(w.valid(6000,3000))
        assertNull(w.finish(46000,events,true))
    }
    @Test fun scopedDns(){
        val w=sample()
        listOf(10L,150L,250L,350L,410L).forEach{w.observe("private.snapchat.com",2000+it)}
        w.observe("notsnapchat.com",2150)
        w.observe("snapchat.com.example.org",2150)
        w.observe("STORY.SNAPCHAT.COM.",2150)
        val r=w.finish(500,events,true)!!
        assertEquals("A1 → A2",r.trail)
        assertTrue(r.detail.endsWith("dns={snap=2, story=1}"))
        assertFalse(r.detail.contains("private"))
    }
    @Test fun offOrLost(){
        assertTrue(sample().finish(500,events,false)!!.detail.endsWith("interrupted"))
        assertTrue(SnapWindow(SnapStep.CHAT,1,1,false).finish(500,events,true)!!.detail.endsWith("off"))
    }
    @Test fun noGuess(){
        assertNull(sample().finish(100,events,true))
        assertNull(sample().finish(500,listOf(events[1]),true))
        assertNull(sample().finish(500,List(97){events.first()},true))
    }
    @Test fun compareWithinSession(){
        val s=SnapSession()
        assertEquals("?",s.alias(null))
        assertEquals("A1",s.alias("example.Activity"))
        assertEquals("A1",s.alias("example.Activity"))
        assertEquals("A2",s.alias("example.Other"))
        val report=snapReport(listOf(sample().finish(500,events,true)!!,
            SnapWindow(SnapStep.DISCOVER,0,0,false).finish(500,events.take(1),false)!!))
        assertTrue(report.contains("A1 FRIEND, DISCOVER"))
        assertFalse(report.contains("example"))
    }
}
