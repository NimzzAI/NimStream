package com.nimzz.nimstream

import com.nimzz.nimstream.data.remote.releaseFromTag
import com.nimzz.nimstream.data.remote.tagFromReleaseLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GitHubFallbackTest {
    @Test fun readsTheTagFromTheRedirect() {
        assertEquals("v2.7.0", tagFromReleaseLocation("https://github.com/NimzzAI/NimStream/releases/tag/v2.7.0"))
        assertNull(tagFromReleaseLocation(null))
        assertNull(tagFromReleaseLocation("https://github.com/NimzzAI/NimStream/releases"))
    }

    @Test fun rebuildsTheReleaseFromItsTag() {
        val r = releaseFromTag("NimzzAI/NimStream", "v2.7.0")
        assertEquals("v2.7.0", r.tagName)
        assertEquals(
            "https://github.com/NimzzAI/NimStream/releases/download/v2.7.0/NimStream-2.7.0.apk",
            r.assets.single().url,
        )
    }
}
