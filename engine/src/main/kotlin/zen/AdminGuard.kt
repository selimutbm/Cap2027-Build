package zen

enum class AdminAction { SET, REUSE, CHANGE, CLEAR, REMOVE, RECOVER, CANCEL, RESET }

object AdminGuard {
    fun valid(code:String,repeat:String)=code.length in 6..12 && code.all { it in '0'..'9' } && code==repeat

    fun cooldown(errors:Int):Long=when(errors){
        in 0..2 -> 0L
        in 3..8 -> 5000L shl (errors-3)
        else -> 300000L
    }

    fun recovery(now:Anchor,strict:Commitment?)=Commitment(
        ScopeLock(emptySet()),strict?.delay?:0L,strict?.minimum?:0L,
        strict?.origin?:now,now,true
    )
    fun allowed(action:AdminAction,hasPin:Boolean,locked:Boolean,verified:Boolean,ready:Boolean)=when(action){
        AdminAction.SET -> !hasPin
        AdminAction.REUSE -> !hasPin && locked && verified
        AdminAction.REMOVE -> !locked && (!hasPin || verified)
        AdminAction.CHANGE,AdminAction.CLEAR -> !locked && hasPin && verified
        AdminAction.RESET -> !locked && hasPin && ready
        AdminAction.CANCEL,AdminAction.RECOVER -> hasPin
    }
}
