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
    @org.junit.Test fun loadSampleSize_keepsLongestSideUnderCap() {
        val p = com.nimzz.nimstream.data.social.ImagePrep
        org.junit.Assert.assertEquals(1, p.loadSampleSize(1500, 1000, 2048))
        org.junit.Assert.assertEquals(1, p.loadSampleSize(2048, 100, 2048))
        org.junit.Assert.assertEquals(2, p.loadSampleSize(4000, 3000, 2048))
        org.junit.Assert.assertEquals(4, p.loadSampleSize(8000, 6000, 2048))
    }

    @org.junit.Test fun cropTargets_matchTheBucketAspectRatios() {
        val avatar = com.nimzz.nimstream.data.social.CropTarget.AVATAR
        val banner = com.nimzz.nimstream.data.social.CropTarget.BANNER
        org.junit.Assert.assertEquals(avatar.outW, avatar.outH)
        org.junit.Assert.assertEquals(3, banner.outW / banner.outH)
        org.junit.Assert.assertTrue(avatar.maxBytes <= 300 * 1024)
        org.junit.Assert.assertTrue(banner.maxBytes <= 800 * 1024)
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

class CropMathTest {
    private val m = com.nimzz.nimstream.data.social.CropMath
    private val delta = 0.01f

    @org.junit.Test fun initial_centresTheImageAtCoverScale() {
        val t = m.initial(2000f, 1000f, 300f, 300f)
        org.junit.Assert.assertEquals(0.3f, t.scale, delta)
        val r = m.rect(t, 300f, 300f)
        org.junit.Assert.assertArrayEquals(floatArrayOf(500f, 0f, 1000f, 1000f), r, delta)
    }

    @org.junit.Test fun pan_cannotLeaveEmptyEdges() {
        val t0 = m.initial(2000f, 1000f, 300f, 300f)
        val right = m.apply(t0, 0f, 0f, 5000f, 0f, 1f, 2000f, 1000f, 300f, 300f)
        org.junit.Assert.assertEquals(0f, m.rect(right, 300f, 300f)[0], delta)
        val left = m.apply(t0, 0f, 0f, -5000f, 0f, 1f, 2000f, 1000f, 300f, 300f)
        org.junit.Assert.assertEquals(1000f, m.rect(left, 300f, 300f)[0], delta)
    }

    @org.junit.Test fun zoom_isLimitedBetweenCoverAndMax() {
        val t0 = m.initial(1000f, 1000f, 100f, 100f)
        val out = m.apply(t0, 50f, 50f, 0f, 0f, 0.1f, 1000f, 1000f, 100f, 100f)
        org.junit.Assert.assertEquals(t0.scale, out.scale, 0.0001f)
        val inn = m.apply(t0, 50f, 50f, 0f, 0f, 100f, 1000f, 1000f, 100f, 100f)
        org.junit.Assert.assertEquals(t0.scale * m.MAX_ZOOM, inn.scale, 0.0001f)
    }

    @org.junit.Test fun zoom_keepsThePointUnderTheFingersStill() {
        val t0 = m.initial(1000f, 1000f, 100f, 100f)
        val t1 = m.apply(t0, 50f, 50f, 0f, 0f, 2f, 1000f, 1000f, 100f, 100f)
        val before = (50f - t0.tx) / t0.scale
        val after = (50f - t1.tx) / t1.scale
        org.junit.Assert.assertEquals(before, after, delta)
    }

    @org.junit.Test fun rect_alwaysStaysInsideTheImage() {
        var t = m.initial(1600f, 900f, 360f, 120f)
        val moves = listOf(Triple(10f, -300f, 1.7f), Triple(200f, 500f, 0.5f), Triple(-9000f, 40f, 3f), Triple(0f, 9000f, 0.2f))
        for ((px, py, z) in moves) {
            t = m.apply(t, 180f, 60f, px, py, z, 1600f, 900f, 360f, 120f)
            val r = m.rect(t, 360f, 120f)
            org.junit.Assert.assertTrue(r[0] >= -delta && r[1] >= -delta)
            org.junit.Assert.assertTrue(r[0] + r[2] <= 1600f + delta && r[1] + r[3] <= 900f + delta)
            org.junit.Assert.assertEquals(3f, r[2] / r[3], 0.001f)
        }
    }
}
