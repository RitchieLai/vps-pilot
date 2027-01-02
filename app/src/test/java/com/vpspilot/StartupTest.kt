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
    @Test fun languageIsResolvedOnEveryRead() {
        val previous = com.vpspilot.core.model.AppLanguage.english
        try {
            val error = com.vpspilot.core.model.VpnError.AUTH_FAILED
            com.vpspilot.core.model.AppLanguage.english = true
            check(error.displayName == "Authentication failed")
            com.vpspilot.core.model.AppLanguage.english = false
            check(error.displayName == "认证失败")
        } finally { com.vpspilot.core.model.AppLanguage.english = previous }
    }

    @Test fun clearRestoresFirstUseVerification() {
        val store = com.vpspilot.data.ssh.security.PrefsHostKeyStore(org.robolectric.RuntimeEnvironment.getApplication())
        val verifier = com.vpspilot.data.ssh.security.DefaultHostKeyVerifier(store)
        val host = "fixture.invalid"
        store.put(host, 22, "first")
        store.put(host, 2222, "second")
        check(store.all()["$host:22"] == "first")
        check(verifier.verify(host, 22, "ssh-ed25519", "changed") is com.vpspilot.data.ssh.HostKeyCheckResult.Mismatch)
        store.remove(host, 22)
        check(verifier.verify(host, 22, "ssh-ed25519", "changed") is com.vpspilot.data.ssh.HostKeyCheckResult.NeedConfirm)
        check(store.get(host, 2222) == "second")
    }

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
