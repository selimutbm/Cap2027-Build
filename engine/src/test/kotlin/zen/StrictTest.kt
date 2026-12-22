package zen

import org.junit.Assert.*
import org.junit.Test
import zen.web.*

class StrictTest {
    private val lock=ScopeLock(Guard.values().toSet(),Category.values().toSet())
    private val r=Rule("one","Social",setOf("app1","app2"),opens=5,minutes=30)
    private val old=Config(listOf(r),true)
    private fun check(next:Rule)=lock.appsReason(old,Config(listOf(next),true))
    private val at=Anchor(8,1000,100000)
    private val c=Commitment(lock,15000,0,at,at)
    @Test fun stronger(){
        assertNull(check(r.copy(waitSeconds=11,allowSeconds=120,opens=3,minutes=29,apps=r.apps+"app3")))
        assertNull(check(r.copy(strict=true)))
    }
    @Test fun fields(){
        for(x in listOf(r.copy(waitSeconds=1),r.copy(allowSeconds=301),r.copy(minutes=31),r.copy(minutes=0),
            r.copy(opens=0),r.copy(opens=6),r.copy(days=63),r.copy(start=1),r.copy(apps=setOf("app1")),
            r.copy(enabled=false),r.copy(id="other")))assertNotNull(check(x))
    }
    @Test fun mixed(){
        assertNotNull(check(r.copy(minutes=1,allowSeconds=301)))
        assertNotNull(lock.appsReason(old,old.copy(enabled=false)))
        assertNull(check(r.copy(name="Changed")))
    }
    @Test fun overlapping(){
        val both=Config(listOf(r,r.copy(id="two",apps=setOf("app2"),waitSeconds=60)),true)
        assertNotNull(lock.appsReason(both,Config(listOf(r.copy(waitSeconds=120)),true)))
        assertNull(lock.appsReason(old,both))
        assertNotNull(lock.appsReason(both,both.copy(rules=listOf(r.copy(id="new"),both.rules[1]))))
    }
    @Test fun weekly(){
        val q=r.copy(days=64,start=1380,end=60)
        fun checkNight(n:Rule)=lock.appsReason(Config(listOf(q),true),Config(listOf(n),true))
        assertNull(checkNight(q.copy(start=1379,end=65)))
        assertNull(checkNight(q.copy(days=65,start=0,end=0)))
        assertNotNull(checkNight(q.copy(days=64,start=0,end=0)))
        assertNotNull(checkNight(q.copy(end=59)))
        assertNotNull(lock.appsReason(Config(listOf(r.copy(strict=true)),true),old))
    }
    @Test fun independent(){
        assertNull(ScopeLock(setOf(Guard.VPN)).appsReason(old,Config()))
        assertNull(ScopeLock(setOf(Guard.WAIT),allRules=false,ids=setOf("other")).appsReason(old,old.copy(rules=listOf(r.copy(waitSeconds=0)))))
        assertNull(ScopeLock(setOf(Guard.QUOTAS)).appsReason(old,old.copy(rules=listOf(r.copy(waitSeconds=0)))))
        assertNotNull(ScopeLock(setOf(Guard.WAIT)).appsReason(old,Config()))
    }
    @Test fun dns(){
        val p=Policy(setOf(Category.ADS,Category.CUSTOM),setOf("example.org"),setOf("ok.example.org"))
        assertNull(lock.webReason(p,p.copy(enabled=p.enabled+Category.BET,custom=p.custom+"example.net",exceptions=emptySet()),true))
        for(q in listOf(p.copy(enabled=p.enabled-Category.ADS),p.copy(custom=emptySet()),
            p.copy(exceptions=p.exceptions+"example.org"),p.copy(enabled=emptySet())))
            assertNotNull(lock.webReason(p,q,true))
        val partial=ScopeLock(emptySet(),setOf(Category.ADS))
        assertNull(partial.webReason(p,p.copy(enabled=setOf(Category.ADS)),true))
        assertNotNull(partial.webReason(p,p.copy(exceptions=setOf("example.org")),true))
    }
    @Test fun delayAndCancel(){
        assertFalse(c.ready(at.copy(elapsed=15999)))
        assertTrue(c.ready(at.copy(elapsed=16000)))
        assertFalse(c.copy(request=null).ready(at.copy(elapsed=999999)))
    }
    @Test fun wallChange(){
        assertTrue(at.drift(at.copy(wall=9000000)))
        assertFalse(c.ready(at.copy(wall=9000000)))
        assertTrue(c.ready(at.copy(wall=0,elapsed=16000)))
    }
    @Test fun reboot(){
        val next=Anchor(9,3000,1000000000)
        val restored=c.rebase(next,5000,5000)
        assertEquals(7000L,restored.remaining(next))
        assertEquals(restored,restored.rebase(next,5000,5000))
    }
    @Test fun recovery(){
        val rec=c.copy(recovery=true)
        assertFalse(rec.ready(at.copy(elapsed=86400999)))
        assertTrue(rec.ready(at.copy(elapsed=86401000)))
        assertFalse(rec.copy(minimum=90000000).ready(at.copy(elapsed=86401000)))
    }
    @Test fun minimumDate(){
        val held=c.copy(minimum=30000)
        assertFalse(held.ready(at.copy(elapsed=30000)))
        assertTrue(held.ready(at.copy(elapsed=31000)))
    }
}