package com.cosmos.unreddit.data.remote.api.reddit.auth

import java.util.UUID
import kotlin.random.Random

internal class RedditDevice {
    val uuid: String = UUID.randomUUID().toString()
    val appVersion: String = RedditAppVersions.LIST[Random.nextInt(RedditAppVersions.LIST.size)]
    val androidVersion: Int = Random.nextInt(MINIMUM_ANDROID_VERSION, MAXIMUM_ANDROID_VERSION + 1)
    val userAgent: String = "Reddit/$appVersion/Android $androidVersion"
    val qos: String = String.format(java.util.Locale.US, "%.3f", Random.nextDouble(1.0, 100.0))
    val codecs: String =
        buildString {
            append("available-codecs=video/avc, video/hevc")
            if (Random.nextBoolean()) append(", video/x-vnd.on2.vp9")
        }
    val spoofHeaders: Map<String, String> =
        mapOf(
            "User-Agent" to userAgent,
            "x-reddit-device-id" to uuid,
            "x-reddit-qos" to qos,
            "x-reddit-retry" to "algo=no-retry",
            "x-reddit-compression" to "1",
            codecs.substringBefore("=") to codecs.substringAfter("="),
        )

    private companion object {
        private const val MINIMUM_ANDROID_VERSION: Int = 10
        private const val MAXIMUM_ANDROID_VERSION: Int = 16
    }
}
