package org.example.focus

import android.app.Activity
import android.net.VpnService
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import zen.web.*
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.*
import zen.*
import java.text.SimpleDateFormat
import java.util.*

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge

private val French=staticCompositionLocalOf{false}
@Composable internal fun uiWord(label:String):String {
    if(!French.current)return label
    return when(label){
        "Show details"->"Détails"
        "Hide details"->"Réduire"
        "Ends the following day"->"Fin le lendemain"
        "Off"->"Inactif"
        "On"->"Actif"
        "day"->"jour"
        "left"->"restantes"
        "From"->"De"
        "Until"->"À"
        "All day"->"Toute la journée"
        "Same day"->"Même jour"
        "Every day"->"Tous les jours"
        "Weekdays"->"En semaine"
        "Weekends"->"Week-end"
        "Delete"->"Supprimer"
        "Confirm deletion"->"Confirmer la suppression"
        "Delete schedule"->"Supprimer la plage"
        "Granted"->"Accordé"
        "Review"->"Vérifier"
        "Remove"->"Retirer"
        "Add"->"Ajouter"
        "Domain"->"Domaine"
        "Filter lists"->"Listes de filtrage"
        "Weekly · charging & unmetered"->"Chaque semaine, en charge sur réseau non facturé"
        "Update lists"->"Mettre à jour"
        "Updated"->"Mise à jour"
        "Bundled · Block List Project"->"Intégrées · Block List Project"
        "Includes subdomains."->"Sous-domaines inclus."
        "Overrides blocks for this domain and subdomains."->"Autorise aussi les sous-domaines."
        "Six lists from GitHub · about 86 MB. Social domains ship with the app."->"Six listes · environ 86 Mo. Liste sociale incluse."
        "Enter a domain only, without a scheme, port or path."->"Saisir uniquement le nom de domaine."
        "Select a category, then switch on Web protection."->"Choisir au moins un filtre."
        "Set earliest unlock"->"Fixer une date minimale"
        "Clear date"->"Effacer la date"
        "Rules & membership"->"Règles et applications"
        "Opening delay"->"Délai d’ouverture"
        "Allowed duration"->"Durée d’accès"
        "Days, hours & full block"->"Jours, horaires et blocages"
        "All rules, including new ones"->"Toutes les règles, même futures"
        "Optional PIN"->"PIN facultatif"
        "6–12 digits"->"6 à 12 chiffres"
        "Repeat PIN"->"Confirmer le PIN"
        "Enable Strict Mode"->"Activer Strict Mode"
        "Enable"->"Activer"
        "Enable local DNS filtering?"->"Activer le filtrage DNS local ?"
        "Change PIN"->"Modifier le PIN"
        "Remove admin access"->"Retirer les droits"
        "Checking…"->"Vérification…"
        "The VPN switch is protected. Locking a category also protects exceptions."->"Le verrou protège le VPN et les exceptions des filtres sélectionnés."
        "Usage events · screen on only"->"Suivi uniquement écran allumé"
        "Engine"->"Moteur"
        "Running"->"Actif"
        "Stopped"->"Arrêté"
        "All sessions"->"Toutes les sessions"
        "Attempts"->"Tentatives"
        "Allowed"->"Autorisées"
        "Abandoned"->"Abandons"
        "No active schedules"->"Aucun horaire actif"
        "Up to 9999 openings."->"9 999 ouvertures maximum."
        "Usage detects app changes. Display access shows the pause."->"Les accès permettent de détecter les applications et d’afficher la pause."
        "Stop other blockers before enabling protection."->"Désactiver les autres bloqueurs avant de commencer."
        "Uses Android’s VPN slot. Allowed lookups use your network DNS. No browsing history is saved. Encrypted browser DNS may bypass filtering. Do not enable “Block connections without VPN” for this DNS-only tunnel."->"Utilise le VPN Android et le DNS du réseau. Aucun historique de navigation. Un DNS chiffré peut contourner le filtre. Laisser « Bloquer les connexions sans VPN » désactivé."
        "You or a trusted person can set it. Recovery takes at least 24 hours and respects the minimum end."->"Le PIN peut être confié à un proche. Récupération après 24 h minimum et après la date fixée."
        "Signal to first frame"->"Délai d’affichage"
        "Stop app protection"->"Arrêter la protection"
        "Always removable in Settings → Device admin apps."->"Révocable dans Paramètres → Applications d’administration."
        "Back"->"Retour"
        "Settings"->"Réglages"
        "New rule"->"Nouvelle règle"
        "Blocked"->"Bloqué"
        "Limit reached"->"Limite atteinte"
        "Outside hours"->"Hors plage"
        "Unlock pending"->"En attente"
        "Global daily limit"->"Plafond quotidien"
        "App protection"->"Protection"
        "Scheduled blocking"->"Blocages horaires"
        "Add schedule"->"Ajouter une plage"
        "Edit schedule"->"Modifier la plage"
        "Custom websites"->"Sites personnels"
        "Filters"->"Filtres"
        "Domains & updates"->"Domaines et mises à jour"
        "Next"->"Suivant"
        "Protected"->"Protégée"
        "Unlock delay"->"Délai de déverrouillage"
        "Advanced protection"->"Protection avancée"
        "PIN protection"->"Protection par PIN"
        "Review in Android"->"Voir dans Android"
        "Quick setup"->"Autorisations"
        "Usage data access"->"Accès aux données d’utilisation"
        "Display over other apps"->"Superposition"
        "Notifications · optional"->"Notifications facultatives"
        "Session metrics"->"Mesures de session"
        "Export report"->"Exporter le rapport"
        "Active"->"Actif"
        "Paused"->"En pause"
        "Finish setup  →"->"Accorder les accès  →"
        "Add a rule to start"->"Ajouter une règle"
        "All rules off"->"Aucune règle active"
        "Enabled"->"Activé"
        "One shared budget. Resets at midnight."->"Budget commun, remis à zéro à minuit."
        "Waiting time"->"Délai"
        "Access duration"->"Durée d’accès"
        "Daily time limit"->"Plafond quotidien"
        "Daily limits"->"Limites quotidiennes"
        "Shared daily limits"->"Limites partagées"
        "Openings"->"Ouvertures"
        "Daily limits reset at midnight."->"Remise à zéro à minuit."
        "Usual restrictions"->"Restrictions habituelles"
        "Usual hours"->"Horaires habituels"
        "All day · equal times"->"Toute la journée"
        "Name · optional"->"Nom facultatif"
        "Search apps"->"Rechercher"
        "Pick one or more. Essential apps are protected."->"Les applications essentielles sont protégées."
        "Change"->"Modifier"
        "Save rule"->"Enregistrer"
        "Delete rule"->"Supprimer"
        "Cancel"->"Annuler"
        "Done"->"Terminé"
        "No limit"->"Sans limite"
        "No wait"->"Aucun délai"
        "Hours"->"Heures"
        "Seconds"->"Secondes"
        "Days"->"Jours"
        "Web protection"->"Protection web"
        "Adult content"->"Contenu adulte"
        "Gambling"->"Jeux d’argent"
        "Malware & phishing"->"Malwares et hameçonnage"
        "Social media"->"Réseaux sociaux"
        "Ads & Trackers"->"Publicités et traqueurs"
        "Domains, exceptions & updates  ›"->"Domaines, exceptions et mises à jour  ›"
        "Focus protection"->"Protection des applications"
        "App rules"->"Règles"
        "+  New rule"->"+  Ajouter"
        else->label
    }
}
@Composable private fun english()=!French.current
private val ink:Color @Composable get()=MaterialTheme.colorScheme.onBackground
private val muted:Color @Composable get()=MaterialTheme.colorScheme.onSurfaceVariant
private val jade:Color @Composable get()=MaterialTheme.colorScheme.primary
private val paper:Color @Composable get()=MaterialTheme.colorScheme.surface
private val bg:Color @Composable get()=MaterialTheme.colorScheme.background
private val forest=Color(0xFF152C24)
private val leaf=Color(0xFFC6E7AD)
private val shape=RoundedCornerShape(24.dp)
private val light=lightColorScheme(primary=Color(0xFF216045),onPrimary=Color.White,
    background=Color(0xFFF4F6F1),surface=Color.White,onBackground=forest,onSurface=forest,
    onSurfaceVariant=Color(0xFF526C64),surfaceVariant=Color(0xFFEAF0E8),surfaceContainerHigh=Color.White,secondaryContainer=Color(0xFFDCEDDB),onSecondaryContainer=forest)
private val dark=darkColorScheme(primary=leaf,onPrimary=forest,background=Color(0xFF101915),
    surface=Color(0xFF19251F),onBackground=Color(0xFFF2F5EE),onSurface=Color(0xFFF2F5EE),
    onSurfaceVariant=Color(0xFFB3BEB3),surfaceVariant=Color(0xFF293931),surfaceContainerHigh=Color(0xFF202E27),secondaryContainer=Color(0xFF2A4336),onSecondaryContainer=leaf)

// Shared assets with the journal. The public lab deliberately omits binary fonts.
@Composable private fun JournalTheme(night:Boolean,fr:Boolean,content:@Composable ()->Unit){
    val assets=LocalContext.current.assets
    val type=remember(assets){
        fun family(file:String,fallback:FontFamily):FontFamily=runCatching {
            FontFamily(android.graphics.Typeface.createFromAsset(assets,"fonts/native/$file.ttf"))
        }.getOrDefault(fallback)
        val dm=family("dm-sans",FontFamily.SansSerif)
        val serif=family("instrument-serif",FontFamily.Serif)
        val t=Typography()
        t.copy(bodyLarge=t.bodyLarge.copy(fontFamily=dm),bodyMedium=t.bodyMedium.copy(fontFamily=dm),
            bodySmall=t.bodySmall.copy(fontFamily=dm),labelLarge=t.labelLarge.copy(fontFamily=dm),
            labelMedium=t.labelMedium.copy(fontFamily=dm),labelSmall=t.labelSmall.copy(fontFamily=dm),
            titleLarge=t.titleLarge.copy(fontFamily=serif,fontSize=32.sp,lineHeight=37.sp),
            headlineSmall=t.headlineSmall.copy(fontFamily=serif,fontSize=29.sp,lineHeight=34.sp),
            titleMedium=t.titleMedium.copy(fontFamily=dm),titleSmall=t.titleSmall.copy(fontFamily=dm))
    }
    val palette=if(night)dark else light
    MaterialTheme(colorScheme=palette.copy(secondary=palette.primary,outline=palette.onSurfaceVariant.copy(alpha=.46f),
        outlineVariant=if(night)Color(0xFF304039) else Color(0xFFDCE4DC),
        surfaceContainer=palette.surface,surfaceContainerHighest=palette.surfaceVariant,
        primaryContainer=palette.secondaryContainer,onPrimaryContainer=palette.onSecondaryContainer,
        error=if(night)Color(0xFFF3AA92) else Color(0xFF97402E)),typography=type,
        shapes=Shapes(extraSmall=RoundedCornerShape(14.dp),small=RoundedCornerShape(16.dp),
            medium=RoundedCornerShape(19.dp),large=shape,extraLarge=RoundedCornerShape(28.dp))){
        CompositionLocalProvider(French provides fr,content=content)
    }
}

