package com.gimpel.fari.feature.library.presentation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPermissionVisibilityTest {
    @Test
    fun `notification request visibility follows sdk and grant state`() {
        assertFalse(shouldShowNotificationPermissionAction(sdkVersion = 32, permissionGranted = false))
        assertTrue(shouldShowNotificationPermissionAction(sdkVersion = 33, permissionGranted = false))
        assertFalse(shouldShowNotificationPermissionAction(sdkVersion = 33, permissionGranted = true))
    }
}
