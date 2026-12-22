package zen

import java.io.*
import java.security.SecureRandom
import java.time.LocalDate
import javax.crypto.*
import javax.crypto.spec.*

data class LegacyEvent(val wall:Long,val kind:String,val via:String,val latency:Long)

/** Allow-listed payload. No lease, clock anchor, active flag, credentials or admin state. */
data class Transfer(val source:String,val at:Long,val settings:Backup,val totals:List<Long>,
    val days:List<Daily>,val spans:List<ProjectionSpan>,val logs:List<LegacyEvent>) {
    fun matches(c:Config) = !c.enabled && settings.rules==c.rules.map { it.copy(schedules=it.periods) }
    init {
        require(source in setOf("Zen2027","Cap2027") && at>0)
        require(totals.size==4 && totals.all { it in 0..1000000000L })
        require(days.size<=50000 && days.distinctBy { it.day to it.key }.size==days.size)
        require(days.all { it.day.year in 2000..2200 && it.key.length in 1..270 &&
            it.key.none(Char::isISOControl) && it.millis in 0..172800000L &&
            it.excludedMillis in 0..it.millis && it.opens in 0..1000000 && it.left in 0..1000000 })
        require(spans.size<=20000 && spans.all { it.start>0 && it.end<=at })
        require(logs.size<=120 && logs.all { it.wall>0 && it.kind.length<=120 && it.via.length<=80 &&
            it.kind.none(Char::isISOControl) && it.via.none(Char::isISOControl) })
    }

    private fun payload():ByteArray {
        val out=ByteArrayOutputStream()
        with(DataOutputStream(out)) {
            writeUTF(source);writeLong(at)
            val b=ByteArrayOutputStream().also {settings.write(it)}.toByteArray()
            writeInt(b.size);write(b)
            totals.forEach { writeLong(it) }
            writeInt(days.size)
            days.forEach {
                writeLong(it.day.toEpochDay());writeUTF(it.key);writeLong(it.millis)
                writeInt(it.opens);writeInt(it.left);writeLong(it.excludedMillis)
                require(out.size()<=LIMIT)
            }
            writeInt(spans.size)
            spans.forEach { writeLong(it.start);writeLong(it.end) }
            writeInt(logs.size)
            logs.forEach { writeLong(it.wall);writeUTF(it.kind);writeUTF(it.via);writeLong(it.latency) }
        }
        return out.toByteArray().also { require(it.size<=LIMIT) }
    }

    fun seal(output:OutputStream,password:CharArray) {
        val rng=SecureRandom()
        val salt=ByteArray(16).also(rng::nextBytes)
        val nonce=ByteArray(12).also(rng::nextBytes)
        val sealed=cipher(Cipher.ENCRYPT_MODE,password,salt,nonce).doFinal(payload())
        with(DataOutputStream(output)) {
            writeInt(MAGIC);write(salt);write(nonce);writeInt(sealed.size);write(sealed);flush()
        }
    }
    companion object {
        private const val MAGIC=0x5a484931 // ZHI1
        private const val LIMIT=8*1024*1024
        private fun cipher(mode:Int,password:CharArray,salt:ByteArray,nonce:ByteArray):Cipher {
            require(password.size in 12..128)
            val spec=PBEKeySpec(password,salt,210000,256)
            val key=try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
                finally { spec.clearPassword() }
            return try { Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode,SecretKeySpec(key,"AES"),GCMParameterSpec(128,nonce))
                updateAAD("ZHI1".toByteArray())
            } } finally { key.fill(0) }
        }
        private fun DataInputStream.bytes(n:Int)=ByteArray(n).also {readFully(it)}
        private fun DataInputStream.size(max:Int)=readInt().also {require(it in 0..max)}
        fun open(stream:InputStream,password:CharArray):Transfer {
            val plain=with(DataInputStream(stream.buffered())){
                require(readInt()==MAGIC)
                val c=cipher(Cipher.DECRYPT_MODE,password,bytes(16),bytes(12))
                val sealed=bytes(size(LIMIT+16));require(read()==-1)
                c.doFinal(sealed)
            }
            return with(DataInputStream(ByteArrayInputStream(plain))){
                val data=Transfer(readUTF(),readLong(),Backup.read(bytes(size(1048616)).inputStream()),
                    List(4){readLong()},
                    List(size(50000)){Daily(LocalDate.ofEpochDay(readLong()),readUTF(),readLong(),readInt(),readInt(),readLong())},
                    List(size(20000)){ProjectionSpan(readLong(),readLong())},
                    List(size(120)){LegacyEvent(readLong(),readUTF(),readUTF(),readLong())})
                require(read()==-1)
                data
            }
        }
    }
}
