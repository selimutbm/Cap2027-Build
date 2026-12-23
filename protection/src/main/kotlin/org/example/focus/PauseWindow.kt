package org.example.focus

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.view.*
import android.widget.*
import java.time.LocalDate
import zen.Config
import zen.History
import zen.Gate
import zen.presentation.*

internal class PauseWindow(private val ctx:Context) {
    private val wm=ctx.getSystemService(WindowManager::class.java)
    private var root: View?=null
    private fun dp(n:Int)=(n*ctx.resources.displayMetrics.density).toInt()
    private fun shape(color:String)=GradientDrawable().apply {
        cornerRadius=dp(18).toFloat(); setColor(Color.parseColor(color))
    }
    private var host:PauseActivity?=null
    fun owns(activity:PauseActivity)=host===activity
    val hosted get()=host!=null
    private var overlay:View?=null
    private var transfer:Runnable?=null
    private var moveIntoActivity:(()->Unit)?=null
    fun attach(activity:PauseActivity):Boolean {
        val transfer=moveIntoActivity?:return false
        if(host!=null || overlay==null)return false
        moveIntoActivity=null
        host=activity
        // Never tear down the first surface before its replacement has drawn.
        // Both views have the same gate, deadline and callbacks. Only root handles actions.
        return try {
            transfer()
            true
        } catch (_:RuntimeException) {
            root=overlay
            host=null
            false
        }
    }
    fun close() {
        moveIntoActivity=null
        root=null
        removeOverlay()
        host?.let { host=null;it.finishAndRemoveTask() }
    }
    private fun removeOverlay() {
        val v=overlay ?: return
        overlay=null
        transfer?.let { v.removeCallbacks(it) }
        transfer=null
        runCatching { wm.removeViewImmediate(v) }.onFailure { runCatching { wm.removeView(v) } }
    }
    fun show(pkg:String,gate:Gate,config:Config,history:History,accept:()->Unit,leave:()->Unit,drawn:()->Unit,
             handoff:()->Unit, feedback:(Long,Boolean,Boolean)->Boolean, label:String=ctx.label(pkg),
             icon:android.graphics.drawable.Drawable=ctx.packageManager.getApplicationIcon(pkg)) {
        if(host==null)removeOverlay()
        val frame=FrameLayout(ctx).apply {
            setBackgroundColor(Color.parseColor("#132F2A"))
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        // The opaque root paints through the gesture strip. Only the controls are inset.
        frame.setOnApplyWindowInsetsListener { view,insets ->
            if(Build.VERSION.SDK_INT>=30){
                val safe=insets.getInsets(WindowInsets.Type.systemBars() or
                    WindowInsets.Type.displayCutout() or WindowInsets.Type.mandatorySystemGestures())
                view.setPadding(safe.left,safe.top,safe.right,safe.bottom)
            }else{
                @Suppress("DEPRECATION")
                view.setPadding(insets.systemWindowInsetLeft,insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight,insets.systemWindowInsetBottom)
            }
            insets
        }
        val panel=LinearLayout(ctx).apply {
            orientation=LinearLayout.VERTICAL
            gravity=Gravity.CENTER_HORIZONTAL
            setPadding(dp(24),dp(28),dp(24),dp(28))
        }
        val scroll=ScrollView(ctx).apply { isFillViewport=false; addView(panel) }
        frame.addView(scroll,FrameLayout.LayoutParams(minOf(ctx.resources.displayMetrics.widthPixels,dp(460)),
            ViewGroup.LayoutParams.WRAP_CONTENT,Gravity.CENTER))
        fun text(value:String,size:Int,color:String,space:Int=0):TextView {
            val label=TextView(ctx).apply {
                text=value; textSize=size.toFloat(); gravity=Gravity.CENTER
                setTextColor(Color.parseColor(color)); setPadding(0,dp(space),0,0)
            }
            panel.addView(label);return label
        }
        val budget=if(gate.blockLabel!=null)null else budgetFor(gate,config,history,gate.quotaDay?:LocalDate.now())
        val access=accessSeconds(gate,budget)
        panel.addView(ImageView(ctx).apply { setImageDrawable(icon) },
            LinearLayout.LayoutParams(dp(64),dp(64)))
        text(label,26,"#FFFFFF",12).setTypeface(null,Typeface.BOLD)
        if(gate.blockLabel!=null){
            panel.addView(object:View(ctx){
                val line=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color=Color.parseColor("#DCF4AC")
                    style=Paint.Style.STROKE
                    strokeWidth=dp(3).toFloat()
                    strokeCap=Paint.Cap.ROUND
                }
                override fun onDraw(canvas:Canvas){
                    canvas.scale(width/48f,height/48f)
                    line.strokeWidth=3.2f
                    canvas.drawArc(14f,4f,34f,24f,180f,180f,false,line)
                    canvas.drawLine(14f,14f,14f,20f,line)
                    canvas.drawLine(34f,14f,34f,20f,line)
                    canvas.drawRoundRect(7f,20f,41f,44f,6f,6f,line)
                    canvas.drawLine(24f,30f,24f,34f,line)
                }
            },LinearLayout.LayoutParams(dp(46),dp(46)).apply{topMargin=dp(36)})
            text(gate.blockLabel.orEmpty(),23,"#DCF4AC",14).setTypeface(null,Typeface.BOLD)
        }
        if(budget!=null){
            val diameter=minOf(dp(210),ctx.resources.displayMetrics.widthPixels-dp(60)).coerceAtLeast(dp(120))
            val dial=FrameLayout(ctx)
            dial.addView(object:View(ctx){
                val stroke=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style=Paint.Style.STROKE
                    strokeWidth=dp(10).toFloat()
                    strokeCap=Paint.Cap.ROUND
                }
                val track=Color.parseColor("#295049")
                val leaf=Color.parseColor("#DCF4AC")
                override fun onDraw(canvas:Canvas){
                    val pad=stroke.strokeWidth/2+1f
                    stroke.color=track
                    canvas.drawCircle(width/2f,height/2f,width/2f-pad,stroke)
                    stroke.color=leaf
                    if(budget.left>0)canvas.drawArc(pad,pad,width-pad,height-pad,-90f,360f*budget.fraction,false,stroke)
                }
            },FrameLayout.LayoutParams(-1,-1))
            val center=LinearLayout(ctx).apply {
                orientation=LinearLayout.VERTICAL
                gravity=Gravity.CENTER
                addView(TextView(ctx).apply {
                    text=budget.value; gravity=Gravity.CENTER; includeFontPadding=false
                    setTextColor(Color.parseColor("#DCF4AC")); setTypeface(null,Typeface.BOLD)
                    maxLines=1
                    setAutoSizeTextTypeUniformWithConfiguration(18,60,1,android.util.TypedValue.COMPLEX_UNIT_SP)
                },LinearLayout.LayoutParams(-1,dp(76)))
                addView(TextView(ctx).apply {
                    text=budget.unit; textSize=16f; gravity=Gravity.CENTER
                    setTextColor(Color.parseColor("#C5DED3"))
                })
                setPadding(dp(20),0,dp(20),dp(8))
            }
            dial.addView(center,FrameLayout.LayoutParams(-1,-2,Gravity.CENTER))
            panel.addView(dial,LinearLayout.LayoutParams(diameter,diameter).apply { topMargin=dp(30) })
            val name=if(budget.rule.apps.size==1)label else budget.rule.name.ifBlank {
                budget.rule.apps.take(3).joinToString(", "){ctx.label(it)}
            }
            text("$name · Daily budget",15,"#C5DED3",14)
        }
        if(gate.blockLabel==null && gate.reason!=null && !(gate.reason=="Daily time limit reached" && budget?.left==0L))
            text(gate.reason.orEmpty(),17,"#D1E6DE",20)

