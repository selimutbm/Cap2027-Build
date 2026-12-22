package zen.web

private fun ByteArray.u(i:Int)=this[i].toInt() and 255
private fun ByteArray.word(i:Int)=u(i)*256+u(i+1)
private fun ByteArray.put(i:Int,v:Int){this[i]=(v ushr 8).toByte();this[i+1]=v.toByte()}

class Dns private constructor(val name:String,val query:ByteArray,private val end:Int,private val ip:ByteArray) {
    companion object {
        const val MTU=16384
        private val server=byteArrayOf(10,111,42,2)
        // The VPN routes this single IPv4 host only. AAAA questions use the same path.
        fun parse(b:ByteArray,size:Int):Dns?=runCatching {
            require(size in 45..MTU && b.u(0)==69 && b.word(2)==size && b.u(9)==17)
            require((b.word(6) and 0x3fff)==0 && b.word(22)==53 && b.word(24)==size-20)
            require(server.indices.all { b[16+it]==server[it] })
            val q=b.copyOfRange(28,size)
            require(q.word(4)==1 && (q.u(2) and 0xf8)==0 && q.word(6)==0 && q.word(8)==0)
            val (host,p)=readName(q,12,false)
            require(host.isNotEmpty() && q.word(p+2)==1)
            Dns(host,q,p+4,b.copyOf(28))
        }.getOrNull()

        private fun readName(b:ByteArray,start:Int,compress:Boolean):Pair<String,Int> {
            var p=start
            var after=-1
            val out=StringBuilder()
            repeat(128) {
                val n=b.u(p++)
                when {
                    n==0 -> return out.toString().lowercase() to if(after<0)p else after
                    compress && n>=192 -> {
                        if(after<0)after=p+1
                        val target=(n and 63)*256+b.u(p)
                        require(target in 12 until p-1)
                        p=target
                    }
                    else -> {
                        require(n<=63 && p+n<=b.size)
                        if(out.isNotEmpty())out.append('.')
                        repeat(n){
                            val c=b.u(p++)
                            require(c in 33..126 && c!=46)
                            out.append(c.toChar())
                        }
                        require(out.length<=253)
                    }
                }
            }
            error("Invalid DNS name")
        }
    }
    fun errorPacket(code:Int):ByteArray {
        val d=query.copyOf(end)
        d.put(2,0x8080 or (query.word(2) and 0x0110) or code)
        d.fill(0,6,12)
        return packet(d)
    }
    fun answer(raw:ByteArray,blocked:(String)->Boolean):ByteArray=runCatching {
        require(raw.size in 12..MTU-28 && raw.word(4)==1 && (raw.u(2) and 0xf8)==0x80 && (raw.u(3) and 0x40)==0)
        val (q,p)=readName(raw,12,true)
        require(q==name && raw.word(p)==query.word(end-4) && raw.word(p+2)==1)
        var off=p+4
        repeat(raw.word(6)){
            val (owner,pos)=readName(raw,off,true)
            val type=raw.word(pos)
            val next=pos+10+raw.word(pos+8)
            require(next<=raw.size)
            if(raw.word(pos+2)==1)when(type){
                1 -> require(next==pos+14)
                28 -> require(next==pos+26)
            }
            if(owner!=name && blocked(owner))return errorPacket(3)
            if(type==5 || type==39 || type==64 || type==65) {
                val ptr=pos+10+if(type>=64)2 else 0
                val (alias,stop)=readName(raw,ptr,true)
                require(if(type>=64)stop<=next else stop==next)
                if(alias.isNotEmpty() && blocked(alias))return errorPacket(3)
            }
            off=next
        }
        repeat(raw.word(8)+raw.word(10)){
            val (_,pos)=readName(raw,off,true)
            off=pos+10+raw.word(pos+8)
            require(off<=raw.size)
        }
        // packet() already copies the payload into the IPv4/UDP frame.
        packet(raw).apply { put(28,query.word(0)) }
    }.getOrElse { errorPacket(2) }

    private fun packet(payload:ByteArray):ByteArray {
        val out=ByteArray(payload.size+28)
        out[0]=69
        out.put(2,out.size)
        out[8]=64;out[9]=17
        ip.copyInto(out,12,16,20)
        ip.copyInto(out,16,12,16)
        out.put(20,53);out.put(22,ip.word(20));out.put(24,payload.size+8)
        var sum=0
        for(i in 0..18 step 2)sum+=out.word(i)
        while(sum>65535)sum=(sum and 65535)+(sum ushr 16)
        out.put(10,sum.inv())
        payload.copyInto(out,28)
        return out
    }
}
