package com.nimzz.nimstream.ui.navigation

import com.nimzz.nimstream.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ModeTopBarTest {
    @Test fun centreButtonNamesTheTargetMode() {
        assertEquals(R.string.mode_manga, modeTarget(reading = false))
        assertEquals(R.string.mode_anime, modeTarget(reading = true))
    }

    @Test fun switchSitsInTheBottomBarNotTheTopBar() {
        val nav = File("src/main/java/com/nimzz/nimstream/ui/navigation/NimNavHost.kt").readText()
        val top = File("src/main/java/com/nimzz/nimstream/ui/navigation/ModeTopBar.kt").readText()
        assertEquals(2, Regex("ModeNavButton\\(").findAll(nav).count()) // bottom bar + rail
        assertFalse(top.contains("ToggleButton"))
        assertTrue(top.contains("role = Role.Switch"))
    }

    @Test fun libraryTabIconFollowsMode() {
        assertEquals(Tab.LIBRARY.icon, tabIcon(Tab.LIBRARY, reading = false, selected = false))
        assertNotSame(Tab.LIBRARY.icon, tabIcon(Tab.LIBRARY, reading = true, selected = false))
        assertEquals(Tab.HOME.selectedIcon, tabIcon(Tab.HOME, reading = true, selected = true))
    }
}
