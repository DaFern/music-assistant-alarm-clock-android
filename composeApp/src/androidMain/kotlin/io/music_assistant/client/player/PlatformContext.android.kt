@file:Suppress("EXPECT_ACTUAL_CLASSIFIERS_ARE_IN_BETA_WARNING")

package io.music_assistant.client.player

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration

actual class PlatformContext(val applicationContext: Context) {
    actual val isTelevision: Boolean get() = applicationContext.isTelevision()
}

fun Context.isTelevision(): Boolean = isTelevision(
    resources.configuration.uiMode,
    packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK),
)

internal fun isTelevision(uiMode: Int, leanback: Boolean): Boolean =
    (uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION || leanback
