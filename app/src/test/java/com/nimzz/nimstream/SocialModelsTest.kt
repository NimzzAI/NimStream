package com.nimzz.nimstream

import com.nimzz.nimstream.data.social.Comment
import com.nimzz.nimstream.data.social.ContentKey
import com.nimzz.nimstream.data.social.Role
import com.nimzz.nimstream.data.social.SocialUser
import com.nimzz.nimstream.data.social.groupThreads
import com.nimzz.nimstream.data.social.isPlausibleEmail
import com.nimzz.nimstream.data.social.isValidUsername
import com.nimzz.nimstream.data.social.parseIso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialModelsTest {
    private val user = SocialUser("u", "name", "Name", 1, Role.USER)
    private fun comment(id: Long, parent: Long? = null) = Comment(id, "t", parent, "b", 0, id, user)

    @Test fun parsesPostgrestTimestamps() {
        assertEquals(1_765_344_000_000L, parseIso("2025-12-10T05:20:00.123456+00:00"))
        assertEquals(0L, parseIso(""))
        assertEquals(0L, parseIso("garbage"))
    }

    @Test fun rolesParseAndUnknownFallsBackToUser() {
        assertEquals(Role.OWNER, Role.parse("owner"))
        assertEquals(Role.MODERATOR, Role.parse("moderator"))
        assertEquals(Role.USER, Role.parse("admin"))
        assertTrue(Role.MODERATOR.isStaff)
        assertFalse(Role.USER.isStaff)
    }

    @Test fun usernameAndEmailRulesMatchTheDatabase() {
        assertTrue(isValidUsername("nim_stream9"))
        assertFalse(isValidUsername("ab"))
        assertFalse(isValidUsername("has space"))
        assertFalse(isValidUsername("a".repeat(21)))
        assertTrue(isPlausibleEmail(" a@b.co "))
        assertFalse(isPlausibleEmail("a@b"))
    }

    @Test fun contentKeysAreClampedToTheColumnLimit() {
        assertEquals("anime:1:2", ContentKey.episode("1", "2"))
        assertEquals(200, ContentKey.chapter("m".repeat(300), "c").length)
    }

    @Test fun repliesNestUnderTheirParentAndOrphansBecomeRoots() {
        // Newest first, as the server returns them.
        val list = listOf(comment(5, parent = 1), comment(4), comment(3, parent = 1), comment(2, parent = 99), comment(1))
        val threads = groupThreads(list)
        assertEquals(listOf(4L, 2L, 1L), threads.map { it.root.id })
        assertEquals(listOf(3L, 5L), threads.first { it.root.id == 1L }.replies.map { it.id })
    }
}

class ImagePrepTest {
    @org.junit.Test fun cropRect_wideSourceForSquare_cutsSidesEvenly() {
        val r = com.nimzz.nimstream.data.social.ImagePrep.cropRect(2000, 1000, 384, 384)
        org.junit.Assert.assertArrayEquals(intArrayOf(500, 0, 1000, 1000), r)
    }

    @org.junit.Test fun cropRect_tallSourceForBanner_keepsMiddleBand() {
        val r = com.nimzz.nimstream.data.social.ImagePrep.cropRect(1200, 1200, 1200, 400)
        org.junit.Assert.assertArrayEquals(intArrayOf(0, 400, 1200, 400), r)
    }

    @org.junit.Test fun cropRect_sameAspect_isWholeImage() {
        val r = com.nimzz.nimstream.data.social.ImagePrep.cropRect(3600, 1200, 1200, 400)
        org.junit.Assert.assertArrayEquals(intArrayOf(0, 0, 3600, 1200), r)
    }

    @org.junit.Test fun sampleSize_neverDecodesBelowTarget() {
        val p = com.nimzz.nimstream.data.social.ImagePrep
        org.junit.Assert.assertEquals(8, p.sampleSize(4000, 4000, 384, 384))
        org.junit.Assert.assertEquals(1, p.sampleSize(500, 500, 384, 384))
        org.junit.Assert.assertEquals(2, p.sampleSize(3000, 1000, 1200, 400))
    }

    @org.junit.Test fun mediaUrl_isBuiltFromServerAndOwnId() {
        val m = com.nimzz.nimstream.data.social.SocialMedia
        m.base = "https://proj.example"
        org.junit.Assert.assertEquals("https://proj.example/storage/v1/object/public/avatars/u1/avatar.jpg?v=7", m.url("avatars", "u1", "avatar.jpg", 7))
        org.junit.Assert.assertNull(m.url("avatars", "u1", "avatar.jpg", 0))
        m.base = ""
        org.junit.Assert.assertNull(m.url("avatars", "u1", "avatar.jpg", 7))
    }
}
