package io.music_assistant.client.data

import io.music_assistant.sendspin.api.DeviceInfo

// The manufacturer keeps built-in player pairing working, including on older servers.
internal fun localPlayerDeviceInfo(isTelevision: Boolean, version: String) = DeviceInfo(
    productName = if (isTelevision) "MA Family Android TV" else "Mobile Application",
    manufacturer = "Music Assistant",
    softwareVersion = version,
)
