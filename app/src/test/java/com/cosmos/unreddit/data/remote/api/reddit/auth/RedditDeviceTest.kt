package com.cosmos.unreddit.data.remote.api.reddit.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RedditDeviceTest {
    @Test
    fun `uuid is valid UUID format`() {
        val device = RedditDevice()
        val uuidRegex = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
        assertTrue("UUID '${device.uuid}' doesn't match format", uuidRegex.matches(device.uuid))
    }

    @Test
    fun `appVersion is from RedditAppVersions list`() {
        val device = RedditDevice()
        assertTrue(
            "appVersion '${device.appVersion}' not in list",
            device.appVersion in RedditAppVersions.LIST,
        )
    }

    @Test
    fun `userAgent contains Reddit prefix and Android version`() {
        val device = RedditDevice()
        assertTrue("UA should start with Reddit/", device.userAgent.startsWith("Reddit/"))
        assertTrue("UA should contain /Android ", "/Android " in device.userAgent)
    }

    @Test
    fun `androidVersion is between 10 and 16`() {
        val actualVersions: List<Int> = (1..ANDROID_SAMPLE_SIZE).map { RedditDevice().androidVersion }
        assertTrue("Android version out of range", actualVersions.all { version: Int -> version in 10..16 })
    }

    @Test
    fun `app versions are recent releases newest first`() {
        val expectedFormat: Regex = Regex("""^Version 2026\.\d{2}\.\d/Build 26\d{5}$""")
        val expectedLatest: String = "Version 2026.49.0/Build 2649041"
        val actualVersions: List<String> = RedditAppVersions.LIST.toList()
        assertTrue(actualVersions.all { version: String -> expectedFormat.matches(version) })
        assertEquals(actualVersions.first(), RedditAppVersions.LATEST)
        assertEquals(expectedLatest, RedditAppVersions.LATEST)
    }

    @Test
    fun `qos is a positive decimal string`() {
        val device = RedditDevice()
        val qosValue = device.qos.toDoubleOrNull()
        assertNotNull("qos should be a valid decimal", qosValue)
        assertTrue("qos should be positive", qosValue!! > 0)
    }

    @Test
    fun `codecs starts with available-codecs prefix`() {
        val device = RedditDevice()
        assertTrue(
            "codecs should start with 'available-codecs='",
            device.codecs.startsWith("available-codecs="),
        )
        assertTrue("codecs should contain video/avc", "video/avc" in device.codecs)
    }

    @Test
    fun `each instance generates unique values`() {
        val devices = (1..20).map { RedditDevice() }
        val uniqueUuids = devices.map { it.uuid }.toSet()
        assertEquals("Expected 20 unique UUIDs", 20, uniqueUuids.size)
    }

    @Test
    fun `spoofHeaders exposes the android token fingerprint`() {
        val device: RedditDevice = RedditDevice()
        val actualHeaders: Map<String, String> = device.spoofHeaders
        assertEquals(device.userAgent, actualHeaders["User-Agent"])
        assertEquals(device.uuid, actualHeaders["x-reddit-device-id"])
        assertEquals(device.qos, actualHeaders["x-reddit-qos"])
        assertEquals("algo=no-retry", actualHeaders["x-reddit-retry"])
        assertEquals("1", actualHeaders["x-reddit-compression"])
        assertEquals(device.codecs.substringAfter("="), actualHeaders[device.codecs.substringBefore("=")])
        assertEquals(
            listOf(
                "User-Agent",
                "x-reddit-device-id",
                "x-reddit-qos",
                "x-reddit-retry",
                "x-reddit-compression",
                device.codecs.substringBefore("="),
            ),
            actualHeaders.keys.toList(),
        )
    }

    private companion object {
        private const val ANDROID_SAMPLE_SIZE: Int = 200
    }
}