        if(gate.reason==null){
            val next=WaitButton(ctx,gate,access?.let { "Continue for "+duration(it) }?:"Continue") { view,time ->
                if(root===frame){
                    val visible=view.isAttachedToWindow && view.isShown && view.windowVisibility==View.VISIBLE &&
                        (host==null || view.hasWindowFocus()) && view.getGlobalVisibleRect(Rect())
                    // Android applies the live touch-intensity setting. No override flags.
                    if(feedback(time,visible,view.isHapticFeedbackEnabled)){
                        view.performHapticFeedback(if(Build.VERSION.SDK_INT>=30)HapticFeedbackConstants.CONFIRM
                            else HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
            }.apply {
                background=shape("#31584F")
                clipToOutline=true
                setOnClickListener {
                    if(root===frame && isEnabled && SystemClock.elapsedRealtime()>=gate.ready)accept()
                }
            }
            panel.addView(next,LinearLayout.LayoutParams(-1,dp(56)).apply { topMargin=dp(34) })
        }
        panel.addView(Button(ctx).apply {
            text="Go home"; isAllCaps=false; textSize=16f
            background=shape("#244A43"); setTextColor(Color.WHITE)
            setOnClickListener { if(root===frame)leave() }
        },LinearLayout.LayoutParams(-1,dp(54)).apply { topMargin=dp(if(gate.reason==null)12 else 30) })
        val params=WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.OPAQUE).apply {
                gravity=Gravity.CENTER
                title="Cap2027 pause"
                if(Build.VERSION.SDK_INT>=30) {
                    setFitInsetsTypes(0)
                    layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    @Suppress("DEPRECATION")
                    systemUiVisibility=View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                }
            }
        frame.viewTreeObserver.addOnPreDrawListener(object:ViewTreeObserver.OnPreDrawListener{
            override fun onPreDraw():Boolean {
                frame.viewTreeObserver.removeOnPreDrawListener(this)
                frame.post {
                    if(root===frame){
                        drawn()
                        if(overlay===frame)transfer?.run()
                        if(host!=null && overlay!=null)frame.postOnAnimation {
                            if(root===frame && host!=null)removeOverlay()
                        }
                    }
                }
                return true
            }
        })
        root=frame
        val activity=host
        if(activity!=null)activity.setContentView(frame) else {
            overlay=frame
            // Reuse the label and icon state only for this gate. Never share a
            // Drawable callback between two attached views.
            moveIntoActivity={
                val copy=icon.constantState?.newDrawable(ctx.resources)?.mutate()
                    ?:ctx.packageManager.getApplicationIcon(pkg)
                show(pkg,gate,config,history,accept,leave,drawn,handoff,feedback,label,copy)
            }
            wm.addView(frame,params)
            // Give the overlay its first traversal before starting the opaque task.
            // If traversal stalls, still try the activity. Both paths use one ticket.
            val task=object:Runnable {
                override fun run(){
                    if(transfer!==this || root!==frame || overlay!==frame)return
                    transfer=null
                    frame.removeCallbacks(this)
                    handoff()
                }
            }
            transfer=task
            frame.postDelayed(task,180L)
        }
    }
}
fun duration(seconds:Int):String = when {
    seconds<60 -> "${seconds}s"
    seconds%60==0 -> "${seconds/60} min"
    else -> "${seconds/60}m ${seconds%60}s"
}

/** Draw only during the live wait. The same monotonic deadline gates touch and pixels. */
private class WaitButton(ctx:Context,private val gate:Gate,private val caption:String,private val completed:(View,Long)->Unit):Button(ctx),Choreographer.FrameCallback {
    private val fill=Paint().apply { color=Color.parseColor("#DCF4AC") }
    private val glow=Paint()
    private val ink=Color.parseColor("#123831")
    private val labelPaint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
        textAlign=Paint.Align.CENTER
    }
    private var baselineY=0f
    init {
        isAllCaps=false
        text=caption
        textSize=16f
        isEnabled=SystemClock.elapsedRealtime()>=gate.ready
        stateListAnimator=null
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){
        super.onSizeChanged(w,h,oldw,oldh)
        labelPaint.textSize=minOf(textSize,h*.55f)
        val available=(w-32*resources.displayMetrics.density).coerceAtLeast(1f)
        val measured=labelPaint.measureText(caption)
        if(measured>available)labelPaint.textSize*=available/measured
        baselineY=(h-labelPaint.ascent()-labelPaint.descent())/2f
    }
    // The lifetime of the gate is tied to attachment. A transient visibility
    // change can suspend drawing, but cannot disarm the deadline.
    private val frames=Choreographer.getInstance()
    private val ui=Handler.createAsync(Looper.getMainLooper())
    private var attached=false
    private var queued=false
    private var lastDraw=gate.start
    private var lastFrame=gate.start
    private var fullDraw=false
    private var retries=0
    private val probe=Runnable { checkProgress() }