private val tabs=listOf("home","goals","screen","nutrition","lift")
// Same 24-unit symbols as index.html.
private val symbols=listOf("M3.5 10.5 12 3l8.5 7.5V20H15v-6H9v6H3.5Z",
    "M5 21V3m.3 1h15l-3.2 4 3.2 4h-15","M3.5 4v16h17M7 14l4-4 3 2 5-6",
    "M4 4v5a3 3 0 0 0 6 0V4M7 4v16m12 0V4c-4 2-5 6-4 9h4",
    "M7 12h10M2 10v4M5 6.5v11M8 8v8M16 8v8M19 6.5v11M22 10v4")
@Composable private fun Glyph(data:String,tint:Color){
    val path=remember(data){androidx.core.graphics.PathParser.createPathFromPathData(data)!!.asComposePath()}
    Canvas(Modifier.size(21.dp)){
        scale(size.width/24f,Offset.Zero){ drawPath(path,tint,style=Stroke(1.7f,cap=StrokeCap.Round,join=StrokeJoin.Round)) }
    }
}
@Composable private fun JournalNav(fr:Boolean,select:(String)->Unit){
    val names=if(fr)listOf("Accueil","Objectifs","Suivi","Nutrition","Muscu") else listOf("Home","Goals","Tracking","Nutrition","Workout")
    Row(Modifier.fillMaxWidth().background(paper,RoundedCornerShape(topStart=24.dp,topEnd=24.dp))
        .navigationBarsPadding().padding(vertical=9.dp)){
        tabs.forEachIndexed{i,id->
            val chosen=id=="screen"
            val tint=if(chosen)jade else ink
            Column(Modifier.weight(1f).clip(shape).clickable{select(id)},horizontalAlignment=Alignment.CenterHorizontally){
                Box(Modifier.size(54.dp,31.dp).background(if(chosen)MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,shape),
                    contentAlignment=Alignment.Center){Glyph(symbols[i],tint)}
                Text(names[i],fontSize=12.sp,lineHeight=19.sp,color=tint,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
        }
    }
}

class MainActivity: ComponentActivity() {
    private val coordinator get()=(application as ZenApplication).coordinator
    private val jobs=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val export=registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri:Uri? ->
        if(uri!=null) {
            val text=coordinator.report()
            jobs.launch {
                val ok=withContext(Dispatchers.IO) { runCatching {
                    requireNotNull(contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use {it.write(text)}
                }.isSuccess }
                Toast.makeText(this@MainActivity,if(ok)"Log saved" else "Could not save log",Toast.LENGTH_SHORT).show()
            }
        }
    }
    private val consent=registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if(it.resultCode==Activity.RESULT_OK && VpnService.prepare(this)==null)enableWeb()
        else {Metrics.incident("VPN consent declined");Web.service.value="VPN consent declined"}
    }
    private fun enableWeb(){
        if(!Web.edit {it.copy(requested=true)})return
        Web.service.value="Starting…"
        runCatching { startForegroundService(Intent(this,WebVpn::class.java)) }.onFailure {
            Web.interrupted()
            Metrics.incident("Cannot start VPN")
            Web.service.value="Cannot start VPN"
        }
    }
    private var visibleScreen by mutableStateOf(false)
    private fun setWeb(on:Boolean){
        if(!on && Strict.scope?.web==true){Strict.deny("The VPN switch is protected.");return}
        if(!on) {
            if(!Web.edit { it.copy(requested=false) })return
            startService(Intent(this,WebVpn::class.java).setAction("web.stop"))
            return
        }
        val cm=getSystemService(ConnectivityManager::class.java)
        if(cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN)==true){
            Metrics.incident("VPN conflict")
            Web.service.value="Disconnect your other VPN first"
            return
        }
        runCatching {
            val request=VpnService.prepare(this)
            if(request!=null)consent.launch(request) else enableWeb()
        }.onFailure { Web.service.value="VPN unavailable" }
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        Web.init(this)
        enableEdgeToEdge()
        val route=intent.getStringExtra("page").orEmpty()
        val key=intent.getStringExtra("key").orEmpty()
        val fr=intent.getBooleanExtra("fr",false)
        setContent {
            val night=intent.getBooleanExtra("dark",isSystemInDarkTheme())
            SideEffect{
                val bars=androidx.core.view.WindowCompat.getInsetsController(window,window.decorView)
                bars.isAppearanceLightStatusBars=!night
                bars.isAppearanceLightNavigationBars=!night
            }
            JournalTheme(night,fr) {
                val d by coordinator.ui.collectAsState()
                var strictPage by rememberSaveable {mutableStateOf(route=="strict")}
                val notice by Strict.notice.collectAsState()
                var websites by rememberSaveable {mutableStateOf(route=="domains")}
                var settingsOpen by rememberSaveable {mutableStateOf(route=="settings")}
                var draft by remember { mutableStateOf<Rule?>(null) }
                if(notice.isNotEmpty())AlertDialog(onDismissRequest={Strict.notice.value=""},title={Text("Strict Mode")},
                    text={Text(notice+" Request an unlock to make this change.")},
                    confirmButton={TextButton(onClick={
                        Strict.notice.value=""
                        if(draft==null){settingsOpen=false;websites=false;strictPage=true}
                    }){Text(if(draft==null)"Open Strict Mode" else "OK")}},
                    dismissButton={if(draft==null)TextButton(onClick={Strict.notice.value=""}){Text(uiWord("Cancel"))}})
                var picking by remember {mutableStateOf(false)}

                val ctx=LocalContext.current
                val apps by produceState<List<Installed>>(emptyList(),picking) {
                    if(picking)value=withContext(Dispatchers.IO){ctx.apps()}
                }
                fun edit(r:Rule) {
                    draft=r
                    picking=r.apps.isEmpty()
                }
                LaunchedEffect(d.ready){
                    if(d.ready && draft==null)when(route){
                        "global"->edit(d.config.rules.find{it.global}?:globalRule(emptySet(),60))
                        "edit"->d.config.rules.find{it.id==key}?.let(::edit)?:finish()
                        "new"->edit(if(key.isNotEmpty() && ctx.isSelectable(key))fresh().copy(apps=setOf(key)) else fresh())
                        else -> Unit
                    }
                }
                val root=route in listOf("apps","web","")
                fun exitPage(){
                    if(!root || !(settingsOpen||websites||strictPage))finish()
                    else {settingsOpen=false;websites=false;strictPage=false}
                }
                fun back(){
                    if(picking && draft?.apps?.isNotEmpty()==true)picking=false
                    else {draft=null;picking=false;if(!root)exitPage()}
                }
                BackHandler(draft!=null || settingsOpen || websites || strictPage) {
                    if(draft!=null) back() else exitPage()
                }
                // Animate the navigation layer only. Do not retain a second PIN or editor tree.
                val destination=when {
                    picking -> 3
                    draft!=null -> 2
                    websites||settingsOpen||strictPage -> 1
                    else -> 0
                }
                var previous by remember { mutableIntStateOf(destination) }
                val offset=remember { Animatable(0f) }
                LaunchedEffect(destination){
                    if(destination!=previous){
                        offset.snapTo(if(destination>previous)1f else -1f)
                        previous=destination
                        offset.animateTo(0f,tween(235))
                    }
                }
                val main=root && destination==0
                Scaffold(containerColor=bg,contentWindowInsets=WindowInsets.safeDrawing,bottomBar={
                    if(main)JournalNav(fr){tab->
                        setResult(Activity.RESULT_OK,Intent().putExtra("capTab",tab))
                        finish()
                    }
                }) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).graphicsLayer {
                        translationX=offset.value*26.dp.toPx()
                        alpha=1f-kotlin.math.abs(offset.value)*.54f
                    }.padding(horizontal=20.dp)) {
                        Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                            HeaderButton(true){if(draft!=null)back() else exitPage()}
                            Text(when {
                                picking -> if(fr)"Applications" else "Choose apps"
                                draft?.global==true -> if(fr)"Plafond quotidien" else "Global daily limit"
                                draft!=null && d.config.rules.none{it.id==draft?.id} -> if(fr)"Nouvelle règle" else "New rule"
                                draft!=null -> if(fr)"Modifier la règle" else "Edit rule"
                                strictPage -> "Strict Mode"
                                websites -> if(fr)"Domaines" else "Domains"
                                route=="web" && !settingsOpen -> if(fr)"Protection web" else "Web Protection"
                                settingsOpen -> if(fr)"Réglages" else "Settings"
                                else -> if(fr)"Limites" else "App Limits"
                            },style=MaterialTheme.typography.titleLarge,letterSpacing=(-0.6).sp,
                                modifier=Modifier.weight(1f),color=ink)
                            if(main)HeaderButton(false){settingsOpen=true}
                        }
                        val r=draft
                        if(!d.ready)Text(d.status)
                        else if(r!=null) {
                            if(picking) Picker(apps,r.apps){ selected ->
                                draft=r.copy(apps=selected)
                                picking=false
                            } else Editor(r,d.config.rules.any { it.id==r.id },
                                {draft=it},{picking=true}) { saved ->
                                val rules=d.config.rules.filterNot { it.id==r.id }+listOfNotNull(saved)
                                val next=Config(rules,d.config.enabled && rules.any { it.enabled })
                                if(Strict.allowApp(d.config,next)){coordinator.change(next);draft=null;if(!root)exitPage()}
                            }
                        } else if(strictPage) StrictPage(d,visibleScreen) else if(settingsOpen) {
                            Diagnostics(d,visibleScreen,coordinator::change) { export.launch("Cap2027-log.txt") }
                        } else if(websites) WebDetails()
                        else if(route=="web") Feed { WebPanel({websites=true},::setWeb) }
                        else if(route in listOf("new","edit","global")) Spacer(Modifier.height(1.dp))
                        else Overview(d,coordinator::change,{settingsOpen=true},::edit,{strictPage=true})
                    }
                }
            }
        }
    }
    override fun onResume(){
        super.onResume()
        Strict.checkTime()
        visibleScreen=true
        coordinator.resumed()
        if(Web.live!=null && VpnService.prepare(this)!=null){
            Strict.event("VPN permission lost")
            Web.service.value="VPN permission lost"
            Web.interrupted()
            Metrics.incident("VPN permission lost")
            startService(Intent(this,WebVpn::class.java).setAction("web.stop"))
        }
    }
    override fun onPause(){visibleScreen=false;Strict.checkTime();coordinator.paused();super.onPause()}
    override fun onDestroy(){jobs.cancel();super.onDestroy()}
}

@Composable private fun Panel(content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().clip(shape).background(paper).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
}
@Composable private fun Note(text:String) {
    Text(text,color=muted,fontSize=14.sp,lineHeight=20.sp)
}
@Composable private fun Heading(text:String) {
    Text(text,fontSize=18.sp,lineHeight=23.sp,fontWeight=FontWeight.SemiBold,color=ink)
}
@Composable private fun AppIcon(pkg:String,edge:Dp=38.dp) {
    val context=LocalContext.current
    val image by produceState<ImageBitmap?>(null,pkg) {
        value=withContext(Dispatchers.IO) {runCatching {
            context.packageManager.getApplicationIcon(pkg).toBitmap(128,128).asImageBitmap()
        }.getOrNull()}
    }
    Box(Modifier.size(edge).clip(RoundedCornerShape(10.dp)).background(bg)) {
        image?.let { Image(bitmap=it,contentDescription=null,modifier=Modifier.fillMaxSize()) }
    }
}


