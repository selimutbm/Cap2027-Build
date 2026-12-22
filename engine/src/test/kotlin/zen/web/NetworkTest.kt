package zen.web
import org.junit.Assert.*
import org.junit.Test

class NetworkTest {
    private val path=NetworkPath<String>()
    private fun connect(n:String){
        path.available(n)
        path.capabilities(n,true)
        path.properties(n,"dns")
    }
    @Test fun delayedLossAndCapabilities(){
        connect("wifi")
        val first=path.route
        connect("mobile")
        path.lost("wifi")
        path.capabilities("wifi",false)
        path.properties("wifi","old")
        assertEquals("mobile",path.route.network)
        connect("wifi")
        assertNotEquals(first,path.route)
    }
    @Test fun offlineAndRecovery(){
        connect("wifi")
        path.lost("wifi")
        assertNull(path.route.network)
        path.capabilities("wifi",true)
        assertNull(path.route.network)
        connect("wifi")
        assertEquals("wifi",path.route.network)
    }
    @Test fun noResetOnSignalStrength(){
        connect("wifi")
        val old=path.route
        path.capabilities("wifi",true)
        path.properties("wifi","dns")
        assertSame(old,path.route)
        path.properties("wifi","new DNS")
        assertNotEquals(old,path.route)
    }
    @Test fun blockedAndReenabled(){
        connect("wifi")
        path.blocked("wifi",true)
        assertNull(path.route.network)
        path.blocked("wifi",false)
        assertEquals("wifi",path.route.network)
        path.capabilities("wifi",false)
        assertNull(path.route.network)
    }
    @Test fun awaitBothCallbacks(){
        path.available("wifi")
        path.properties("wifi","dns")
        assertNull(path.route.network)
        path.capabilities("wifi",true)
        assertEquals("wifi",path.route.network)
    }
    @Test fun cachePositiveNegativeAndExpiry(){
        val d=Decisions()
        val p=Policy(setOf(Category.CUSTOM),setOf("deny.example"))
        val f=emptyMap<Category,List<Table>>()
        var hits=0
        repeat(2){i->
            assertTrue(d.denied("deny.example",p,f,i.toLong()){if(it)hits++})
            assertFalse(d.denied("ok.example",p,f,i.toLong()){if(it)hits++})
        }
        assertEquals(2,hits)
        assertTrue(d.denied("deny.example",p,f,15000){assertFalse(it)})
        assertFalse(d.denied("deny.example",p.copy(exceptions=p.custom),f,15001){assertFalse(it)})
    }

    @Test fun boundedGraceOnlyAfterARealLoss(){
        assertEquals(0L,Handover.remaining(path.route.epoch,500,501))
        connect("wifi")
        path.lost("wifi")
        val loss=path.route
        assertEquals(450L,Handover.remaining(loss.epoch,500,500))
        assertEquals(1L,Handover.remaining(loss.epoch,500,949))
        assertEquals(0L,Handover.remaining(loss.epoch,500,950))
        assertEquals(0L,Handover.remaining(loss.epoch,500,2000))
        assertEquals(0L,Handover.remaining(loss.epoch,500,499))
    }
    @Test fun targetedYoutubeOverrideNeverExemptsSiblings(){
        val p=Policy(setOf(Category.ADS))
        val data="ads.youtube.com\ns.youtube.com\n".toByteArray()
        val f=mapOf(Category.ADS to listOf(Table(java.nio.ByteBuffer.wrap(data))))
        assertTrue(p.denied("s.youtube.com",f))
        val exception=p.copy(exceptions=setOf("s.youtube.com"))
        assertFalse(exception.denied("s.youtube.com",f))
        assertTrue(exception.denied("ads.youtube.com",f))
        assertFalse(p.denied("www.youtube.com",f))
    }
}
