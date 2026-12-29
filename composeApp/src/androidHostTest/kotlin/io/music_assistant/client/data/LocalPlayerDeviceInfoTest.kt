package io.music_assistant.client.data

import android.content.res.Configuration
import io.music_assistant.client.player.isTelevision
import io.music_assistant.sendspin.api.DeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalPlayerDeviceInfoTest {
    @Test
    fun `TV mode including night mode and Leanback alone advertise the same household player`() {
        val tv = DeviceInfo("MA Family Android TV", "Music Assistant", "1.2")
        val nightTv = Configuration.UI_MODE_TYPE_TELEVISION or Configuration.UI_MODE_NIGHT_YES
        assertEquals(tv, localPlayerDeviceInfo(isTelevision(nightTv, false), "1.2"))
        assertEquals(tv, localPlayerDeviceInfo(isTelevision(Configuration.UI_MODE_TYPE_NORMAL, true), "1.2"))
    }

    @Test
    fun `normal and car modes retain mobile player privacy and pairing identity`() {
        for (mode in listOf(Configuration.UI_MODE_TYPE_NORMAL, Configuration.UI_MODE_TYPE_CAR)) {
            assertEquals(
                DeviceInfo("Mobile Application", "Music Assistant", "1.2"),
                localPlayerDeviceInfo(isTelevision(mode or Configuration.UI_MODE_NIGHT_YES, false), "1.2"),
            )
        }
    }
}
