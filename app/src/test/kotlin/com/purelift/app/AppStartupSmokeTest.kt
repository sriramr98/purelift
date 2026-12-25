package com.purelift.app

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = PureLiftApplication::class)
class AppStartupSmokeTest {

    @Test
    fun applicationSeedsCatalogAndMainActivityStartsCleanly() {
        val app = RuntimeEnvironment.getApplication() as PureLiftApplication
        assertNotNull(app.container)

        runBlocking {
            withTimeout(10_000L) {
                while (!app.container.isSeeded.value && app.container.startupError.value == null) {
                    Thread.sleep(50)
                }
            }
            assertNull("Startup seeding failed: ${app.container.startupError.value}", app.container.startupError.value)
            assertTrue(app.container.isSeeded.value)
            val exercises = app.container.exerciseRepo.getAll()
            assertTrue("Expected >= 500 seeded exercises, got ${exercises.size}", exercises.size >= 500)
        }

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertTrue("MainActivity unexpectedly finishing on startup", !activity.isFinishing)
        controller.pause().stop().destroy()
    }
}
