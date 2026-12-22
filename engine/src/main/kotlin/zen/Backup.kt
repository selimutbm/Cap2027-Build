package zen

import java.io.*
import java.security.MessageDigest
import java.util.UUID
import zen.web.*

/** Only ordinary settings. No runtime, switch, credential, commitment or grant fields. */
data class Backup(val rules:List<Rule>,val web:Policy) {
    companion object {
        private const val MAGIC=0x5a454e31 // ZEN1
        private const val CAP=1024*1024
        private fun digest(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes)
        private fun DataInputStream.flag()=readUnsignedByte().also { require(it<=1) }==1
        private fun <T> DataInputStream.rows(max:Int,item:()->T):List<T> =
            List(readInt().also { require(it in 0..max) }) { item() }
        private fun DataInputStream.strings(max:Int):Set<String> {
            val items=rows(max){ readUTF() }
            return items.toSet().also { require(it.size==items.size) }
        }
        fun read(input:InputStream):Backup {
            val stream=DataInputStream(input.buffered())
            require(stream.readInt()==MAGIC)
            val bytes=ByteArray(stream.readInt().also {require(it in 1..CAP)})
            stream.readFully(bytes)
            val sum=ByteArray(32)
            stream.readFully(sum)
            require(stream.read()==-1 && MessageDigest.isEqual(sum,digest(bytes)))
            return with(DataInputStream(ByteArrayInputStream(bytes))) {
                val rules=rows(200) {
                    Rule(readUTF(),readUTF(),strings(500),flag(),readInt(),
                        if(flag())readInt() else null,readInt(),readInt(),readInt(),
                        readInt(),readInt(),flag(),rows(100) {
                            BlockPeriod(readInt(),readInt(),readInt(),flag(),readUTF())
                        })
                }
                val web=Policy(strings(Category.values().size).map { Category.valueOf(it) }.toSet(),
                    strings(1000),strings(1000))
                require(read()==-1)
                Backup(rules,web).also { it.validate() }
            }
        }
    }

    private fun validate() {
        Config(rules)
        require(rules.size<=200 && web.custom.size<=1000 && web.exceptions.size<=1000)
        require((web.custom+web.exceptions).all { it.length<=253 && Domains.normalize(it)==it })
        fun safe(s:String)=s.length<=100 && s.none { it.isISOControl() }
        for(r in rules){
            require(UUID.fromString(r.id).toString()==r.id && safe(r.name))
            require(r.apps.size<=500 && r.apps.all { it.length in 1..255 && it.none(Char::isISOControl) })
            require(r.periods.size<=100 && r.periods.all { safe(it.name) })
        }
    }
    fun write(output:OutputStream) {
        validate()
        val buffer=ByteArrayOutputStream()
        with(DataOutputStream(buffer)){
            fun strings(items:Collection<String>){
                writeInt(items.size)
                items.forEach { writeUTF(it) }
            }
            writeInt(rules.size)
            for(r in rules){
                writeUTF(r.id);writeUTF(r.name);strings(r.apps);writeBoolean(r.enabled)
                writeInt(r.waitSeconds);writeBoolean(r.allowSeconds!=null)
                r.allowSeconds?.let {writeInt(it)}
                writeInt(r.opens);writeInt(r.minutes);writeInt(r.days)
                writeInt(r.start);writeInt(r.end);writeBoolean(r.strict)
                writeInt(r.periods.size)
                for(b in r.periods) {
                    writeInt(b.start);writeInt(b.end);writeInt(b.days);writeBoolean(b.enabled);writeUTF(b.name)
                }
                require(buffer.size()<=CAP)
            }
            strings(web.enabled.map {it.name});strings(web.custom);strings(web.exceptions)
        }
        val payload=buffer.toByteArray()
        require(payload.size<=CAP)
        with(DataOutputStream(output)) {
            writeInt(MAGIC);writeInt(payload.size);write(payload);write(digest(payload));flush()
        }
    }
    fun canRestoreRules(current:Config,locked:Boolean,selectable:Set<String>) =
        !locked && current==Config() && rules.isNotEmpty() && rules.all { selectable.containsAll(it.apps) }
    fun canRestoreWeb(current:Policy,locked:Boolean,running:Boolean) =
        !locked && !running && current==Policy() && web!=Policy()
}
