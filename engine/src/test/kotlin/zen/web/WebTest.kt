package zen.web
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer

class WebTest {
    private fun table(vararg names:String)=Table(ByteBuffer.wrap((names.sorted().joinToString("\n")+"\n").toByteArray()))
    private val custom=Policy(setOf(Category.CUSTOM),setOf("example.org"),setOf("docs.example.org"))
    @Test fun canonical(){
        assertEquals("xn--bcher-kva.example",Domains.normalize("Bücher.example."))
        assertEquals("example.org",Domains.normalize(" Example.ORG "))
    }
    @Test fun rejectInvalid(){
        for(x in listOf("localhost","co.uk","github.io","foo/bar.org","https://example.org","127.0.0.1","*.example.org","a..com","-b.com","a.com:80"))assertNull(x,Domains.normalize(x))
    }
    @Test fun boundaries(){
        assertTrue(custom.denied("EXAMPLE.ORG.",emptyMap()))
        assertTrue(custom.denied("x.y.example.org",emptyMap()))
        assertFalse(custom.denied("notexample.org",emptyMap()))
        assertFalse(custom.denied("example.org.other",emptyMap()))
    }
    @Test fun exceptions(){
        assertFalse(custom.denied("a.docs.example.org",emptyMap()))
        assertTrue(custom.denied("docs2.example.org",emptyMap()))
    }
    @Test fun social(){
        assertTrue(Policy(setOf(Category.SOCIAL)).denied("m.instagram.com",emptyMap()))
        assertFalse(Policy().denied("m.instagram.com",emptyMap()))
    }
    @Test fun categories(){
        for(c in listOf(Category.ADULT,Category.BET,Category.RISK)){
            val feeds=mapOf(c to listOf(table("deny.example","github.io","com","example.com")))
            val p=Policy(setOf(c))
            assertTrue(p.denied("one.deny.example",feeds))
            assertFalse(Policy().denied("one.deny.example",feeds))
            assertFalse(p.denied("safe.github.io",feeds))
            assertFalse(p.denied("safe.example.com",feeds))
        }
    }
    @Test fun sortedIndex(){
        val names=(0..999).map { "prefix$it.example" }
        val t=table(*names.toTypedArray())
        for(s in names){assertTrue(s in t);assertFalse((s+"x") in t)}
        assertFalse("a" in t);assertFalse("zz" in t)
    }
    private fun packet(type:Int=1):ByteArray {
        val b=ByteArray(57)
        b[0]=69;b[3]=57;b[9]=17;b[12]=10;b[15]=1;b[16]=10;b[17]=111;b[18]=42;b[19]=2
        b[20]=12;b[21]=3;b[23]=53;b[25]=37;b[28]=45;b[30]=1;b[33]=1
        byteArrayOf(7).copyInto(b,40);"example".toByteArray().copyInto(b,41)
        b[48]=3;"org".toByteArray().copyInto(b,49);b[54]=type.toByte();b[56]=1
        return b
    }
    @Test fun aAndAaaa(){
        for(type in listOf(1,28)){
            val b=packet(type);val q=Dns.parse(b,b.size)!!
            assertEquals("example.org",q.name)
            val reply=q.errorPacket(3)
            assertEquals(3,reply[31].toInt() and 15)
            assertEquals(53,reply[21].toInt());assertEquals(45,reply[28].toInt())
            assertArrayEquals(b.copyOfRange(12,16),reply.copyOfRange(16,20))
        }
    }
    @Test fun malformed(){
        val b=packet()
        for(i in 0 until b.size)assertNull(Dns.parse(b,i))
        b[40]=64;assertNull(Dns.parse(b,b.size))
        val t=packet();t[9]=6;assertNull(Dns.parse(t,t.size))
    }
    @Test fun relayAndAlias(){
        val q=Dns.parse(packet(),57)!!
        val answer=q.query.clone().apply {this[2]=0x81.toByte();this[0]=0}
        assertEquals(45,q.answer(answer){false}[28].toInt())
        val alias=answer+byteArrayOf(-64,12,0,5,0,1,0,0,0,1,0,6,3,102,111,111,-64,12)
        alias[7]=1
        assertEquals(3,q.answer(alias){it=="foo.example.org"}[31].toInt() and 15)
        assertEquals(0,q.answer(alias){false}[31].toInt() and 15)
        assertEquals(2,q.answer(byteArrayOf()){false}[31].toInt() and 15)
    }

    @Test fun responseBoundsAndOriginalId(){
        val q=Dns.parse(packet(),57)!!
        val a=q.query.clone().apply {this[2]=0x81.toByte();this[0]=4;this[7]=1}
        val rr=byteArrayOf(-64,12,0,1,0,1,0,0,0,1,0,4,1,2,3,4)
        val valid=a+rr
        fun code(b:ByteArray)=q.answer(b){false}[31].toInt() and 15
        assertEquals(0,code(valid))
        assertEquals(45,q.answer(valid){false}[28].toInt())
        assertEquals(4,valid[0].toInt())
        assertEquals(2,code(a+rr.apply{this[11]=3}))
        assertEquals(2,code(valid.clone().apply{this[9]=1}))
        assertEquals(2,code(valid.clone().apply{this[11]=1}))
        assertEquals(2,code(valid.clone().apply{this[2]=0x89.toByte()}))
        assertEquals(0,code(valid.clone().apply{this[11]=1}+byteArrayOf(0,0,41,4,0,0,0,0,0,0,0)))
    }
    @Test fun adsCache(){
        val d=Decisions()
        val p=Policy(setOf(Category.ADS))
        val f=mapOf(Category.ADS to listOf(table("ads.example")))
        assertTrue(d.denied("a.ads.example",p,f,1))
        assertTrue(d.denied("a.ads.example",p,f,2))
        assertFalse(d.denied("a.ads.example",p.copy(exceptions=setOf("ads.example")),f,3))
        assertTrue(d.denied("a.ads.example",p,f,4))
        assertFalse(d.denied("a.ads.example",p,emptyMap(),5))
        assertFalse(d.denied("a.ads.example",Policy(),f,6))
    }
    @Test fun combined(){
        val p=Policy(setOf(Category.SOCIAL,Category.ADS,Category.CUSTOM),setOf("example.org"),setOf("safe.example.org"))
        val f=mapOf(Category.ADS to listOf(table("ads.example","ads.safe.example.org")))
        assertNull(p.reason("ads.safe.example.org",f))
        assertEquals(Category.CUSTOM,p.reason("example.org",f))
        assertEquals(Category.ADS,p.reason("ads.example",f))
        assertEquals(Category.SOCIAL,p.reason("www.instagram.com",f))
    }
}