private fun fresh()=Rule(UUID.randomUUID().toString(),"",emptySet())
private fun Rule.title(ctx:android.content.Context)=name.ifBlank {
    if(apps.size==1)ctx.label(apps.first()) else "${apps.size} apps"
}
private fun Int.clock()=String.format(Locale.ROOT,"%02d:%02d",this/60,this%60)
private fun Rule.summary():String {
    val result=mutableListOf<String>()
    val count=periods.count { it.enabled }
    if(count>0)result.add(if(count==1)"1 schedule" else "$count schedules")
    if(strict && count==0)result.add("No active schedules")
    if(!strict) {
        result.add(duration(waitSeconds)+" wait")
        result.add(allowSeconds?.let {duration(it)+" access"}?:"No limit")
        if(opens>0)result.add("$opens opens")
        if(minutes>0)result.add("$minutes min/day")
    }
    if(!strict && start!=end)result.add(start.clock()+" – "+end.clock())
    if(!strict && days!=127)result.add(listOf("Mo","Tu","We","Th","Fr","Sa","Su").filterIndexed { i,_ -> days and (1 shl i)!=0 }.joinToString(" "))
    return result.joinToString(" · ")
}
@Composable private fun Feed(content:@Composable ColumnScope.()->Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom=24.dp),
        verticalArrangement=Arrangement.spacedBy(14.dp),content=content)
}
@Composable private fun HeaderButton(back:Boolean,action:()->Unit) {
    val name=uiWord(if(back)"Back" else "Settings")
    IconButton(onClick=action,modifier=Modifier.semantics {contentDescription=name}) {
        if(back)Glyph("M19 12H5m6-6-6 6 6 6",ink)
        else Box(Modifier.size(40.dp).background(paper,CircleShape),contentAlignment=Alignment.Center){
            Glyph("M4 7h8m4 0h4M4 17h4m4 0h8M16 7a2 2 0 1 1-4 0 2 2 0 1 1 4 0M12 17a2 2 0 1 1-4 0 2 2 0 1 1 4 0",ink)
        }
    }
}

@Composable private fun AppStack(packages:Set<String>){
    Row(horizontalArrangement=Arrangement.spacedBy((-9).dp)){
        packages.take(3).forEach{pkg-> Box(Modifier.background(paper,RoundedCornerShape(11.dp)).padding(2.dp)){
            AppIcon(pkg,if(packages.size==1)36.dp else 29.dp)
        }}
    }
}

@Composable private fun Overview(d:Dashboard,change:(Config)->Unit,settings:()->Unit,edit:(Rule)->Unit,strict:()->Unit){
    val c=d.config
    val issue=d.access.problem(c.mode)
    val time=homeClock()
    val today=d.history.anchor?.resolve(Strict.time().boot,android.os.SystemClock.elapsedRealtime(),time)?.toLocalDate()?:time.toLocalDate()
    val ledger=remember(d.history.rows,today){d.history.rows.filter{it.day==today}.associateBy{it.key}}
    val global=c.rules.find{it.global}
    val rows=c.rules.filterNot{it.global}
    val ctx=LocalContext.current
    val lock by Strict.current.collectAsState()
    fun toggle(r:Rule,on:Boolean){
        val list=c.rules.map{if(it.id==r.id)it.copy(enabled=on) else it}
        change(Config(list,c.enabled && list.any{it.enabled}))
    }
    @Composable fun limit(r:Rule){
        val usage=ledger["group/"+r.id]
        val remaining=(r.minutes*60000L-(usage?.millis?:0L)).coerceAtLeast(0)
        val grants=usage?.opens?:0
        val hasTime=!r.strict && r.minutes>0
        val timed=remember(r.enabled,r.periods){BlockWeek(listOf(r))}
        val status=when{
            !r.enabled -> "Off"
            !d.running -> "Paused"
            timed.blocked(time) -> "Blocked"
            r.strict || !r.applies(time.toLocalDateTime()) -> "Outside hours"
            (hasTime && remaining==0L) || (r.opens>0 && grants>=r.opens) -> "Limit reached"
            else -> "Active"
        }
        val name=if(r.global)uiWord("Global daily limit") else remember(r.name,r.apps){r.title(ctx)}
        Column(Modifier.fillMaxWidth().clip(shape).background(paper).clickable{edit(r)}.padding(horizontal=16.dp,vertical=12.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                if(!r.global){AppStack(r.apps);Spacer(Modifier.width(10.dp))}
                Column(Modifier.weight(1f)){
                    Text(name,fontSize=16.sp,lineHeight=20.sp,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
                    Text(uiWord(status),color=when(status){"Active"->jade;"Blocked","Limit reached"->MaterialTheme.colorScheme.error;else->muted},
                        fontSize=13.sp,lineHeight=18.sp)
                }
                Switch(r.enabled,{toggle(r,it)},modifier=Modifier.semantics{contentDescription=name})
            }
            if(!r.strict && (hasTime || r.opens>0)){
                Row(Modifier.fillMaxWidth().padding(top=7.dp),verticalAlignment=Alignment.CenterVertically){
                    val amount=when{
                        !hasTime -> ""
                        remaining==0L -> uiWord("Limit reached")
                        else -> duration(((remaining+999)/1000).toInt())+" "+uiWord("left")
                    }
                    Text(if(r.opens>0)"$grants / "+r.opens+" "+uiWord("Openings").lowercase() else duration(r.minutes*60)+" / "+uiWord("day"),
                        Modifier.weight(1f),color=muted,fontSize=13.sp)
                    if(hasTime && amount!=uiWord(status))Text(amount,color=if(remaining>0L)ink else MaterialTheme.colorScheme.error,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                }
                val fraction=if(hasTime)remaining/(r.minutes*60000f) else (1f-grants.toFloat()/r.opens).coerceIn(0f,1f)
                Box(Modifier.fillMaxWidth().padding(top=6.dp).height(4.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)){
                    Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(if(r.enabled)jade else muted))
                }
            }
        }
    }
    LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=20.dp)){
        item("engine"){
            Panel{
                Row(Modifier.fillMaxWidth().clickable(enabled=issue!=null,onClick=settings),verticalAlignment=Alignment.CenterVertically){
                    val any=c.rules.any{it.enabled}
                    Column(Modifier.weight(1f)){
                        Text(uiWord("App protection"),fontWeight=FontWeight.SemiBold)
                        if(issue!=null || !any)Note(uiWord(when{issue!=null->"Finish setup  →";c.rules.isEmpty()->"Add a rule to start";else->"All rules off"}))
                    }
                    Switch(d.running,{change(c.copy(enabled=it))},enabled=issue==null && any)
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().heightIn(min=40.dp).clickable(onClick=strict),verticalAlignment=Alignment.CenterVertically){
                    Text("Strict Mode",Modifier.weight(1f),fontWeight=FontWeight.Medium)
                    Text(uiWord(when{lock==null->"Off";lock?.request!=null->"Unlock pending";else->"On"}),color=if(lock==null)muted else jade)
                    Glyph("M9 6l6 6-6 6",muted)
                }
            }
        }
        if(!d.running && issue==null && d.status !in listOf("Off","Rule off","Stopped","Active"))item{Note(d.status)}
        item("global"){
            if(global!=null)limit(global) else Row(Modifier.fillMaxWidth().clip(shape).background(paper)
                .clickable{edit(globalRule(emptySet(),60))}.padding(horizontal=16.dp).heightIn(min=58.dp),verticalAlignment=Alignment.CenterVertically){
                Text(uiWord("Global daily limit"),Modifier.weight(1f),fontWeight=FontWeight.Medium)
                Text(uiWord("Off"),color=muted)
                Glyph("M9 6l6 6-6 6",muted)
            }
        }
        item("new"){
            Row(Modifier.fillMaxWidth().padding(top=6.dp),verticalAlignment=Alignment.CenterVertically){
                Text(uiWord("App rules"),Modifier.weight(1f),fontWeight=FontWeight.SemiBold,fontSize=19.sp)
                val add=uiWord("New rule")
                FilledIconButton(onClick={edit(fresh())},modifier=Modifier.semantics{contentDescription=add}){
                    Glyph("M5 12H19M12 5V19",MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
        items(rows,key={"rule/"+it.id}){limit(it)}
    }
}

@Composable private fun Metric(name:String,value:String) {
    Column {
        Text(value,fontSize=21.sp,fontWeight=FontWeight.Bold,color=ink)
        Note(name)
    }
}
@Composable private fun Progress(r:Rule,h:History,today:LocalDate,edit:()->Unit) {
    val ctx=LocalContext.current
    val s=h.rows.firstOrNull { it.key=="group/"+r.id && it.day==today }?:Daily(today,r.id)
    Panel {
        Row(Modifier.fillMaxWidth().clickable {edit()},verticalAlignment=Alignment.CenterVertically) {
            AppIcon(r.apps.first())
            Column(Modifier.weight(1f).padding(start=12.dp)) {
                Heading(r.title(ctx))
                Note(r.summary())
            }
        }
        if(!r.strict){
            if(r.minutes>0)Meter("~ "+duration((s.millis/1000).toInt())+" / ${r.minutes} min",s.millis/(r.minutes*60000f))
            if(r.opens>0)Meter("${s.opens} / ${r.opens} unlocks",s.opens.toFloat()/r.opens)
        }
    }
}
@Composable private fun Meter(label:String,f:Float) {
    Note(label)
    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(bg)){
        Box(Modifier.fillMaxHeight().fillMaxWidth(f.coerceIn(0f,1f)).background(jade))
    }
}
@Composable private fun ColumnScope.Picker(apps:List<Installed>,initial:Set<String>,done:(Set<String>)->Unit) {
    var selected by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    OutlinedTextField(query,{query=it},placeholder={Text(uiWord("Search apps"))},singleLine=true,
        modifier=Modifier.fillMaxWidth(),shape=shape)
    Spacer(Modifier.height(10.dp))

    val list=apps.filter { it.label.contains(query,true) || it.pkg.contains(query,true) }
    LazyColumn(Modifier.weight(1f).clip(shape).background(paper),contentPadding=PaddingValues(vertical=6.dp)){
        items(list,key={it.pkg}) { app ->
            val checked=app.pkg in selected
            Row(Modifier.fillMaxWidth().background(if(checked)MaterialTheme.colorScheme.secondaryContainer else paper)
                .clickable(enabled=!app.protected || checked) {selected=if(checked)selected-app.pkg else selected+app.pkg}
                .padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
                AppIcon(app.pkg)
                Text(app.label,Modifier.weight(1f).padding(horizontal=10.dp),maxLines=1,overflow=TextOverflow.Ellipsis)
                if(app.protected) Note(uiWord("Protected")) else Checkbox(checked,null)
            }
        }
    }
    Button(onClick={done(selected)},enabled=selected.isNotEmpty(),modifier=Modifier.fillMaxWidth().padding(vertical=8.dp).height(52.dp)){
        Text(uiWord("Next")+"  ·  "+selected.size)
    }
}

@Composable private fun RowScope.NumberBox(name:String,value:String,max:Int,update:(String)->Unit) {
    OutlinedTextField(value,{ if(it.length<=5 && it.all { c-> c in '0'..'9' })update(it) },
        modifier=Modifier.weight(1f),label={Text(name,fontSize=13.sp)},singleLine=true,
        isError=(value.toIntOrNull()?:0)>max,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
}
private fun dayText(days:Int)=when(days){
    127 -> "Every day"
    31 -> "Weekdays"
    96 -> "Weekends"
    else -> listOf("Mon","Tue","Wed","Thu","Fri","Sat","Sun").filterIndexed{i,_->days and (1 shl i)!=0}.joinToString(" ")
}
private fun BlockPeriod.hours()=if(start==end)"All day" else start.clock()+" – "+end.clock()+if(start>end)" · +1 day" else ""

@Composable private fun WeekButtons(days:Int,change:(Int)->Unit){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)){
        (if(english())listOf("M","T","W","T","F","S","S") else listOf("L","M","M","J","V","S","D")).forEachIndexed{i,name->
            val bit=1 shl i
            val on=days and bit!=0
            Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(14.dp))
                .background(if(on)MaterialTheme.colorScheme.secondaryContainer else paper)
                .semantics{contentDescription=dayText(bit)}
                .clickable {val next=days xor bit;if(next!=0)change(next)},
                contentAlignment=Alignment.Center){
                Text(name,color=if(on)jade else muted,fontWeight=FontWeight.SemiBold)
            }
        }
    }
}

