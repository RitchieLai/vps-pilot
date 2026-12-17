package com.vpspilot

import android.os.Looper
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = VpsPilotApplication::class)
class StartupTest {
    @Test fun excludesExceptionMessages() {
        val trace = StartupReport.summary(IllegalStateException("private-data", Exception("private-data")))
        check(!trace.contains("private-data") && trace.contains("IllegalStateException"))
    }
    @Test fun launchDashboard() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup()
        repeat(15) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            Thread.sleep(40)
        }
        check(!activity.get().isFinishing)
        activity.pause().stop().destroy()
    }
}
