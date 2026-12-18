package com.yibi.ledger.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.yibi.ledger.domain.AppIconStyle

/**
 * Switches the launcher icon by enabling the matching `<activity-alias>` and disabling the rest.
 * The switch is asynchronous from the launcher's point of view; the home screen updates shortly.
 */
object AppIconSwitcher {
    fun apply(context: Context, style: AppIconStyle) {
        val app = context.applicationContext
        val pm = app.packageManager
        val pkg = app.packageName

        // Enable the target first so the app never has zero launcher entries.
        val target = ComponentName(pkg, style.componentName)
        if (!isEnabled(pm, target, style)) {
            runCatching {
                pm.setComponentEnabledSetting(
                    target,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
        AppIconStyle.entries.forEach { other ->
            if (other == style) return@forEach
            val component = ComponentName(pkg, other.componentName)
            if (isEnabled(pm, component, other)) {
                runCatching {
                    pm.setComponentEnabledSetting(
                        component,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }
        }
    }

    private fun isEnabled(pm: PackageManager, component: ComponentName, style: AppIconStyle): Boolean =
        when (pm.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
            // Unset components follow the manifest: only the default cinnabar alias is enabled there.
            else -> style == AppIconStyle.CINNABAR
        }
}