@Composable private fun ScheduleDialog(initial:BlockPeriod,existing:Boolean,close:()->Unit,save:(BlockPeriod?)->Unit){
    val ctx=LocalContext.current
    var b by remember { mutableStateOf(initial) }
    var deleting by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest=close,
        title={Text(uiWord(if(existing)"Edit schedule" else "Add schedule"))},
        text={
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
                OutlinedTextField(b.name,{b=b.copy(name=it.take(36))},Modifier.fillMaxWidth(),singleLine=true,
                    label={Text(uiWord("Name · optional"))})
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    listOf(b.start,b.end).forEachIndexed{i,v->
                        Column(Modifier.weight(1f)){
                            Text(uiWord(if(i==0)"From" else "Until"),color=muted,fontSize=13.sp)
                            OutlinedButton(modifier=Modifier.fillMaxWidth(),contentPadding=PaddingValues(5.dp),onClick={
                                android.app.TimePickerDialog(ctx,{_,h,m->
                                    b=if(i==0)b.copy(start=h*60+m) else b.copy(end=h*60+m)
                                },v/60,v%60,true).show()
                            }) {Text(v.clock(),fontSize=19.sp)}
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Text(uiWord(if(b.start>b.end)"Ends the following day" else if(b.start==b.end)"All day" else "Same day"),
                        Modifier.weight(1f),fontSize=13.sp,color=muted)
                    if(b.start!=b.end)TextButton(onClick={b=b.copy(start=0,end=0)}){Text(uiWord("All day"))}
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    listOf(127,31,96).forEach{mask->
                        TextButton(onClick={b=b.copy(days=mask)},contentPadding=PaddingValues(horizontal=2.dp)){
                            Text(uiWord(dayText(mask)),fontSize=12.sp,color=if(b.days==mask)jade else muted,
                                fontWeight=if(b.days==mask)FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
                WeekButtons(b.days){b=b.copy(days=it)}
                if(existing) TextButton(onClick={if(deleting)save(null) else deleting=true}){
                    Text(uiWord(if(deleting)"Confirm deletion" else "Delete schedule"),color=MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton={Button(onClick={save(b.copy(name=b.name.trim()))}){Text(uiWord("Done"))}},
        dismissButton={TextButton(onClick=close){Text(uiWord("Cancel"))}}
    )
}

@Composable private fun ScheduleRows(r:Rule,update:(Rule)->Unit){
    var editing by remember(r.id){mutableStateOf<Int?>(null)}
    val list=r.periods
    fun replace(index:Int,item:BlockPeriod?){
        val changed=list.toMutableList()
        if(item==null)changed.removeAt(index)
        else if(index==list.size)changed.add(item) else changed[index]=item
        update(r.copy(schedules=changed))
    }
    Row(Modifier.fillMaxWidth().clickable{editing=list.size}.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
        Text(uiWord("Scheduled blocking"),Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
        val add=uiWord("Add schedule")
        FilledTonalIconButton(onClick={editing=list.size},modifier=Modifier.semantics{contentDescription=add}){
            Glyph("M5 12H19M12 5V19",jade)
        }
    }
    list.forEachIndexed{i,b->
        Row(Modifier.fillMaxWidth().clip(shape).background(paper).clickable{editing=i}
            .padding(horizontal=14.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f).alpha(if(b.enabled)1f else .56f)){
                if(b.name.isNotBlank())Text(b.name,color=ink,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.SemiBold)
                Text(b.hours(),color=ink,fontWeight=FontWeight.Medium)
                Note(dayText(b.days))
            }
            Switch(b.enabled,{replace(i,b.copy(enabled=it))})
        }
    }
    editing?.let { index->
        ScheduleDialog(list.getOrNull(index)?:BlockPeriod(1350,450),index<list.size,{editing=null}){
            replace(index,it)
            editing=null
        }
    }
}

// One UI-only time source, removed when Home leaves composition. No alarms.
@Composable private fun homeClock():java.time.ZonedDateTime{
    val ctx=LocalContext.current
    var time by remember { mutableStateOf(java.time.ZonedDateTime.now()) }
    DisposableEffect(ctx){
        val receiver=object:android.content.BroadcastReceiver(){
            override fun onReceive(context:android.content.Context,intent:Intent){
                time=java.time.ZonedDateTime.now()
            }
        }
        val filter=android.content.IntentFilter(Intent.ACTION_TIME_TICK).apply{
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        val owner=ctx as ComponentActivity
        var registered=false
        fun stopListening(){
            if(registered)ctx.unregisterReceiver(receiver)
            registered=false
        }
        val observer=androidx.lifecycle.LifecycleEventObserver{_,event->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_START && !registered){
                ctx.registerReceiver(receiver,filter)
                registered=true
                time=java.time.ZonedDateTime.now()
            }
            if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP)stopListening()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {owner.lifecycle.removeObserver(observer);stopListening()}
    }
    return time
}

@Composable private fun Editor(r:Rule,existing:Boolean,update:(Rule)->Unit,pick:()->Unit,save:(Rule?)->Unit) {
    val ctx=LocalContext.current
    var opens by rememberSaveable(r.id){mutableStateOf(r.opens.takeIf { it>0 }?.toString().orEmpty())}
    var confirm by remember { mutableStateOf(false) }
    val o=opens.toIntOrNull()?:0
    val valid=r.strict || o<=9999
    val title=remember(r.apps){r.apps.take(3).joinToString(" · "){ctx.label(it)}}
    Column {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Panel {
            Row(Modifier.fillMaxWidth().clickable {pick()},verticalAlignment=Alignment.CenterVertically) {
                AppStack(r.apps)
                Text(title,Modifier.weight(1f).padding(horizontal=10.dp),maxLines=2,overflow=TextOverflow.Ellipsis)
                TextButton(onClick=pick){Text(uiWord("Change"))}
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Text(uiWord("Enabled"),Modifier.weight(1f))
                Switch(r.enabled,{update(r.copy(enabled=it))})
            }
            if(!r.global)OutlinedTextField(r.name,{update(r.copy(name=it.take(36)))},label={Text(uiWord("Name · optional"))},
                modifier=Modifier.fillMaxWidth(),singleLine=true)
            }
            if(r.global){
                DurationField(uiWord("Daily time limit"),DurationKind.DAILY,r.minutes*60,Modifier.fillMaxWidth(),required=true){
                    if(it!=null)update(r.copy(minutes=it/60))
                }
                Note(uiWord("One shared budget. Resets at midnight."))
            } else {
            Panel {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text(uiWord("Usual restrictions"),Modifier.weight(1f),fontWeight=FontWeight.Bold,color=ink)
                Switch(!r.strict,{update(r.copy(strict=!it,schedules=r.periods))})
            }
            if(r.strict && r.periods.none{it.enabled})Note(uiWord("No active schedules"))
            if(!r.strict) {
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    DurationField(uiWord("Waiting time"),DurationKind.WAIT,r.waitSeconds,Modifier.weight(1f)){update(r.copy(waitSeconds=it!!))}
                    DurationField(uiWord("Access duration"),DurationKind.ACCESS,r.allowSeconds,Modifier.weight(1f)){update(r.copy(allowSeconds=it))}
                }
                Heading(uiWord(if(r.apps.size>1)"Shared daily limits" else "Daily limits"))
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    NumberBox(uiWord("Openings"),opens,9999){opens=it}
                    DurationField(uiWord("Daily time limit"),DurationKind.DAILY,r.minutes.takeIf{it>0}?.times(60),Modifier.weight(1f)){
                        update(r.copy(minutes=(it?:0)/60))
                    }
                }

                if(!valid)Note(uiWord("Up to 9999 openings."))
            }
            }
            if(!r.strict) Panel {
                Heading(uiWord("Usual hours"))
                WeekButtons(r.days){update(r.copy(days=it))}
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf(r.start,r.end).forEachIndexed { i,v ->
                    OutlinedButton(modifier=Modifier.weight(1f),onClick={
                        android.app.TimePickerDialog(ctx,{_,h,min->
                            update(if(i==0)r.copy(start=h*60+min) else r.copy(end=h*60+min))
                        },v/60,v%60,true).show()
                    }) {Text(uiWord(if(i==0)"From" else "Until")+" "+v.clock())}
                }
            }
            if(r.start>=r.end)Note(uiWord(if(r.start==r.end)"All day · equal times" else "Ends the following day"))
            }
            ScheduleRows(r,update)
            }
            if(existing && !r.global) TextButton(onClick={confirm=true}){Text(uiWord("Delete rule"),color=MaterialTheme.colorScheme.error)}
        }
        Button(onClick={
            save(if(r.strict)r else r.copy(opens=o))
        },modifier=Modifier.fillMaxWidth().padding(vertical=10.dp).height(52.dp),enabled=valid){Text(uiWord("Save rule"))}
    }
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text(if(english())"Delete this rule?" else "Supprimer cette règle ?")},
        confirmButton={TextButton(onClick={save(null)}){Text(uiWord("Delete"))}},
        dismissButton={TextButton(onClick={confirm=false}){Text(uiWord("Cancel"))}})
}
@Composable private fun Stats(d:Dashboard) {
    val ctx=LocalContext.current
    var weekly by rememberSaveable {mutableStateOf(false)}
    var offset by rememberSaveable {mutableIntStateOf(0)}
    val today=LocalDate.now()
    val from=if(weekly)today.minusDays(today.dayOfWeek.value-1L+7L*offset) else today.minusDays(offset.toLong())
    val end=if(weekly)from.plusDays(6) else from
    val fmt=DateTimeFormatter.ofPattern("d MMM",Locale.ENGLISH)
    val rows=d.history.rows.filter { it.day in from..end }
    val apps=rows.filterNot { it.key.startsWith("group/") }
    val totals=rows.groupBy { it.key }.mapValues { (_,v)->v.reduce { x,y -> x+y } }
    Feed {
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            listOf(false,true).forEach { w ->
                FilterChip(weekly==w,{weekly=w;offset=0},label={Text(if(w)"Week" else "Day")})
            }
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
            TextButton(onClick={offset++}){Text("‹",fontSize=26.sp)}
            Heading(if(weekly)from.format(fmt)+" – "+end.format(fmt) else if(offset==0)"Today" else from.format(fmt))
            TextButton(onClick={offset--},enabled=offset>0){Text("›",fontSize=26.sp)}
        }
        Panel {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Metric("Time ~",if(apps.isEmpty())"—" else duration((apps.sumOf { it.statisticsMillis }/1000).toInt()))
                Metric("Unlocks",apps.sumOf { it.opens }.toString())
                Metric("Left",apps.sumOf { it.left }.toString())
            }
            if(weekly) {
                val values=(0L..6L).map { day -> apps.filter { it.day==from.plusDays(day) }.sumOf {it.statisticsMillis} }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                    values.forEachIndexed { i,v ->
                        Column(horizontalAlignment=Alignment.CenterHorizontally){
                            Box(Modifier.height(84.dp).width(18.dp),contentAlignment=Alignment.BottomCenter){
                                Box(Modifier.fillMaxWidth().height((3+80f*v/values.max().coerceAtLeast(1)).dp)
                                    .clip(CircleShape).background(if(v>0)jade else bg))
                            }
                            Note("MTWTFSS"[i].toString())
                        }
                    }
                }
            }
        }
        if(apps.isEmpty()) Note("No recorded activity in this period.")
        else Heading("Apps")
        for(s in totals.values.filterNot { it.key.startsWith("group/") }.sortedByDescending { it.statisticsMillis }) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                AppIcon(s.key)
                Column(Modifier.padding(start=10.dp)){
                    Heading(remember(s.key){ctx.label(s.key)})
                    Note(s.summary())
                }
            }
        }
        val groups=d.config.rules.filter { it.apps.size>1 }
        if(groups.isNotEmpty())Heading("Groups")
        for(r in groups) {
            Heading(r.title(ctx))
            Note(totals["group/"+r.id]?.summary()?:"No recorded activity")
        }
        Note("Time is estimated while monitoring. Group totals cover scheduled periods and can overlap. Unlocks count Continue, Left counts Go home.")
    }
}
private fun Daily.summary()="~ "+duration((statisticsMillis/1000).toInt())+" · $opens unlocks · $left left"

