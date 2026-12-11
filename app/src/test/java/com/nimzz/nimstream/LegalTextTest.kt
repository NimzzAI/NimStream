package com.nimzz.nimstream

import android.app.Application
import com.nimzz.nimstream.ui.legal.LegalText
import com.nimzz.nimstream.ui.legal.THIRD_PARTY_HOSTS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "id", application = Application::class)
class LegalTextTest {
    @Test fun indonesianSections() {
        val res = testResources()
        assertEquals(12, LegalText.privacy(res).split("\n\n").size)
        assertEquals(10, LegalText.terms(res).split("\n\n").size)
        assertTrue(LegalText.privacy(res).contains("RINGKASAN\nNimStream bisa dipakai tanpa akun"))
        assertTrue(LegalText.about(res).contains("Repositori: ${LegalText.DEVELOPER_WEB}"))
        THIRD_PARTY_HOSTS.flatMap { it.domains }.forEach { assertTrue(it, LegalText.privacy(res).contains(it)) }
    }

    @Config(qualifiers = "en")
    @Test fun englishSections() {
        val res = testResources()
        assertEquals(12, LegalText.privacy(res).split("\n\n").size)
        assertEquals(10, LegalText.terms(res).split("\n\n").size)
        assertTrue(LegalText.privacy(res).contains("SUMMARY\nNimStream works without an account"))
        assertTrue(LegalText.about(res).contains("DEVELOPER\n${LegalText.DEVELOPER_NAME}"))
        THIRD_PARTY_HOSTS.flatMap { it.domains }.forEach { assertTrue(it, LegalText.privacy(res).contains(it)) }
        assertTrue(LegalText.privacy(res).contains("mangatranslate"))
    }

    @Test fun aboutNamesDeveloperAndRepository() {
        val about = LegalText.about(testResources())
        assertTrue(about.contains(LegalText.DEVELOPER_NAME))
        assertTrue(about.contains(LegalText.DEVELOPER_WEB))
    }
}
