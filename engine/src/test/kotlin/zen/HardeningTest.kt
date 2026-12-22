package zen

import org.junit.Assert.*
import org.junit.Test
import java.time.*
import zen.web.*

class HardeningTest {
    private val app=Rule("g","Group",setOf("app","other"),opens=1,minutes=1,waitSeconds=0)
    private val cfg=Config(listOf(app),true)
    private var wall=ZonedDateTime.parse("2026-12-21T11:00:00+01:00[Europe/Rome]")
    private var id=0
    private fun engine(history:History=History())=Engine(11,{wall}){(++id).toString()}.apply {
        restore(history)
        configure(cfg,0)
    }
    private fun Engine.open() {
        assertEquals(Result.SHOW,focus("app",Source.USAGE,1,1))
        assertEquals(Result.ACCEPT,accept(gate!!.id,1))
    }
    @Test fun guardedFieldsRetainTheirHours(){
        val r=app.copy(waitSeconds=10)
        val old=Config(listOf(r),true)
        for(field in listOf(Guard.QUOTAS,Guard.SESSION,Guard.WAIT)){
            val lock=ScopeLock(setOf(field))
            assertNotNull(lock.appsReason(old,Config(listOf(r.copy(days=1)),true)))
        }
    }
    @Test fun substitutionRequiresProtectedCoverage(){
        val lock=ScopeLock(setOf(Guard.QUOTAS))
        val next=app.copy(strict=true,schedules=listOf(BlockPeriod(0,0)))
        assertNotNull(lock.appsReason(cfg,Config(listOf(next),true)))
    }
    @Test fun clockJumpDoesNotRefillOpenings(){
        val e=engine()
        e.open()
        wall=wall.plusDays(2)
        e.focus("other",Source.USAGE,101,101)
        assertNotNull(e.gate!!.reason)
    }
    @Test fun exactLastFractionOfBudget(){
        val e=engine(History(listOf(Daily(wall.toLocalDate(),"group/g",59920))))
        e.open()
        assertEquals(81L,e.lease!!.until)
    }
    @Test fun quotaAfterReloadAndRealMidnight(){
        val e=engine()
        e.open()
        val h=e.snapshot()
        wall=wall.minusDays(1)
        val y=engine(h)
        y.focus("other",Source.USAGE,151,151)
        assertNotNull(y.gate!!.reason)
        wall=wall.plusHours(14)
        y.tick(14*3600000L)
        // now back on the original day, the recorded opening still applies
        assertNotNull(y.gate!!.reason)
        wall=wall.plusDays(1)
        y.tick(38*3600000L)
        assertNull(y.gate!!.reason)
    }
    @Test fun travelDoesNotCreateAnExtraDay(){
        val a=QuotaAnchor(11,100,wall)
        val newZone=wall.withZoneSameInstant(ZoneId.of("Pacific/Pago_Pago"))
        assertEquals(wall.toLocalDate(),a.resolve(11,100,newZone).toLocalDate())
        assertEquals(newZone,a.resolve(12,0,newZone))
        val london=wall.withZoneSameInstant(ZoneId.of("Europe/London"))
        assertEquals(london,a.resolve(11,100,london))
    }
    @Test fun changesAtDurableBoundary(){
        val lock=ScopeLock(setOf(Guard.QUOTAS))
        val stronger=Config(listOf(app.copy(opens=1,minutes=1,waitSeconds=10)),true)
        assertTrue(canPersist(lock,cfg,cfg,stronger))
        assertFalse(canPersist(lock,stronger,cfg,cfg))
        assertFalse(canPersist(lock,cfg,cfg,Config(listOf(app.copy(minutes=0)),true)))
        assertFalse(canPersist(lock,cfg,cfg,Config(listOf(app.copy(id="replacement")),true)))
        assertTrue(canPersist(null,cfg,cfg,Config()))
    }
    @Test fun systemLossIsNotOptOut(){
        assertTrue(cfg.afterStop(AppStop.INTERRUPTED).active)
        assertFalse(cfg.afterStop(AppStop.USER).enabled)
    }
    @Test fun vpnStopWithoutCategoryChange(){
        val p=Policy(setOf(Category.ADS))
        assertNotNull(ScopeLock(setOf(Guard.VPN)).webReason(p,p,true,false))
        assertNotNull(ScopeLock(emptySet(),setOf(Category.ADS)).webReason(p,p,true,false))
        assertNull(ScopeLock(setOf(Guard.WAIT)).webReason(p,p,true,false))
    }
    @Test fun dnsPolicyBetweenQueryAndResponse(){
        val d=Decisions()
        val t=emptyMap<Category,List<Table>>()
        val p=Policy(setOf(Category.CUSTOM),setOf("example.org"))
        val allow=p.copy(exceptions=setOf("ok.example.org"))
        assertFalse(d.denied("ok.example.org",allow,t,1))
        assertTrue(d.denied("ok.example.org",p,t,2))
        assertFalse(d.denied("ok.example.org",allow,t,3))
        assertFalse(d.denied("otherexample.org",p,t,4))
        assertFalse(d.denied("chatgpt.com",p,t,5))
    }
    @Test fun competingRequestAndRecovery(){
        val a=Anchor(2,10,20)
        val c=Commitment(ScopeLock(setOf(Guard.ENGINE)),10000,0,a,a)
        val end=a.copy(elapsed=10010)
        assertTrue(c.ready(end))
        assertFalse(c.copy(request=null).ready(end))
        assertFalse(c.copy(recovery=true).ready(end))
        assertTrue(c.copy(recovery=true).ready(end.copy(elapsed=86400010)))
    }
}
