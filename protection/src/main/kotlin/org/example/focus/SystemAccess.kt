package org.example.focus

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.telecom.TelecomManager
import zen.Mode

data class Access(val overlay:Boolean=false, val usage:Boolean=false,
                  val notifications:Boolean=false) {
    fun problem(mode:Mode):String? = when {
        !overlay -> "Allow display over other apps"
        !usage -> "Allow usage access"
        else -> null
    }
}
fun Context.access(previousNotifications:Boolean?=null):Access {
    val op = getSystemService(AppOpsManager::class.java)
    val usage = op.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),packageName) == AppOpsManager.MODE_ALLOWED
    return Access(Settings.canDrawOverlays(this),usage,
        previousNotifications ?: runCatching { getSystemService(NotificationManager::class.java).areNotificationsEnabled() }.getOrDefault(false))
}
fun Context.safeScreen():Boolean =
    getSystemService(PowerManager::class.java).isInteractive &&
        !getSystemService(KeyguardManager::class.java).isKeyguardLocked &&
        getSystemService(AudioManager::class.java).mode == AudioManager.MODE_NORMAL

fun Activity.settings(action:String, specific:Boolean = true) {
    val first = Intent(action, if(specific) Uri.parse("package:$packageName") else null)
    if(runCatching { startActivity(first) }.isFailure)
        runCatching { startActivity(Intent(action)) }.onFailure { startActivity(Intent(Settings.ACTION_SETTINGS)) }
}
fun Activity.notifications() {
    if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),20)
    else startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))
}

data class Installed(val pkg:String,val label:String,val protected:Boolean)
private val launcher get() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
private fun Context.exclusions(): Set<String> {
    val protected = mutableSetOf(packageName,"org.example.focus.usage","org.example.focus","org.example.focus.lab", "android", "com.android.systemui", "com.android.settings",
        "com.android.phone","com.android.emergency","com.android.server.telecom","com.google.android.apps.safetyhub",
        "com.samsung.android.emergency","com.samsung.android.app.telephonyui","com.samsung.android.incallui",
        "com.sec.android.app.launcher","com.android.permissioncontroller","com.google.android.permissioncontroller")
    getSystemService(TelecomManager::class.java).defaultDialerPackage?.let(protected::add)
    listOf(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), Intent(Intent.ACTION_DIAL),
        Intent(Settings.ACTION_SETTINGS)).forEach { intent ->
        packageManager.queryIntentActivities(intent,0).forEach { protected.add(it.activityInfo.packageName) }
    }
    return protected
}
private fun safe(pkg:String, blocked:Set<String>) = pkg !in blocked &&
    listOf("emergency","incallui","dialer","permissioncontroller","packageinstaller","com.android.settings","com.samsung.android.settings")
        .none { pkg.contains(it,ignoreCase=true) }
fun Context.isSelectable(pkg:String) = pkg.isNotEmpty() && safe(pkg,exclusions()) &&
    packageManager.queryIntentActivities(launcher.setPackage(pkg),0).isNotEmpty()
fun Context.apps(): List<Installed> {
    val blocked = exclusions()
    return packageManager.queryIntentActivities(launcher,0).distinctBy { it.activityInfo.packageName }.map {
        val pkg = it.activityInfo.packageName
        Installed(pkg,it.loadLabel(packageManager).toString(),!safe(pkg,blocked))
    }.sortedBy { it.label.lowercase() }
}
fun Context.label(pkg:String):String = runCatching {
    packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg,0)).toString()
}.getOrDefault(pkg)
