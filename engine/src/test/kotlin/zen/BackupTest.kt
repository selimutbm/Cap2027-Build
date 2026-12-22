package zen

import java.io.*
import org.junit.Assert.*
import org.junit.Test
import zen.web.*

class BackupTest {
    private val app=setOf("org.example.app")
    private val rule=Rule("52979626-0352-4c72-895f-fe497e634bb1","Été",app,allowSeconds=null,
        opens=4,minutes=30,schedules=listOf(BlockPeriod(1380,60,31,true,"Night")))
    private val web=Policy(setOf(Category.ADS,Category.CUSTOM),setOf("deny.example"),setOf("ok.deny.example"))
    private val b=Backup(listOf(rule),web)
    private fun bytes(x:Backup)=ByteArrayOutputStream().also{x.write(it)}.toByteArray()
    @Test fun roundTrip(){
        assertEquals(b,Backup.read(bytes(b).inputStream()))
        val legacy=rule.copy(strict=true,schedules=null,allowSeconds=120)
        val restored=Backup.read(bytes(Backup(listOf(legacy),Policy())).inputStream())
        assertEquals(legacy.copy(schedules=legacy.periods),restored.rules.single())
    }
    @Test fun strictAndExistingData(){
        assertTrue(b.canRestoreRules(Config(),false,app))
        assertTrue(b.canRestoreWeb(Policy(),false,false))
        assertFalse(b.canRestoreRules(Config(),true,app))
        assertFalse(b.canRestoreRules(Config(),false,emptySet()))
        assertFalse(b.canRestoreRules(Config(listOf(rule)),false,app))
        assertFalse(b.canRestoreWeb(Policy(),true,false))
        assertFalse(b.canRestoreWeb(Policy(),false,true))
        assertFalse(b.canRestoreWeb(web,false,false))
    }
    @Test fun rejectsDamageAndUnknownVersion(){
        val x=bytes(b)
        for(i in listOf(0,4,8,x.lastIndex)){
            val y=x.clone()
            y[i]=(y[i].toInt() xor 32).toByte()
            assertTrue(runCatching{Backup.read(y.inputStream())}.isFailure)
        }
        for(y in listOf(x.copyOf(12),x+byteArrayOf(1))){
            assertTrue(runCatching{Backup.read(y.inputStream())}.isFailure)
        }
    }
    @Test fun invalidSettings(){
        assertTrue(runCatching{bytes(b.copy(rules=listOf(rule,rule)))}.isFailure)
        assertTrue(runCatching{bytes(b.copy(web=web.copy(exceptions=setOf("com"))))}.isFailure)
    }
}
