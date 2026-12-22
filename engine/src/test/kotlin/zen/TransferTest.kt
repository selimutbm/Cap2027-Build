package zen
import org.junit.Test
import org.junit.Assert.*
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import zen.web.Policy

class TransferTest {
    private val rule=Rule("12db9703-cb3c-4255-ba93-1c85830645ef","Media",setOf("app.media"),allowSeconds=null,schedules=emptyList())
    private val row=Daily(LocalDate.of(2026,12,22),"group/"+rule.id,60000,4,2,9000)
    private val data=Transfer("Zen2027",90000,Backup(listOf(rule),Policy()),listOf(10L,9,4,2),
        listOf(row),listOf(ProjectionSpan(3000,12000)),listOf(LegacyEvent(4500,"shown","USAGE",305)))
    private val pass="test vector only".toCharArray()
    @Test fun encryptedRoundTrip(){
        fun encoded()=ByteArrayOutputStream().also { data.seal(it,pass) }.toByteArray()
        val bytes=encoded()
        assertFalse(bytes.contentEquals(encoded()))
        assertEquals(data,Transfer.open(bytes.inputStream(),pass))
        assertTrue(runCatching{Transfer.open(bytes.inputStream(),"wrong password".toCharArray())}.isFailure)
        bytes[bytes.lastIndex]=(bytes.last().toInt() xor 1).toByte()
        assertTrue(runCatching{Transfer.open(bytes.inputStream(),pass)}.isFailure)
    }
    @Test fun refuseConflictAndActivation(){
        assertFalse(data.matches(Config()))
        assertTrue(data.matches(Config(listOf(rule))))
        assertFalse(data.matches(Config(listOf(rule),true)))
        assertTrue(runCatching{data.copy(days=listOf(row,row))}.isFailure)
        assertTrue(runCatching{data.copy(days=listOf(row.copy(opens=-1)))}.isFailure)
        assertTrue(runCatching{data.copy(spans=listOf(ProjectionSpan(10,100000)))}.isFailure)
    }
}
