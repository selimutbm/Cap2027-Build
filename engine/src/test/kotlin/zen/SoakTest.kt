package zen

import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test
import zen.web.*

class SoakTest {
    @Test fun repeatedSessionsAndEdits(){
        var seq=0
        val time=ZonedDateTime.parse("2026-12-21T11:00:00Z")
        var t=0L
        val e=Engine(8,{time.plusNanos(1000000*t)}){(++seq).toString()}
        val r=Rule("g","Focus",setOf("app"),waitSeconds=0,allowSeconds=null,opens=5000)
        repeat(5000){i->
            if(i%50==0)e.configure(Config(listOf(r.copy(name="Group "+i)),true),t)
            assertEquals(Result.SHOW,e.focus("app",Source.USAGE,t,t))
            assertEquals(Result.ACCEPT,e.accept(e.gate!!.id,t))
            t+=1000
            e.focus("home",Source.USAGE,t,t)
            assertNull(e.lease)
            t+=500
        }
        e.focus("app",Source.USAGE,t,t)
        assertEquals("Daily opening limit reached",e.gate!!.reason)
        val history=e.snapshot()
        assertTrue(history.leases.isEmpty())
        assertEquals(2,history.rows.size)
        history.rows.forEach { assertEquals(5000,it.opens);assertEquals(5000000L,it.millis) }
    }
    @Test fun routeAndPolicyChurn(){
        val path=NetworkPath<Int>()
        val d=Decisions()
        val p=Policy(setOf(Category.CUSTOM),setOf("deny.example"))
        val allow=p.copy(exceptions=setOf("ok.deny.example"))
        val feeds=emptyMap<Category,List<Table>>()
        repeat(1000){n->
            path.available(n);path.capabilities(n,true);path.properties(n,"dns");path.lost(n-1)
            assertEquals(n,path.route.network)
            val policy=if(n%2==0)p else allow
            repeat(200){i->
                val domain=if(i%2==0)"ok.deny.example" else "$i.deny.example"
                assertEquals(i%2!=0 || n%2==0,d.denied(domain,policy,feeds,n*200L+i))
            }
            path.lost(n)
            assertNull(path.route.network)
        }
    }
}
