package zen

enum class TimeScale(val seconds:Int,val title:String){
    SECOND(1,"Seconds"),MINUTE(60,"Minutes"),HOUR(3600,"Hours"),DAY(86400,"Days")
}
enum class DurationKind(val minimum:Int,val maximum:Int,val optional:Boolean=false) {
    WAIT(0,86400),ACCESS(1,86400,true),DAILY(60,86400,true),UNLOCK(10,604800);
    val scales get()=TimeScale.values().filter {
        (this!=DAILY || it!=TimeScale.SECOND) && (this==UNLOCK || it!=TimeScale.DAY)
    }
    fun best(seconds:Int)=scales.lastOrNull { seconds>0 && seconds%it.seconds==0 }?:scales.first()
    fun range(unit:TimeScale)=((minimum+unit.seconds-1)/unit.seconds)..(maximum/unit.seconds)
    fun convert(value:Int,unit:TimeScale):Int{
        require(unit in scales && value in range(unit))
        return value*unit.seconds
    }
}
fun completionAlpha(elapsed:Long):Int = if(elapsed !in 0L..360L)0 else
    (124*kotlin.math.sin(Math.PI*elapsed/360)).toInt()