@Composable private fun Setup(access:Access) {
    val activity=LocalContext.current as Activity
    Panel {
        Heading(uiWord("Quick setup"))
        if(!access.usage || !access.overlay)Note(uiWord("Usage detects app changes. Display access shows the pause."))
        if(!access.usage || !access.overlay)Note(uiWord("Stop other blockers before enabling protection."))
        Permission("Usage data access",access.usage){activity.settings(Settings.ACTION_USAGE_ACCESS_SETTINGS)}
        if(!access.usage) {
            Note("Restricted? Only if you trust this APK, open Settings → Apps → Cap2027 → ⋮ → Allow restricted settings.")
            TextButton(onClick={activity.settings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)}) {Text("App info")}
        }
        Permission("Display over other apps",access.overlay){activity.settings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)}
        Permission("Notifications · optional",access.notifications){activity.notifications()}
    }
}
@Composable private fun Diagnostics(d:Dashboard,visibleScreen:Boolean,change:(Config)->Unit,export:()->Unit) {
    val activity=LocalContext.current as Activity
    val cfg=d.config
    val access=d.access
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Setup(access)
        Panel {
            Heading("Diagnostics")
            var detailed by remember { mutableStateOf(Metrics.enabled) }
            val service by Web.service.collectAsState()
            var report by remember { mutableStateOf(Metrics.report()) }
            val projection by Metrics.projection.collectAsState()
            LaunchedEffect(detailed,service,visibleScreen,projection){
                if(!visibleScreen)return@LaunchedEffect
                do {
                    report=Metrics.report()
                    if(detailed && !Metrics.enabled)detailed=false
                    if(!detailed)break
                    delay(2000)
                } while(isActive)
            }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(uiWord("Session metrics"),Modifier.weight(1f))
                Switch(detailed,{Metrics.enable(it);detailed=it})
            }
            var showReport by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick={showReport=!showReport}){
                Text(if(showReport)uiWord("Hide details") else uiWord("Show details"))
            }
            if(showReport||detailed)Note(report)
            if(detailed)Note("15 min · includes local replies. Export before switching off.")
            OutlinedButton(onClick=export){Text(uiWord("Export report"))}
        }
        Panel {
            Heading("Services")
            Note(uiWord("Usage events · screen on only"))
            Note(uiWord("Service")+"  ·  "+uiWord(if(d.running)"Running" else "Stopped"))
            Note(uiWord("Engine")+"  ·  "+uiWord(d.status))
            if(cfg.enabled) OutlinedButton(onClick={change(cfg.copy(enabled=false))}) {Text(uiWord("Stop app protection"))}
        }
        Panel {
            Heading(uiWord("All sessions"))
            val t=d.totals
            listOf("Attempts" to t.attempts,"Interventions" to t.interventions,"Allowed" to t.accepted,"Abandoned" to t.abandoned).forEach { (k,v) ->
                Row { Text(uiWord(k),Modifier.weight(1f)); Text(v.toString(),fontWeight=FontWeight.Bold) }
            }
            HorizontalDivider()
            Heading(uiWord("Signal to first frame"))
            Source.values().filter {it!=Source.SYSTEM}.forEach { src ->
                val data=d.events.filter {it.via==src.name && it.latency>=0}.map {it.latency}.sorted()
                if(data.isNotEmpty()) Note("${src.name.lowercase().replaceFirstChar { it.uppercase() }} · n=${data.size} · median ${(data[(data.size-1)/2]+data[data.size/2])/2} ms · p95 ${data[(data.size*95-1)/100]} ms")
            }
            Note("Estimates from recent events, not end-to-end display measurements. Timer events are separate.")
        }
        Panel { BackupActions(d) }
        TextButton(onClick={activity.startActivity(Intent(activity,SnapLabActivity::class.java))},
            modifier=Modifier.fillMaxWidth()){Text("Snapchat · Diagnostic")}
        Panel {
            Heading("Local log")
            Note("Latest 120 events. No app names, screen text or browsing data. Choose a local folder when saving.")

            val format=remember {SimpleDateFormat("HH:mm:ss", Locale.UK)}
            d.events.take(15).forEach { Note(format.format(Date(it.time))+"  "+it.kind+" · "+it.via.lowercase()+
                if(it.latency>=0)" · ${it.latency} ms" else "") }
        }
    }
}
@Composable private fun Permission(name:String,granted:Boolean,action:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=action).padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(uiWord(name),modifier=Modifier.weight(1f))
        Text(uiWord(if(granted)"Granted" else "Review"),color=jade,fontWeight=FontWeight.SemiBold)
    }
}

@Composable private fun WebPanel(details:()->Unit,toggle:(Boolean)->Unit) {
    val prefs by Web.state.collectAsState()
    val status by Web.service.collectAsState()
    var ask by rememberSaveable { mutableStateOf(false) }
    val policy=prefs.policy
    val enabled=policy.enabled
    val stopped=Web.live==null && status!="Starting…"
    Column(Modifier.fillMaxWidth().padding(top=8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(Modifier.fillMaxWidth().clip(shape).background(paper).padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)){
                Text("VPN",fontWeight=FontWeight.SemiBold,fontSize=18.sp,color=ink)
                Text(uiWord(status),color=muted,fontSize=13.sp,lineHeight=17.sp)
            }
            Switch(prefs.requested && !stopped,{if(it)ask=true else toggle(false)},
                enabled=enabled.isNotEmpty() || prefs.requested)
        }
        Spacer(Modifier.height(3.dp))
        Heading(uiWord("Filters"))
        Column(Modifier.fillMaxWidth().clip(shape).background(paper).padding(horizontal=16.dp,vertical=6.dp)){
            Category.values().forEach { cat ->
                val checked=cat in enabled
                fun select(on:Boolean) {
                    if(!Web.edit {it.copy(policy=it.policy.copy(enabled=if(on)it.policy.enabled+cat else it.policy.enabled-cat))})return
                    if(Web.state.value.policy.enabled.isEmpty() && Web.state.value.requested)toggle(false)
                }
                if(cat.ordinal>0)HorizontalDivider()
                Row(Modifier.fillMaxWidth().heightIn(min=56.dp)
                    .clickable { if(cat==Category.CUSTOM)details() else select(!checked) },
                    verticalAlignment=Alignment.CenterVertically) {
                    Text(if(cat==Category.CUSTOM)uiWord("Custom websites")+"  ·  "+policy.custom.size else uiWord(cat.label),
                        Modifier.weight(1f),fontSize=15.sp,color=ink,fontWeight=FontWeight.Medium)
                    Switch(checked,{ if(it && cat==Category.CUSTOM && policy.custom.isEmpty())details() else select(it) })
                }
            }
        }
        Row(Modifier.fillMaxWidth().clip(shape).background(paper).clickable(onClick=details).padding(horizontal=16.dp)
            .heightIn(min=62.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Text(uiWord("Domains & updates"),fontWeight=FontWeight.SemiBold)
                Note("Exceptions  ·  "+policy.exceptions.size)
            }
            Glyph("M9 6l6 6-6 6",muted)
        }
        if(enabled.isEmpty())Note(uiWord("Select a category, then switch on Web protection."))
    }
    if(ask)AlertDialog(onDismissRequest={ask=false},title={Text(uiWord("Enable local DNS filtering?"))},
        text={Text(uiWord("Uses Android’s VPN slot. Allowed lookups use your network DNS. No browsing history is saved. Encrypted browser DNS may bypass filtering. Do not enable “Block connections without VPN” for this DNS-only tunnel."))},
        confirmButton={TextButton(onClick={ask=false;toggle(true)}){Text(uiWord("Enable"))}},
        dismissButton={TextButton(onClick={ask=false}){Text(uiWord("Cancel"))}})
}

@Composable private fun WebDetails() {
    val ctx=LocalContext.current
    val prefs by Web.state.collectAsState()
    val status by Web.service.collectAsState()
    val update by Web.update.collectAsState()
    val date=remember {SimpleDateFormat("dd MMM yyyy · HH:mm",Locale.ENGLISH)}
    var allow by rememberSaveable {mutableStateOf(false)}
    var text by rememberSaveable {mutableStateOf("")}
    var invalid by rememberSaveable {mutableStateOf(false)}
    val p=prefs.policy
    val sites=if(allow)p.exceptions else p.custom
    fun modify(host:String,add:Boolean){
        if(!Web.edit { current ->
            val p=current.policy
            val entries=if(allow)p.exceptions else p.custom
            val next=if(add)entries+host else entries-host
            val cats=when {
            !allow && add -> p.enabled+Category.CUSTOM
            !allow && next.isEmpty() -> p.enabled-Category.CUSTOM
            else -> p.enabled
        }
            current.copy(policy=if(allow)p.copy(exceptions=next) else p.copy(custom=next,enabled=cats))
        })return
        if(Web.state.value.policy.enabled.isEmpty() && Web.state.value.requested){
            if(!Web.edit {it.copy(requested=false)})return
            ctx.startService(Intent(ctx,WebVpn::class.java).setAction("web.stop"))
        }
    }
    Feed {
        if(prefs.interruption>0)Note(status+" · "+date.format(Date(prefs.interruption)))
        Panel {
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                FilterChip(!allow,{allow=false;invalid=false},label={Text(if(english())"Blocked" else "Bloqués")})
                FilterChip(allow,{allow=true;invalid=false},label={Text("Exceptions")})
            }
            OutlinedTextField(text,{text=it.take(260);invalid=false},modifier=Modifier.fillMaxWidth(),
                label={Text(uiWord("Domain"))},placeholder={Text("example.org")},singleLine=true,isError=invalid)
            if(invalid)Note(uiWord("Enter a domain only, without a scheme, port or path."))
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(uiWord(if(allow)"Overrides blocks for this domain and subdomains." else "Includes subdomains."),
                    Modifier.weight(1f),fontSize=13.sp,color=muted,lineHeight=17.sp)
                Button(enabled=text.isNotBlank(),onClick={
                    val host=Domains.normalize(text)
                    if(host==null)invalid=true else {modify(host,true);text="";invalid=false}
                }){Text(uiWord("Add"))}
            }
            sites.sorted().forEach { host ->
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text(host,Modifier.weight(1f))
                    TextButton(onClick={modify(host,false)}){Text(uiWord("Remove"))}
                }
            }
        }
        Panel {
            Heading(uiWord("Filter lists"))
            Note(if(prefs.updated>0)uiWord("Updated")+" "+date.format(Date(prefs.updated)) else uiWord("Bundled · Block List Project"))
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(uiWord("Weekly · charging & unmetered"),Modifier.weight(1f),fontSize=14.sp)
                Switch(prefs.automatic,{Web.schedule(ctx,it)})
            }
            OutlinedButton(onClick={Feeds.start(ctx.applicationContext)},enabled=update!="Updating…"){
                Text(uiWord("Update lists"))
            }
            if(update.isNotBlank())Note(update)
            Note(uiWord("Six lists from GitHub · about 86 MB. Social domains ship with the app."))
        }
    }
}

