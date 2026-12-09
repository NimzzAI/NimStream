package com.nimzz.nimstream

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.nimzz.nimstream.data.local.SettingsStore
import com.nimzz.nimstream.ui.legal.Onboarding
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class OnboardingStoreTest {
    private fun store() = SettingsStore(ApplicationProvider.getApplicationContext<Context>())

    @Test fun onboardingFlagsSurviveWipeAndStayOutOfBackups() = runBlocking {
        val s = store()
        s.completeFirstRun(77)
        s.setThemeMode(com.nimzz.nimstream.data.local.ThemeMode.DARK)

        assertFalse(s.exportSettings().any { it.key == "first_run_done" || it.key == "last_seen_version_code" })
        s.clearUserData()

        assertEquals(Onboarding(true, 77), s.onboarding.first())
        assertEquals(com.nimzz.nimstream.data.local.ThemeMode.SYSTEM, s.settings.first().themeMode)
    }
}
