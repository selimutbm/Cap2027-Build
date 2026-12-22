package org.example.focus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle

/** Separate, ephemeral task. Finish exposes the previous task without relaunching it. */
class PauseActivity : ComponentActivity() {
    private val coordinator get()=(application as ZenApplication).coordinator
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val bars=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle=bars,navigationBarStyle=bars)
        if(!coordinator.attachPause(this,intent.getStringExtra("gate"))) {
            finishAndRemoveTask()
            return
        }
        onBackPressedDispatcher.addCallback(this,object:OnBackPressedCallback(true){
            override fun handleOnBackPressed(){coordinator.backFromPause(this@PauseActivity)}
        })
    }
    override fun onStop(){
        super.onStop()
        coordinator.pauseStopped(this)
    }
}