// Only Android's explicit share action can enter this screen.
// DNS events never start activities or trigger a visual overlay.
class LinkCheckActivity: ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        if(android.os.Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false)
        Web.init(this)
        val host=runCatching {
            require(intent.action==Intent.ACTION_SEND && intent.type=="text/plain")
            val text=requireNotNull(intent.getStringExtra(Intent.EXTRA_TEXT)).trim()
            require(text.length<=8192)
            val url=java.net.URI(text)
            require(url.scheme?.lowercase() in listOf("https","http") && url.rawUserInfo==null)
            Domains.normalize(requireNotNull(url.host))
        }.getOrNull()
        intent.removeExtra(Intent.EXTRA_TEXT)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme=if(isSystemInDarkTheme())dark else light){
                val settings by Web.state.collectAsState()
                val status by Web.service.collectAsState()
                val tables=Web.live
                val rule=remember(host,settings,status,tables){
                    if(settings.requested && tables!=null && host!=null)settings.policy.reason(host,tables) else null
                }
                val title=when {
                    host==null -> "Share one web link"
                    !settings.requested || tables==null -> "Filter unavailable"
                    rule!=null -> "Website blocked"
                    else -> "No matching rule"
                }
                Column(Modifier.fillMaxSize().background(bg).safeDrawingPadding().padding(28.dp),
                    horizontalAlignment=Alignment.CenterHorizontally){
                    Spacer(Modifier.weight(1f))
                    Text("CAP2027",fontWeight=FontWeight.Bold,letterSpacing=3.sp,color=jade)
                    Spacer(Modifier.height(32.dp))
                    val accent=jade
                    if(rule!=null)Canvas(Modifier.size(92.dp)){
                        val r=size.minDimension/2
                        drawCircle(accent.copy(alpha=.10f))
                        drawCircle(accent,r*.52f,style=Stroke(3.dp.toPx()))
                        val d=Offset(r*.36f,r*.36f)
                        drawLine(accent,center-d,center+d,3.dp.toPx())
                    }
                    Spacer(Modifier.height(22.dp))
                    Text(title,color=ink,fontWeight=FontWeight.Bold,fontSize=28.sp)
                    Spacer(Modifier.height(10.dp))
                    if(host!=null)Text(host,color=muted,fontSize=17.sp,maxLines=4,
                        textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                    if(rule!=null) Text(rule.label,Modifier.padding(top=16.dp).clip(CircleShape)
                        .background(jade.copy(alpha=.10f)).padding(horizontal=16.dp,vertical=8.dp),
                        color=jade,fontWeight=FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Button(onClick={finish()},modifier=Modifier.fillMaxWidth().height(54.dp)){Text("Go back")}
                }
            }
        }
    }
}

// Strict Mode uses the existing root navigation and is inert until confirmed.
private fun durationText(ms:Long):String {
    val n=(ms.coerceAtLeast(0)+999)/1000
    return "%02d:%02d:%02d".format(Locale.ROOT,n/3600,n/60%60,n%60)
}

@Composable private fun StrictRow(label:String,value:Boolean,translate:Boolean=true,change:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable {change(!value)},verticalAlignment=Alignment.CenterVertically){
        Text(if(translate)uiWord(label) else label,Modifier.weight(1f),fontSize=15.sp,color=ink)
        Switch(value,change)
    }
}
@Composable private fun PinInput(value:String,label:String,change:(String)->Unit) {
    OutlinedTextField(value,{if(it.length<=12 && it.all { c->c in '0'..'9' })change(it)},
        Modifier.fillMaxWidth(),label={Text(uiWord(label))},singleLine=true,
        visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation(),
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
}
@Composable private fun AdvancedProtection(visible: Boolean, locked: Boolean) {
    val context = LocalContext.current
    val revision by FocusAdmin.revision.collectAsState()
    var state by remember { mutableStateOf(FocusAdmin.status(context)) }
    var removing by remember { mutableStateOf(false) }
    val pinRevision by AdminPin.revision.collectAsState()
    val hasPin=remember(pinRevision){AdminPin.enabled}
    var action by remember(locked,visible,state) { mutableStateOf<AdminAction?>(null) }
    var remaining by remember(pinRevision){mutableStateOf(AdminPin.remaining())}
    LaunchedEffect(pinRevision,visible){
        while(visible){
            remaining=AdminPin.remaining()
            if((remaining?:0L)<=0L)break
            delay(1000)
        }
    }
    var problem by remember { mutableStateOf("") }

    // onDisabled may run just before the framework commits the removal.
    // Only recheck briefly during a transition, never on a background timer.
    LaunchedEffect(visible, revision, removing) {
        if (!visible) return@LaunchedEffect
        state = FocusAdmin.status(context)
        if (removing || (revision > 0 && state == FocusAdmin.Status.ACTIVE)) {
            for (ms in listOf(200L, 500L, 1200L)) {
                if (state != FocusAdmin.Status.ACTIVE) break
                delay(ms)
                state = FocusAdmin.status(context)
                if (!removing) break
            }
        }
        if (removing) {
            problem = if (state == FocusAdmin.Status.OFF) "" else "Check Device admin apps in Settings."
            removing = false
        }
    }
    val active = state == FocusAdmin.Status.ACTIVE
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(uiWord("Advanced protection"), Modifier.weight(1f), color=ink,
                fontSize=18.sp, fontWeight=FontWeight.SemiBold)
            Text(uiWord(when(state) {
                FocusAdmin.Status.ACTIVE -> "On"
                FocusAdmin.Status.OFF -> "Off"
                FocusAdmin.Status.UNKNOWN -> "Unknown"
                FocusAdmin.Status.UNSUPPORTED -> "Unavailable"
            }), color=if (active) jade else muted, fontWeight=FontWeight.Bold)
        }
        if(active || hasPin) {
            Row(Modifier.fillMaxWidth().heightIn(min=44.dp)
                .clickable(enabled=visible && !removing && (!locked || !hasPin)){
                    action=if(hasPin)AdminAction.CLEAR else AdminAction.SET
                },verticalAlignment=Alignment.CenterVertically){
                Text(uiWord("PIN protection"),Modifier.weight(1f),color=ink)
                Text(uiWord(if(hasPin)"On" else "Off"),color=if(hasPin)jade else muted,fontWeight=FontWeight.SemiBold)
            }
            if(hasPin && !locked) {
                TextButton(onClick={action=AdminAction.CHANGE},enabled=!removing){Text(uiWord("Change PIN"))}
            }
            if(hasPin && remaining!=null){
                val left=remaining?:0L
                if(left>0)Note("PIN recovery · "+durationText(left))
                else if(!locked)TextButton(onClick={action=AdminAction.RESET}){Text("Confirm PIN reset")}
                else Note("Unlock Strict Mode to finish recovery.")
                TextButton(onClick={action=AdminAction.CANCEL}){Text("Cancel PIN recovery")}
            } else if(hasPin && locked){
                TextButton(onClick={action=AdminAction.RECOVER}){Text("Forgot admin PIN?")}
            }
        }
        when (state) {
            FocusAdmin.Status.ACTIVE -> {
                Note(uiWord("Always removable in Settings → Device admin apps."))
                if (locked) Note("Unlock Strict Mode to remove access here.")
                else OutlinedButton(onClick={action=AdminAction.REMOVE}, enabled=visible && !removing) {
                    Text(uiWord(if(removing)"Checking…" else "Remove admin access"))
                }
            }
            FocusAdmin.Status.OFF -> {
                Note(if(english())"Extra uninstall step. Android may hide Stop. No device policies." else "Étape avant désinstallation. Android peut masquer Arrêter. Aucune politique demandée.")
                OutlinedButton(onClick={
                    problem = if (FocusAdmin.request(context)) "" else "Could not open Android approval. Check Device admin apps in Settings."
                    state = FocusAdmin.status(context)
                }, enabled=visible) { Text(uiWord("Review in Android")) }
            }
            FocusAdmin.Status.UNSUPPORTED -> Note("Device administration is unavailable on this device.")
            FocusAdmin.Status.UNKNOWN -> Note("Check Cap2027 in Settings → Device admin apps.")
        }
        if (problem.isNotEmpty()) Note(problem)
    }
    if(visible)action?.let { mode->
        key(mode){
            AdminDialog(mode,hasPin,locked,remaining==null,{action=it}){
                if(mode==AdminAction.REMOVE)removing=true
                action=null
                state=FocusAdmin.status(context)
            }
        }
    }
}

