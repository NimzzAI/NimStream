package com.nimzz.nimstream

import com.nimzz.nimstream.ui.detail.DetailActionLabel
import com.nimzz.nimstream.ui.detail.SplitMenuItem
import com.nimzz.nimstream.ui.detail.detailActionLabel
import com.nimzz.nimstream.ui.detail.splitMenuItems
import org.junit.Assert.assertEquals
import org.junit.Test

class DetailActionTest {
    @Test fun resumeWinsOverTarget() = assertEquals(DetailActionLabel.Continue("3"), detailActionLabel("3", "1"))

    @Test fun targetWithoutResumeIsWatch() = assertEquals(DetailActionLabel.Watch("1"), detailActionLabel(null, "1"))

    @Test fun nothingIsLoading() = assertEquals(DetailActionLabel.Loading, detailActionLabel(null, null))

    @Test fun noTargetOnlyOffersQuality() =
        assertEquals(listOf(SplitMenuItem.DefaultQuality), splitMenuItems(false, false, false, false))

    @Test fun freshTarget() = assertEquals(
        listOf(SplitMenuItem.Download, SplitMenuItem.MarkWatched, SplitMenuItem.DefaultQuality),
        splitMenuItems(true, false, false, false),
    )

    @Test fun finishedAndDownloaded() = assertEquals(
        listOf(SplitMenuItem.Restart, SplitMenuItem.MarkUnwatched, SplitMenuItem.DefaultQuality),
        splitMenuItems(true, true, true, true),
    )
}
