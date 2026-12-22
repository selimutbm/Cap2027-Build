package org.example.focus

import android.net.Uri
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.*
import zen.*

@Composable internal fun HistoryImport(d:Dashboard){
    val app=LocalContext.current.applicationContext as ZenApplication
    val jobs=rememberCoroutineScope()
    var uri by remember { mutableStateOf<Uri?>(null) }
    var pass by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<Pair<Transfer,Set<String>>?>(null) }
    var busy by remember { mutableStateOf(false) }
    val web by Web.state.collectAsState()
    fun tell(s:String)=Toast.makeText(app,s,Toast.LENGTH_LONG).show()
    val open=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){ result ->
        if(result.resultCode==android.app.Activity.RESULT_OK)uri=result.data?.data?.takeIf { it.scheme=="content" }
    }
    OutlinedButton(enabled=!busy && canTransfer(d),onClick={
        runCatching {open.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .putExtra(Intent.EXTRA_LOCAL_ONLY,true).setType("*/*"))}.onFailure {tell("File picker unavailable")}
    }){Text("Import encrypted history")}
    d.cutover?.let {Text("Imported · $it")}
    uri?.let { path ->
        AlertDialog(onDismissRequest={uri=null;pass=""},title={Text("Open transfer")},text={
            OutlinedTextField(pass,{pass=it.take(128)},singleLine=true,label={Text("Transfer passphrase")},visualTransformation=PasswordVisualTransformation())
        },dismissButton={TextButton(onClick={uri=null;pass=""}){Text("Cancel")}},
        confirmButton={ TextButton(enabled=pass.length>=12 && !busy,onClick={
            val secret=pass.toCharArray()
            uri=null;pass="";busy=true
            jobs.launch{
                try{
                    preview=withContext(Dispatchers.IO){
                        val data=requireNotNull(app.contentResolver.openInputStream(path)).use { Transfer.open(it,secret) }
                        require(data.at<=System.currentTimeMillis())
                        data to app.apps().filterNot {it.protected}.map {it.pkg}.toSet()
                    }
                }catch(e:Exception){tell("Wrong passphrase, invalid file or future date")}
                finally{secret.fill(' ');busy=false}
            }
        }){Text("Preview")} })
    }
    preview?.let { (t,apps) ->
        val b=t.settings
        val rulesMatch=t.matches(d.config)
        val filtersMatch=web.policy==b.web
        val empty=d.cutover==null && d.history.rows.isEmpty() && d.totals.attempts==0L
        val ready=canTransfer(d) && !busy
        AlertDialog(onDismissRequest={preview=null},title={Text("Transfer from ${t.source}")},text={
            Column(Modifier.verticalScroll(rememberScrollState())){
                Text("Cutover · ${java.util.Date(t.at)}\n${b.rules.size} rules · ${b.web.enabled.size} filters · ${b.web.custom.size} domains · ${b.web.exceptions.size} exceptions")
                Text("${t.days.size} daily rows · ${t.logs.size} recent events · ${t.spans.size} projection intervals. No grants. Protection stays off.")
                Text("Confirm sections separately. Completed steps are kept if you cancel. Only restore your own file.")
                if(!rulesMatch){
                    if(!b.canRestoreRules(d.config,false,apps))Text("Rules conflict or apps unavailable. Nothing will be replaced.")
                    else OutlinedButton(enabled=ready,onClick={
                        busy=true
                        jobs.launch {
                            try{
                                val current=withContext(Dispatchers.IO){app.apps().filterNot {it.protected}.map {it.pkg}.toSet()}
                                if(!app.coordinator.restoreRules(b,current))tell("Rules unchanged")
                            }catch(e:Exception){tell("Rules unavailable")}
                            finally{busy=false}
                        }
                    }){Text("Import rules")}
                }
                if(!filtersMatch){
                    if(web.policy!=zen.web.Policy())Text("Existing web settings kept. Review differences manually.")
                    else OutlinedButton(enabled=ready,onClick={if(!Web.restore(b))tell("Web filters unchanged")}){Text("Import web filters")}
                }
                if(!empty)Text("Protection history already exists. Counters will not be overwritten.")
                else if(rulesMatch)OutlinedButton(enabled=ready,onClick={
                    if(app.coordinator.importHistory(t))preview=null else tell("History unchanged. Check protections and wait for saves.")
                }){Text("Import counters and history")}
            }
        },confirmButton={TextButton(onClick={preview=null}){Text("Close")}})
    }
}