@Composable private fun AdminDialog(mode:AdminAction,hasPin:Boolean,locked:Boolean,canRecover:Boolean,
                                   select:(AdminAction?)->Unit,done:()->Unit){
    val ctx=LocalContext.current
    val jobs=rememberCoroutineScope()
    var old by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val verify=mode==AdminAction.REUSE || hasPin && mode in listOf(AdminAction.CHANGE,AdminAction.CLEAR,AdminAction.REMOVE)
    val create=mode==AdminAction.SET || mode==AdminAction.CHANGE
    var wait by remember { mutableLongStateOf(if(verify)AdminPin.waitMs(mode==AdminAction.REUSE) else 0L) }
    LaunchedEffect(busy){
        if(verify)do {
            wait=AdminPin.waitMs(mode==AdminAction.REUSE)
            if(wait>0)delay(minOf(wait,1000L))
        }while(wait>0)
    }
    val title=when(mode){
        AdminAction.SET -> "Set PIN"
        AdminAction.REUSE -> "Use Strict Mode PIN"
        AdminAction.CHANGE -> "Change PIN"
        AdminAction.CLEAR -> "Remove PIN?"
        AdminAction.REMOVE -> "Remove admin access?"
        AdminAction.RECOVER -> "PIN recovery"
        AdminAction.CANCEL -> "Cancel PIN recovery?"
        AdminAction.RESET -> "Reset PIN?"
    }
    AlertDialog(onDismissRequest={if(!busy)select(null)},title={Text(title)},
        properties=androidx.compose.ui.window.DialogProperties(
            securePolicy=androidx.compose.ui.window.SecureFlagPolicy.SecureOn),
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                when(mode){
                    AdminAction.SET -> if(locked && Strict.pin)TextButton(onClick={select(AdminAction.REUSE)},enabled=!busy){
                        Text("Use Strict Mode PIN")
                    }
                    AdminAction.REUSE -> Text("Verify once. The two PINs can then be changed separately.")
                    AdminAction.RECOVER -> Text("Wait at least 24 hours, respecting any longer Strict Mode delay and minimum end. Then confirm to clear only this PIN.")
                    AdminAction.RESET,AdminAction.CLEAR -> Text("Admin access stays unchanged.")
                    AdminAction.REMOVE -> Text("Your rules stay unchanged. Android will allow uninstall.")
                    else -> Unit
                }
                if(verify)PinInput(old,if(mode==AdminAction.REUSE)"Strict Mode PIN" else "Current PIN"){old=it;error=""}
                if(create){
                    PinInput(next,"New PIN · 6–12 digits"){next=it;error=""}
                    PinInput(repeat,"Repeat PIN"){repeat=it;error=""}
                }
                if(wait>0)Note("Try again in "+((wait+999)/1000)+"s")
                else if(error.isNotEmpty())Note(error)
                if(verify && hasPin && canRecover)TextButton(onClick={select(AdminAction.RECOVER)},enabled=!busy){
                    Text("Forgot PIN?")
                }
            }
        },
        confirmButton={TextButton(enabled=!busy && wait==0L && (!verify || old.length>=6) &&
            (!create || AdminGuard.valid(next,repeat)),onClick={
            if(!busy){
                busy=true
                jobs.launch {
                    try {
                        val problem=AdminPin.submit(ctx,mode,old,next,repeat,{
                            val a=ctx as? ComponentActivity
                            a!=null && !a.isFinishing && !a.isDestroyed &&
                                a.lifecycle.currentState==androidx.lifecycle.Lifecycle.State.RESUMED
                        })
                        if(problem==null)done() else {
                            old=""
                            error=problem
                            if(verify)wait=AdminPin.waitMs(mode==AdminAction.REUSE)
                        }
                    } finally {busy=false}
                }
            }
        }){Text(when{
            busy->"Checking…"
            mode==AdminAction.REMOVE || mode==AdminAction.CLEAR -> "Remove"
            mode==AdminAction.RECOVER -> "Start recovery"
            create -> "Save PIN"
            else -> "Confirm"
        })}},
        dismissButton={TextButton(enabled=!busy,onClick={select(null)}){Text(uiWord("Cancel"))}}
    )
}

@Composable private fun StrictPage(d:Dashboard,visibleScreen:Boolean) {
    val c by Strict.current.collectAsState()
    val ctx=LocalContext.current
    val jobs=rememberCoroutineScope()
    val logs by Strict.log.collectAsState()
    val live by Web.service.collectAsState()
    val active=c
    var busy by remember { mutableStateOf(false) }
    var error by remember(c) {mutableStateOf("")}
    var code by remember(c) {mutableStateOf("")}
    var dialog by remember(c) {mutableStateOf("")}
    val labels=mapOf(Guard.ENGINE to "Engine switch",Guard.MEMBERS to "Rules & membership",
        Guard.WAIT to "Opening delay",Guard.SESSION to "Allowed duration",Guard.QUOTAS to "Daily limits",
        Guard.HOURS to "Days, hours & full block",Guard.VPN to "VPN switch",Guard.DOMAINS to "Custom websites",
        Guard.EXCEPTIONS to "Exceptions")
    var fields by remember {mutableStateOf(Guard.values().toSet())}
    var categories by remember {mutableStateOf(Category.values().toSet())}
    var ids by remember {mutableStateOf(emptySet<String>())}
    var all by remember {mutableStateOf(true)}
    var delaySeconds by rememberSaveable {mutableIntStateOf(900)}
    var date by remember {mutableStateOf(0L)}
    var again by remember {mutableStateOf("")}
    val profile=active?.scope?:ScopeLock(fields,categories,all,ids)
    val valid=(profile.apps || profile.web) && (!profile.rules || all || ids.isNotEmpty()) &&
        delaySeconds in 10..604800 && code==again && (code.isEmpty() || code.length>=6)
    val fmt=remember {SimpleDateFormat("dd MMM yyyy · HH:mm",Locale.ENGLISH)}
    val appFields=Guard.values().take(6).toSet()
    val dnsFields=Guard.values().drop(6).toSet()
    fun groupName(rule:Rule)=rule.name.ifBlank {rule.apps.take(3).joinToString(", "){ctx.label(it)}}
    Feed {
        if(active!=null) Panel {
            Heading("Strict Mode is on")
            if(profile.apps)Note("Apps · "+uiWord(if(d.running)"Running" else "Stopped"))
            if(profile.web)Note("Web · "+uiWord(live))
        }
        AdvancedProtection(visibleScreen, active != null)
        if(active!=null) {
            var now by remember(active){mutableStateOf(Strict.time())}
            LaunchedEffect(active,visibleScreen) {
                now=Strict.time()
                while(visibleScreen && isActive && active.request!=null && !active.ready(now)){delay(1000);now=Strict.time()}
            }
            Panel {
                Heading(if(active.request==null)"Unlock delay" else if(active.recovery)"PIN recovery" else "Unlock requested")
                Text(durationText(if(active.request==null)active.delay else active.remaining(now)),
                    color=jade,fontWeight=FontWeight.Bold,fontSize=32.sp)
                if(active.minimum>0)Note("Minimum end · "+fmt.format(Date(active.origin.wall+active.minimum)))
                if(active.request==null){
                    Button(onClick={Strict.request(false)},modifier=Modifier.fillMaxWidth()){Text("Request unlock")}
                    if(Strict.pin)TextButton(onClick={dialog="Recovery"}){Text("Forgot PIN?")}
                } else {
                    if(active.ready(now)){
                        if(Strict.pin && !active.recovery) PinInput(code,"PIN"){code=it;error=""}
                        if(error.isNotBlank())Note(error)
                        Button(onClick={dialog="Turn off Strict Mode?"},enabled=!busy,modifier=Modifier.fillMaxWidth()){
                            Text("Confirm unlock")
                        }
                        if(Strict.pin && !active.recovery)Note("Lost your PIN? Cancel and choose Forgot PIN.")
                    } else Note("Your settings stay protected until you confirm.")
                    TextButton(onClick={Strict.cancel()},enabled=!busy){Text("Cancel request")}
                }
            }
            Panel {
                Heading("Protected settings")
                if(profile.apps){
                    Text("App protection",fontWeight=FontWeight.SemiBold)
                    if(profile.rules)Note(if(profile.allRules)"All rules, including new ones" else
                        d.config.rules.filter {it.id in profile.ids}.joinToString(" · "){groupName(it)})
                    Note((profile.fields.intersect(appFields)+Guard.ENGINE+
                        (if(profile.rules)setOf(Guard.MEMBERS) else emptySet())).joinToString(" · "){labels.getValue(it)})
                }
                if(profile.web){
                    Text(uiWord("Web protection"),fontWeight=FontWeight.SemiBold)
                    Note((listOfNotNull("VPN switch",if(profile.protectNames)"Custom websites" else null,
                        if(profile.protectExceptions)"Exceptions" else null)+profile.categories.filter {it!=Category.CUSTOM}.map {it.label}).joinToString(" · "))
                }
                Note("Android permissions and emergency controls remain available.")
            }
        } else {
            Panel {
                DurationField(uiWord("Unlock delay"),DurationKind.UNLOCK,delaySeconds,Modifier.fillMaxWidth()){
                    delaySeconds=requireNotNull(it)
                }
                OutlinedButton(onClick={
                    val cal=Calendar.getInstance().apply {add(Calendar.HOUR_OF_DAY,1)}
                    android.app.DatePickerDialog(ctx,{_,year,month,day->
                        android.app.TimePickerDialog(ctx,{_,h,m->
                            cal.set(year,month,day,h,m,0)
                            cal.set(Calendar.MILLISECOND,0)
                            date=cal.timeInMillis
                        },cal.get(Calendar.HOUR_OF_DAY),cal.get(Calendar.MINUTE),true).show()
                    },cal.get(Calendar.YEAR),cal.get(Calendar.MONTH),cal.get(Calendar.DAY_OF_MONTH)).show()
                }){Text(if(date==0L)uiWord("Set earliest unlock") else fmt.format(Date(date)))}
                if(date>0L)TextButton(onClick={date=0L}){Text(uiWord("Clear date"))}
            }
            Panel {
                StrictRow("App protection",profile.apps){ fields=if(it)fields+appFields else fields-appFields }
                if(profile.apps){
                    Note(if(english())"Also locks the switch, membership and deletion." else "Verrouille aussi l’arrêt, les applications et la suppression.")
                    appFields.filter {it!=Guard.ENGINE}.forEach {key->
                        StrictRow(labels.getValue(key),key in fields){fields=if(it)fields+key+Guard.ENGINE else fields-key}
                    }
                    if(profile.rules && d.config.rules.isNotEmpty()){
                        HorizontalDivider()
                        StrictRow("All rules, including new ones",all){all=it}
                        if(!all)d.config.rules.forEach { rule->
                            StrictRow(groupName(rule),rule.id in ids,false){ids=if(it)ids+rule.id else ids-rule.id}
                        }
                    }
                }
            }
            Panel {
                StrictRow("Web protection",profile.web){
                    fields=if(it)fields+dnsFields else fields-dnsFields
                    categories=if(it)Category.values().toSet() else emptySet()
                }
                if(profile.web){
                    Note(uiWord("The VPN switch is protected. Locking a category also protects exceptions."))
                    Category.values().forEach { cat->
                        StrictRow(cat.label,cat in categories){
                            categories=if(it)categories+cat else categories-cat
                            if(cat==Category.CUSTOM)fields=if(it)fields+Guard.DOMAINS else fields-Guard.DOMAINS
                        }
                    }
                    if(categories.isEmpty())StrictRow("Exceptions",Guard.EXCEPTIONS in fields){
                        fields=if(it)fields+Guard.EXCEPTIONS else fields-Guard.EXCEPTIONS
                    }
                }
            }
            Panel {
                Heading(uiWord("Optional PIN"))
                PinInput(code,"6–12 digits"){code=it}
                if(code.isNotBlank() || again.isNotBlank())PinInput(again,"Repeat PIN"){again=it}
                Note(uiWord("You or a trusted person can set it. Recovery takes at least 24 hours and respects the minimum end."))
            }
            if(error.isNotBlank())Note(error)
            Button(onClick={dialog="Enable Strict Mode?"},enabled=valid && !busy,modifier=Modifier.fillMaxWidth().height(52.dp)){
                Text(uiWord("Enable Strict Mode"))
            }
        }
        if(logs.isNotEmpty())Panel {
            Heading("Protection events")
            var expanded by rememberSaveable { mutableStateOf(false) }
            (if(expanded)logs else logs.take(1)).forEach {Note(it)}
            if(logs.size>1)TextButton(onClick={expanded=!expanded}){Text(uiWord(if(expanded)"Hide details" else "Show details"))}
        }
    }
    if(dialog.isNotEmpty())AlertDialog(onDismissRequest={dialog=""},title={Text(dialog)},
        text={Text(when(dialog){
            "Recovery" -> "Wait at least 24 hours, the configured delay and any minimum end. Then confirm without the PIN."
            "Enable Strict Mode?" -> "Unlock delay · "+durationText(delaySeconds*1000L)+"\nChanges require a request and confirmation. This does not start either engine."
            else -> "Release the settings lock? Your rules and services will keep their current state."
        })},confirmButton={TextButton(onClick={
            val action=dialog
            dialog=""
            if(action=="Recovery")Strict.request(true)
            else if(!busy){
                busy=true
                val typed=code
                jobs.launch {
                    try {
                        if(active==null){
                            val secret=withContext(Dispatchers.Default){Strict.hash(typed)}
                            val origin=Strict.time()
                            val minimum=if(date==0L)0L else date-origin.wall
                            if(minimum !in 0L..2592000000L)error="Choose a future date within 30 days."
                            else Strict.activate(Commitment(profile,delaySeconds*1000L,minimum,origin),secret)
                        } else {
                            val verified=!Strict.pin || active.recovery || AdminPin.strictVerify(typed)
                            if(!Strict.finish(active,verified)){error=if(AdminPin.waitMs(true)>0)"Try again in "+((AdminPin.waitMs(true)+999)/1000)+"s" else "Check the PIN and try again.";code=""}
                        }
                    } finally {busy=false}
                }
            }
        }){Text(if(dialog=="Recovery")"Start recovery" else "Confirm")}},
        dismissButton={TextButton(onClick={dialog=""}){Text(uiWord("Cancel"))}})
}

