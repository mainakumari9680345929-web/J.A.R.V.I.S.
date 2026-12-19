package com.example.jarvis

import org.junit.Assert.assertEquals
import org.junit.Test

class BuildConfigurationTest {
    @Test
    fun applicationUsesExpectedPackageAndVersion() {
        assertEquals("com.example.jarvis", BuildConfig.APPLICATION_ID)
        assertEquals("0.4.0", BuildConfig.VERSION_NAME)
    }
}
