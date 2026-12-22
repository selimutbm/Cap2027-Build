package zen

import org.junit.Test
import org.junit.Assert.*
import zen.AdminAction.*

class AdminGuardTest {
    private val now=Anchor(2,1000,5000)
    @Test fun matchingDigits(){
        assertFalse(AdminGuard.valid("12345","12345"))
        assertFalse(AdminGuard.valid("12345a","12345a"))
        assertFalse(AdminGuard.valid("123456","123455"))
        assertFalse(AdminGuard.valid("1".repeat(13),"1".repeat(13)))
        assertTrue(AdminGuard.valid("012345","012345"))
    }
    @Test fun noBypass(){
        for(a in listOf(REMOVE,CLEAR,CHANGE)){
            assertFalse(AdminGuard.allowed(a,true,false,false,true))
            assertTrue(AdminGuard.allowed(a,true,false,true,false))
            assertFalse(AdminGuard.allowed(a,true,true,true,true))
        }
        assertFalse(AdminGuard.allowed(SET,true,false,false,false))
        assertTrue(AdminGuard.allowed(REMOVE,false,false,false,false))
        assertFalse(AdminGuard.allowed(REMOVE,false,true,true,true))
    }
    @Test fun reuseNeedsVerification(){
        assertFalse(AdminGuard.allowed(REUSE,false,true,false,false))
        assertTrue(AdminGuard.allowed(REUSE,false,true,true,false))
        assertFalse(AdminGuard.allowed(REUSE,true,true,true,false))
    }
    @Test fun backoff(){
        assertEquals(listOf(0L,0L,5000L,10000L,20000L,40000L,80000L,160000L,300000L,300000L),
            (1..10).map(AdminGuard::cooldown))
        assertEquals(0L,now.age(now.copy(wall=Long.MAX_VALUE)))
    }
    @Test fun recoveryRequiresManualRelease(){
        val c=AdminGuard.recovery(now,null)
        assertFalse(c.ready(now.copy(elapsed=86400999)))
        assertTrue(c.ready(now.copy(elapsed=86401000)))
        assertFalse(AdminGuard.allowed(RESET,true,false,false,false))
        assertFalse(AdminGuard.allowed(RESET,true,true,false,true))
        assertTrue(AdminGuard.allowed(RESET,true,false,false,true))
        assertFalse(AdminGuard.allowed(REMOVE,true,false,false,true))
    }
    @Test fun recoveryHonoursCommitmentAndReboot(){
        val c=AdminGuard.recovery(now,Commitment(ScopeLock(emptySet()),172800000,259200000,now))
        assertEquals(259200000L,c.remaining(now))
        val reboot=Anchor(3,1000,999999999)
        assertEquals(259189000L,c.rebase(reboot,10000,10000).remaining(reboot))
        assertFalse(c.ready(reboot))
    }
}
