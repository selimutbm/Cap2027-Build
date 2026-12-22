package org.example.focus

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow

/** Invalidate the UI only. Never interfere with deactivation or start a service. */
class FocusAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) { FocusAdmin.revision.value++ }
    override fun onDisabled(context: Context, intent: Intent) { FocusAdmin.revision.value++ }
}

internal object FocusAdmin {
    enum class Status { UNKNOWN, UNSUPPORTED, OFF, ACTIVE }
    val revision = MutableStateFlow(0L)
    private fun component(ctx: Context) = ComponentName(ctx, FocusAdminReceiver::class.java)
    private fun manager(ctx: Context) = ctx.getSystemService(DevicePolicyManager::class.java)

    fun status(ctx: Context): Status = try {
        when {
            !ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_DEVICE_ADMIN) -> Status.UNSUPPORTED
            else -> when (manager(ctx)?.isAdminActive(component(ctx))) {
                true -> Status.ACTIVE
                false -> Status.OFF
                null -> Status.UNKNOWN
            }
        }
    } catch (_: RuntimeException) { Status.UNKNOWN }

    fun request(ctx: Context): Boolean {
        if (status(ctx) != Status.OFF) return false
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(ctx))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, ctx.getString(R.string.focus_admin_summary))
        return try {
            ctx.startActivity(intent)
            true
        } catch (_: RuntimeException) { false }
    }

    // Re-check at the point of mutation, even when a confirmation dialog was already open.
    // Android Settings remains independent of this in-app path.
    fun remove(ctx: Context, verified:Boolean): Boolean {
        if (AdminPin.enabled && !verified) return false
        val policy = manager(ctx) ?: return false
        if (Strict.current.value != null || status(ctx) != Status.ACTIVE) return false
        return try {
            policy.removeActiveAdmin(component(ctx))
            true
        } catch (_: RuntimeException) { false }
    }
}
