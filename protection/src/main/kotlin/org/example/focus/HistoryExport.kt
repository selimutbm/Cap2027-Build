package org.example.focus

import android.net.Uri
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.*
import zen.*

internal fun canTransfer(d:Dashboard)=d.ready && !d.running && !d.config.enabled &&
    !Web.state.value.requested && Web.live==null && Strict.scope==null && Strict.pendingRules==0

@Composable internal fun HistoryExport(d:Dashboard,source:String){
    val app=LocalContext.current.applicationContext as ZenApplication
    val jobs=rememberCoroutineScope()
    var target by remember { mutableStateOf<Uri?>(null) }
    var pass by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun clear(){ pass=""; repeat=""; target=null }
    fun tell(s:String)=Toast.makeText(app,s,Toast.LENGTH_LONG).show()
    val file=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){ result ->
        if(result.resultCode==android.app.Activity.RESULT_OK)target=result.data?.data?.takeIf { it.scheme=="content" }
    }
    OutlinedButton(enabled=!busy && canTransfer(d),onClick={
        runCatching {file.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .putExtra(Intent.EXTRA_LOCAL_ONLY,true).putExtra(Intent.EXTRA_TITLE,"$source-history.zhi")
            .setType("application/octet-stream"))}.onFailure {tell("File picker unavailable")}
    }){Text("Export encrypted history")}
    if(!canTransfer(d))Text("Finish Strict Mode and turn both protections off before transfer.")
    target?.let { uri ->
        AlertDialog(onDismissRequest={clear()},title={Text("Private transfer")},text={ Column {
            Text("Rules, web filters, daily counters, projection intervals and recent events. No PIN or active session. Use a unique passphrase of 12+ characters.")
            OutlinedTextField(pass,{pass=it.take(128)},singleLine=true,label={Text("Transfer passphrase")},visualTransformation=PasswordVisualTransformation())
            OutlinedTextField(repeat,{repeat=it.take(128)},singleLine=true,label={Text("Confirm passphrase")},visualTransformation=PasswordVisualTransformation())
        }},dismissButton={TextButton(onClick={clear()}){Text("Cancel")}},
        confirmButton={ TextButton(enabled=pass.length>=12 && pass==repeat && !busy,onClick={
            val current=app.coordinator.ui.value
            if(!canTransfer(current)){clear();tell("Transfer unavailable");return@TextButton}
            val secret=pass.toCharArray()
            clear();busy=true
            val cutoff=System.currentTimeMillis()
            val policy=Web.state.value.policy
            jobs.launch {
                try{
                    withContext(Dispatchers.IO){
                        val t=current.totals
                        val snapshot=Transfer(source,cutoff,Backup(current.config.rules,policy),
                            listOf(t.attempts,t.interventions,t.accepted,t.abandoned),current.history.rows,
                            current.history.projections,current.events.map {LegacyEvent(it.time,it.kind,it.via,it.latency)})
                        requireNotNull(app.contentResolver.openOutputStream(uri,"wt")).use { snapshot.seal(it,secret) }
                    }
                    tell("Encrypted transfer saved")
                }catch(e:Exception){tell("Export failed. Discard the incomplete file.")}
                finally{secret.fill(' ');busy=false}
            }
        }){Text("Export")} })
    }
}