    // Only aggregate timings for the optional, local session metrics.
    private val trace=Metrics.enabled
    private var draws=0
    private var ticks=0
    private var maxDrawGap=0L
    private var maxFrameGap=0L
    private var recoveries=0
    private var enabledAt=-1L
    private var firstTouch=""
    private var hw=false
    private var submitted=0
    private var sampledAt=-1L
    private val commit=Runnable { if(attached)submitted++ }

    override fun onAttachedToWindow(){
        super.onAttachedToWindow()
        attached=true
        checkProgress()
    }

    override fun onWindowVisibilityChanged(visibility:Int){
        super.onWindowVisibilityChanged(visibility)
        if(!attached)return
        if(visibility==VISIBLE){
            ui.removeCallbacks(probe)
            checkProgress()
            invalidate()
        }else cancelFrame()
    }

    override fun onDetachedFromWindow(){
        attached=false
        cancelFrame()
        ui.removeCallbacks(probe)
        if(trace){
            if(viewTreeObserver.isAlive)viewTreeObserver.unregisterFrameCommitCallback(commit)
            Metrics.pause("waitMs=${gate.ready-gate.start} hw=$hw ticks=$ticks draws=$draws "+
                "maxFrameGapMs=$maxFrameGap maxDrawGapMs=$maxDrawGap "+
                "commits=$submitted recoveries=$recoveries enabledMs=$enabledAt full=$fullDraw "+
                "touch=${firstTouch.ifEmpty { "none" }}")
        }
        super.onDetachedFromWindow()
    }

