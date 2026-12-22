package zen
import org.junit.Test
import org.junit.Assert.*

class InsightTest {
    @Test fun smartViewUnionAndMultiWindow(){
        val t=ProjectionTimeline(listOf(ProjectionSpan(70,100),ProjectionSpan(10,85),ProjectionSpan(10,85)))
        val kept=t.retained(0,55)+t.retained(55,110)
        assertEquals(listOf(ProjectionSpan(0,10),ProjectionSpan(100,110)),kept)
        val day=UsageDay(Coverage("2026-12-22","Europe/Rome",false,true,110),
            kept.map{ ScreenSlice(it.start,it.end,setOf("media","chat")) })
        assertEquals(20L,day.unionMillis(setOf("media","chat"),0,110))
        assertEquals(5L,day.unionMillis(setOf("chat"),105,110))
        assertNull(FutureLimits().global)
        for(i in 0L..109)assertEquals(t.countedMillis(i,i+1),t.retained(i,i+1).sumOf{it.end-it.start})
    }
}