/** Experimental, deliberately separate from saved rules and Strict Mode. */
class SnapLabActivity:ComponentActivity(){
    private val jobs=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var session=SnapSession()
    private var window:SnapWindow?=null
    private var tunnel=0L
    private var results by mutableStateOf(listOf<SnapResult>())
    private var note by mutableStateOf("Ready · no samples yet")
    private var busy by mutableStateOf(false)
    private var dns by mutableStateOf(false)
    private var allowed by mutableStateOf(false)
    private var pending:String?=null
    private val save=registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")){uri->
        val report=pending
        pending=null
        if(uri!=null && report!=null)jobs.launch {
            val written=withContext(Dispatchers.IO){
                runCatching { checkNotNull(contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use{it.write(report)} }.isSuccess
            }
            note=if(written)"Report saved" else "Could not save report"
        }
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent{
            MaterialTheme(colorScheme=if(intent.getBooleanExtra("dark",isSystemInDarkTheme()))dark else light){
                Column(Modifier.fillMaxSize().background(bg).safeDrawingPadding().padding(horizontal=18.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        HeaderButton(true){finish()}
                        Heading("Snapchat lab")
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick={pending=snapReport(results);save.launch("Zen-Snapchat.txt")},enabled=results.isNotEmpty()&&!busy){Text("Export")}
                    }
                    Feed{
                        Note("Diagnostic only. Tap a row to launch Snapchat. Start at Camera, open the target for 5 seconds, then return via Recents within 45 seconds.")
                        if(!allowed) Note("Enable Usage data access in Settings first.")
                        val status by Web.service.collectAsState()
                        val prefs by Web.state.collectAsState()
                        val tables=Web.live
                        Panel{
                            Row(verticalAlignment=Alignment.CenterVertically){
                                Column(Modifier.weight(1f)){
                                    Heading("DNS counts")
                                    Note("Optional · "+status)
                                }
                                Switch(checked=dns && tables!=null,onCheckedChange={dns=it},enabled=tables!=null&&!busy)
                            }
                            if(tables!=null && prefs.policy.reason("snapchat.com",tables)!=null)
                                Note("Your web rules block snapchat.com. Results may be incomplete.")
                            if(dns && tables!=null) Note("Device-wide Snap domain groups only. Other apps can contribute.")
                        }
                        Note(note)
                        Column(Modifier.fillMaxWidth().clip(shape).background(paper)) {
                            SnapStep.values().forEach{step->
                                val rows=results.filter{it.step==step}
                                Row(Modifier.fillMaxWidth().clickable(enabled=allowed&&!busy){begin(step)}
                                    .padding(horizontal=16.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically){
                                    Text(step.label,Modifier.weight(1f),fontWeight=FontWeight.SemiBold,color=ink)
                                    Text(if(rows.isEmpty())"Start  ›" else "${rows.size} ×  "+rows.last().trail.take(14)+"  ›",color=jade)
                                }
                            }
                        }
                        Note("Last two runs per row. A1, A2… represent Android activities, not tabs. Samples stay in memory until you leave this page. Export before leaving.")
                        Row{
                            TextButton(onClick={results=results.dropLast(1);note="Last sample removed"},enabled=!busy&&results.isNotEmpty()){Text("Undo last")}
                            TextButton(onClick={results=emptyList();session=SnapSession();note="Cleared"},enabled=!busy){Text("Clear all")}
                        }
                    }
                }
            }
        }
    }
    private fun begin(step:SnapStep){
        val intent=packageManager.getLaunchIntentForPackage(SnapWindow.PKG)
        if(intent==null){note="Snapchat unavailable in this profile";return}
        busy=true
        tunnel=Metrics.vpn
        val w=SnapWindow(step,System.currentTimeMillis(),android.os.SystemClock.elapsedRealtime(),dns&&Web.live!=null)
        window=w
        if(w.dns){
            SnapProbe.current=w
            jobs.launch{
                delay(SnapWindow.LIMIT)
                if(SnapProbe.current===w)SnapProbe.current=null
            }
        }
        try{ startActivity(intent) }
        catch(_:Exception){stopProbe();busy=false;note="Could not open Snapchat"}
    }
    private fun stopProbe(){
        if(SnapProbe.current===window)SnapProbe.current=null
        window=null
    }
    override fun onResume(){
        super.onResume()
        allowed=application.access().usage
        val w=window?:return
        stopProbe()
        val end=System.currentTimeMillis()
        val now=android.os.SystemClock.elapsedRealtime()
        val vpn=Web.live!=null && tunnel!=0L && tunnel==Metrics.vpn
        if(!allowed || !w.valid(end,now)){busy=false;note="Expired or interrupted · retry";return}
        note="Reading ${w.step.label}…"
        jobs.launch {
            delay(1400)
            val row=withContext(Dispatchers.IO){
                runCatching{w.finish(now-w.elapsed,snapEvents(session,w.wall,end),vpn)}.getOrNull()
            }
            if(row==null)note="No usable activity events · retry"
            else{
                val previous=results.filter{it.step==row.step}
                results=(if(previous.size>=2)results-previous.first() else results)+row
                note="${row.step.label} · ${row.trail.take(35)}"
            }
            busy=false
        }
    }
    override fun onDestroy(){
        stopProbe()
        jobs.cancel()
        super.onDestroy()
    }
}

@Composable private fun BackupActions(d:Dashboard) {
    val context=LocalContext.current.applicationContext
    val coordinator=(context as ZenApplication).coordinator
    val state by Web.state.collectAsState()
    val lock by Strict.current.collectAsState()
    val jobs=rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Pair<Backup,Set<String>>?>(null) }
    fun message(text:String)=Toast.makeText(context,text,Toast.LENGTH_LONG).show()
    val documents=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){ result ->
        val uri=result.data?.data
        if(result.resultCode==Activity.RESULT_OK && uri!=null) {
            if(uri.scheme!="content" || busy){message("Choose a local file");return@rememberLauncherForActivityResult}
            busy=true
            val snapshot=Backup(coordinator.ui.value.config.rules,Web.state.value.policy)
            jobs.launch {
                try {
                    withContext(Dispatchers.IO){
                        val data=java.io.ByteArrayOutputStream().also {snapshot.write(it)}.toByteArray()
                        requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use { it.write(data) }
                    }
                    message("Backup saved")
                } catch(e:Exception){message("Could not save backup")}
                finally {busy=false}
            }
        }
    }
    val open=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){ result ->
        val uri=result.data?.data
        if(result.resultCode==Activity.RESULT_OK && uri!=null) {
            if(uri.scheme!="content" || busy || Strict.scope!=null){message("Restore unavailable");return@rememberLauncherForActivityResult}
            busy=true
            jobs.launch {
                try {
                    preview=withContext(Dispatchers.IO){
                        val b=requireNotNull(context.contentResolver.openInputStream(uri)).use { Backup.read(it) }
                        b to context.apps().filterNot {it.protected}.map {it.pkg}.toSet()
                    }
                } catch(e:Exception){message("Cannot read this backup")}
                finally {busy=false}
            }
        }
    }
    fun pick(save:Boolean){
        val i=Intent(if(save)Intent.ACTION_CREATE_DOCUMENT else Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_LOCAL_ONLY,true)
        i.type=if(save)"application/octet-stream" else "*/*"
        if(save)i.putExtra(Intent.EXTRA_TITLE,"Cap2027.zen")
        runCatching { if(save)documents.launch(i) else open.launch(i) }.onFailure {message("File picker unavailable")}
    }
    Heading("Zen2027 migration")
    HistoryImport(d)
    HistoryExport(d,"Cap2027")
    Heading("Local backup")
    Note("Rules and web filters, including exceptions. Unencrypted. Keep your file private. No PIN or history.")
    Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
        OutlinedButton(onClick={pick(true)},enabled=!busy && (d.config.rules.isNotEmpty() || state.policy!=Policy())){Text("Back up")}
        OutlinedButton(onClick={pick(false)},enabled=!busy && lock==null){Text("Restore")}
    }
    if(lock!=null)Note("Restore is unavailable during Strict Mode.")
    preview?.let { (b,selectable) ->
        val rules=b.canRestoreRules(d.config,lock!=null,selectable)
        val web=b.canRestoreWeb(state.policy,lock!=null,state.requested || Web.live!=null)
        AlertDialog(onDismissRequest={preview=null},title={Text("Restore settings?")},
            text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Text("Choose one empty section. Protection stays off. Only use your own backup.")
                Text("Rules  ${b.rules.size} · Filters  ${b.web.enabled.size}\nDomains  ${b.web.custom.size} · Exceptions  ${b.web.exceptions.size}")
                if(b.rules.any { !selectable.containsAll(it.apps) })Text("Some apps are missing or protected.")
                if(b.web.exceptions.isNotEmpty())Text("Exceptions override filters. Review before enabling.")
                if(b.rules.isNotEmpty())OutlinedButton(enabled=rules,onClick={
                    preview=null
                    busy=true
                    jobs.launch {
                        try {
                            val current=withContext(Dispatchers.IO){context.apps().filterNot {it.protected}.map {it.pkg}.toSet()}
                            if(!coordinator.restoreRules(b,current))message("Rules unchanged")
                        } catch(e:Exception){message("Cannot restore rules")}
                        finally {busy=false}
                    }
                }){Text("Restore rules")}
                if(b.web!=Policy())OutlinedButton(enabled=web,onClick={
                    preview=null
                    message(if(Web.restore(b))"Filters restored · Web protection remains off" else "Filters unchanged")
                }){Text("Restore web filters")}
            }},confirmButton={TextButton(onClick={preview=null}){Text(uiWord("Cancel"))}})
    }
}