    private fun cancelFrame(){
        if(queued)frames.removeFrameCallback(this)
        queued=false
    }

    private fun requestFrame(){
        if(!queued && attached && windowVisibility==VISIBLE && isShown){
            queued=true
            frames.postFrameCallback(this)
        }
    }

    // One asynchronous UI message while waiting, independent of vsync.
    // If drawing stalls, restart the frame request and dirty the whole overlay.
    private fun checkProgress(){
        if(!attached)return
        val now=SystemClock.elapsedRealtime()
        val left=gate.ready-now
        if(left<=0){
            finishWait(now)
            return
        }
        if(windowVisibility==VISIBLE && isShown){
            if(now-lastDraw>=160L || now-lastFrame>=160L){
                recoveries++
                cancelFrame()
                invalidate()
                rootView.invalidate()
            }
            requestFrame()
        }
        ui.postDelayed(probe,minOf(160L,left))
    }

    private fun finishWait(now:Long){
        cancelFrame()
        ui.removeCallbacks(probe)
        if(enabledAt<0)enabledAt=now-gate.start
        if(!isEnabled){
            isEnabled=true
            // Feedback is optional and cannot interrupt rendering or grant access.
            runCatching { completed(this,now) }
        }
        if(!fullDraw){
            invalidate()
            rootView.invalidate()
            if(retries++<2)ui.postDelayed(probe,160L)
        }
    }

    override fun doFrame(frameTimeNanos:Long){
        queued=false
        if(!attached)return
        val now=SystemClock.elapsedRealtime()
        if(trace){
            ticks++
            maxFrameGap=maxOf(maxFrameGap,now-lastFrame)
        }
        lastFrame=now
        if(now>=gate.ready){
            finishWait(now)
            return
        }
        if(trace && isHardwareAccelerated && now-sampledAt>=250L){
            sampledAt=now
            viewTreeObserver.unregisterFrameCommitCallback(commit)
            viewTreeObserver.registerFrameCommitCallback(commit)
        }
        requestFrame()
        invalidate()
    }

    override fun onTouchEvent(event:MotionEvent):Boolean{
        if(event.actionMasked==MotionEvent.ACTION_DOWN){
            val now=SystemClock.elapsedRealtime()
            if(trace && firstTouch.isEmpty()){
                firstTouch="atMs=${now-gate.start},drawAgeMs=${now-lastDraw},enabled=$isEnabled"
            }
            if(attached && !isEnabled && now>=gate.ready)finishWait(now)
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas:Canvas){
        val now=SystemClock.elapsedRealtime()
        val ready=now>=gate.ready
        if(trace && !fullDraw){
            draws++
            hw=canvas.isHardwareAccelerated
            maxDrawGap=maxOf(maxDrawGap,now-lastDraw)
        }
        lastDraw=now
        fullDraw=ready
        if(ready && isEnabled)ui.removeCallbacks(probe)
        val edge=if(ready)width.toFloat() else minOf(width-1f,width*waitFraction(gate,now))
        if(!ready){
            labelPaint.color=Color.WHITE
            canvas.drawText(caption,width/2f,baselineY,labelPaint)
        }
        if(edge>0f){
            canvas.save()
            canvas.clipRect(0f,0f,edge,height.toFloat())
            canvas.drawRect(0f,0f,width.toFloat(),height.toFloat(),fill)
            // A single luminance pulse anchored to the deadline, even after reattachment.
            if(ready && gate.ready>gate.start && now-gate.ready<360 && android.animation.ValueAnimator.areAnimatorsEnabled()){
                glow.color=Color.argb(zen.completionAlpha(now-gate.ready),255,255,255)
                canvas.drawRect(0f,0f,width.toFloat(),height.toFloat(),glow)
                postInvalidateOnAnimation()
            }
            labelPaint.color=ink
            canvas.drawText(caption,width/2f,baselineY,labelPaint)
            canvas.restore()
        }
    }
}
