package com.example.tvbrave

import com.example.tvbrave.data.UpdateChecker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SemVer comparison used by the About screen's update checker. */
class UpdateCheckerTest {

    @Test
    fun `newer patch is detected`() {
        assertTrue(UpdateChecker.isNewer("v1.0.5", "1.0.4"))
    }

    @Test
    fun `newer minor is detected`() {
        assertTrue(UpdateChecker.isNewer("v1.1.0", "1.0.9"))
        assertTrue(UpdateChecker.isNewer("1.2.0", "1.1.9"))
    }

    @Test
    fun `newer major is detected`() {
        assertTrue(UpdateChecker.isNewer("v2.0.0", "1.9.9"))
    }

    @Test
    fun `same version is not newer`() {
        assertFalse(UpdateChecker.isNewer("v1.0.4", "1.0.4"))
        assertFalse(UpdateChecker.isNewer("1.0.4", "v1.0.4"))
    }

    @Test
    fun `older version is not newer`() {
        assertFalse(UpdateChecker.isNewer("v1.0.3", "1.0.4"))
        assertFalse(UpdateChecker.isNewer("v0.9.9", "1.0.0"))
    }

    @Test
    fun `invalid tags are never newer`() {
        assertFalse(UpdateChecker.isNewer("garbage", "1.0.4"))
        assertFalse(UpdateChecker.isNewer("", "1.0.4"))
    }
}
