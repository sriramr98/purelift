package com.purelift.wear

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = PureLiftWearApp::class)
class WearStartupSmokeTest {

    @Test
    fun wearMainActivityStartsWithoutCrash() {
        val controller = Robolectric.buildActivity(WearMainActivity::class.java).setup()
        val activity = controller.get()
        assertTrue("WearMainActivity unexpectedly finishing on startup", !activity.isFinishing)
        controller.pause().stop().destroy()
    }
}
