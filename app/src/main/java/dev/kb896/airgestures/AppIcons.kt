package dev.kb896.airgestures

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * BandDroid: the app icons to choose from. Each is a launcher alias in the manifest
 * (`.Icon<Name>`, all opening MainActivity); exactly one is enabled. To add an icon: its
 * adaptive icon in mipmap-anydpi-v26, a mark for the header, an alias in the manifest
 * (enabled="false"), and an entry here.
 */
object AppIcons {
    class Icon(val id: String, val label: String, val alias: String, val launcher: Int, val mark: Int)

    val all = listOf(
        Icon("nebula", "Nebula Buddy", ".IconNebula", R.mipmap.ic_launcher_nebula, R.drawable.app_mark_nebula),
        Icon("buddy", "Band Buddy", ".IconBuddy", R.mipmap.ic_launcher_buddy, R.drawable.app_mark_buddy),
    )
    /** The manifest's enabled alias: the icon until the user picks another. */
    private val default = all.first()

    private fun component(context: Context, icon: Icon) =
        ComponentName(context.packageName, "dev.kb896.airgestures${icon.alias}")

    fun current(context: Context): Icon {
        val pm = context.packageManager
        return all.firstOrNull { icon ->
            when (pm.getComponentEnabledSetting(component(context, icon))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon === default
                else -> false
            }
        } ?: default
    }

    /**
     * Switch the launcher icon: the new alias on first, then the others off, so there's never
     * no way into the app. Some launchers take a few seconds to redraw (or move it on the
     * home screen).
     */
    fun set(context: Context, icon: Icon) {
        val pm = context.packageManager
        pm.setComponentEnabledSetting(component(context, icon), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        for (other in all) if (other !== icon) {
            pm.setComponentEnabledSetting(component(context, other), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }
}
