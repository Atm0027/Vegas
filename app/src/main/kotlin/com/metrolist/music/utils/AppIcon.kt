/**
 * Vegas: the launcher icon's color. Each one is an activity-alias in the manifest and only one is enabled.
 * Licensed under GPL-3.0
 */

package com.metrolist.music.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED
import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.metrolist.music.R

private const val NAMESPACE = "com.metrolist.music"
private const val LEGACY_ALIAS = "MainActivityStatic"

enum class AppIcon(
    val alias: String,
    @DrawableRes val foreground: Int,
    @StringRes val label: Int,
) {
    CORAL("MainActivityAlias", R.drawable.ic_vegas_foreground, R.string.app_icon_coral),
    RED("IconRojo", R.drawable.ic_vegas_foreground_rojo, R.string.app_icon_red),
    VIOLET("IconVioleta", R.drawable.ic_vegas_foreground_violeta, R.string.app_icon_violet),
    BLUE("IconAzul", R.drawable.ic_vegas_foreground_azul, R.string.app_icon_blue),
    TURQUOISE("IconTurquesa", R.drawable.ic_vegas_foreground_turquesa, R.string.app_icon_turquoise),
    GREEN("IconVerde", R.drawable.ic_vegas_foreground_verde, R.string.app_icon_green),
    WHITE("IconBlanco", R.drawable.ic_vegas_foreground_blanco, R.string.app_icon_white),
    ;

    companion object {
        /** The system remembers it across restarts and updates, so there is no preference to keep in step. */
        fun current(context: Context): AppIcon =
            entries.firstOrNull {
                context.packageManager.getComponentEnabledSetting(component(context, it.alias)) == COMPONENT_ENABLED_STATE_ENABLED
            } ?: CORAL

        fun select(
            context: Context,
            icon: AppIcon,
        ) {
            // The new one first: the app is never left without a launcher entry.
            setState(context, icon.alias, COMPONENT_ENABLED_STATE_ENABLED)
            (entries - icon).map { it.alias }.plus(LEGACY_ALIAS).forEach {
                setState(context, it, COMPONENT_ENABLED_STATE_DISABLED)
            }
        }

        private fun component(
            context: Context,
            alias: String,
        ) = ComponentName(context.packageName, "$NAMESPACE.$alias")

        private fun setState(
            context: Context,
            alias: String,
            state: Int,
        ) = context.packageManager.setComponentEnabledSetting(component(context, alias), state, PackageManager.DONT_KILL_APP)
    }
}
