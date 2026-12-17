package com.dotroid.ee.integrationlab

import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CrossProcessProbeTest {
    @Test
    fun thisProcessIsNotAppB() {
        val pkg = InstrumentationRegistry.getInstrumentation().targetContext.packageName
        assertNotEquals("com.dotroid.ee", pkg)
    }

    @Test
    fun appBVisualCheckStaysBlockedUntilThePackageIsInstalled() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val installed = try {
            context.packageManager.getPackageInfo("com.dotroid.ee", 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
        assumeTrue("App B is not installed, so UI Automator qualification is blocked", installed)
        assertNotNull(UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()))
    }
}
