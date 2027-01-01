package app.editorshub.media

import android.content.SharedPreferences
import app.editorshub.platform.Context
import app.editorshub.platform.PlatformFeatures

internal const val FFAMP_PREF = "mediaFfamp"

internal fun ffampChosen(settings: SharedPreferences): Boolean = PlatformFeatures.desktop || settings.getBoolean(FFAMP_PREF, true)

object MediaReader {
    @Volatile private var chosen: Boolean? = null

    fun ffamp(context: Context): Boolean =
        chosen ?: (PlatformFeatures.ffamp && ffampChosen(context.getSharedPreferences("settings", Context.MODE_PRIVATE))).also { chosen = it }
}
