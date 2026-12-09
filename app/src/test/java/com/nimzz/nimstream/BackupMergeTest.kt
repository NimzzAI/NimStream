package com.nimzz.nimstream

import com.nimzz.nimstream.data.backup.mergeDaily
import com.nimzz.nimstream.data.backup.mergeHistory
import com.nimzz.nimstream.data.backup.mergeNovelProgress
import com.nimzz.nimstream.data.backup.mergeProfile
import com.nimzz.nimstream.data.backup.mergeQuests
import com.nimzz.nimstream.data.backup.newBorders
import com.nimzz.nimstream.data.backup.newCounted
import com.nimzz.nimstream.data.backup.mergePreferences
import com.nimzz.nimstream.data.backup.mergeSearches
import com.nimzz.nimstream.data.backup.newFavorites
import com.nimzz.nimstream.data.local.BorderEntity
import com.nimzz.nimstream.data.local.CountedEntity
import com.nimzz.nimstream.data.local.NovelProgressEntity
import com.nimzz.nimstream.data.local.ProfileEntity
import com.nimzz.nimstream.data.local.QuestEntity
import com.nimzz.nimstream.data.local.ContentPreferenceEntity
import com.nimzz.nimstream.data.local.FavoriteEntity
import com.nimzz.nimstream.data.local.SearchHistoryEntity
import com.nimzz.nimstream.data.local.WatchDailyEntity
import com.nimzz.nimstream.data.local.WatchHistoryEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupMergeTest {
    private fun h(ep: String, at: Long) = WatchHistoryEntity(ep, "a", "", "", "", "1", "", "", 10, 100, at)
    private fun fav(id: String, title: String) = FavoriteEntity(id, title, "", "", "TV", "", "", "", 0)

    @Test fun historyNewerBackupWins() = assertEquals(listOf(h("e1", 200)), mergeHistory(listOf(h("e1", 100)), listOf(h("e1", 200))))

    @Test fun historyNewerLocalKept() = assertEquals(emptyList<WatchHistoryEntity>(), mergeHistory(listOf(h("e1", 300)), listOf(h("e1", 200))))

    @Test fun historyMissingLocallyAdded() = assertEquals(listOf(h("e2", 50)), mergeHistory(emptyList(), listOf(h("e2", 50))))

    @Test fun mergeDailyTakesMax() {
        assertEquals(
            listOf(WatchDailyEntity(11, 7000)),
            mergeDaily(listOf(WatchDailyEntity(10, 5000)), listOf(WatchDailyEntity(10, 3000), WatchDailyEntity(11, 7000))),
        )
        assertEquals(listOf(WatchDailyEntity(10, 3000)), mergeDaily(listOf(WatchDailyEntity(10, 1000)), listOf(WatchDailyEntity(10, 3000))))
    }

    @Test fun mergeDailyIsIdempotent() {
        val local = listOf(WatchDailyEntity(10, 1000), WatchDailyEntity(12, 9000))
        val backup = listOf(WatchDailyEntity(10, 3000), WatchDailyEntity(11, 7000), WatchDailyEntity(12, 2000))
        val once = (local.associateBy { it.day } + mergeDaily(local, backup).associateBy { it.day }).values.toList()
        assertEquals(emptyList<WatchDailyEntity>(), mergeDaily(once, backup))
    }

    @Test fun searchesNewerWins() {
        val merged = mergeSearches(listOf(SearchHistoryEntity("frieren", 10)), listOf(SearchHistoryEntity("frieren", 20), SearchHistoryEntity("dandadan", 5)))
        assertEquals(setOf(SearchHistoryEntity("frieren", 20), SearchHistoryEntity("dandadan", 5)), merged.toSet())
    }

    @Test fun favoritesLocalNotOverwritten() =
        assertEquals(listOf(fav("b", "B")), newFavorites(listOf(fav("a", "Lokal")), listOf(fav("a", "Lama"), fav("b", "B"))))

    private fun pref(id: String, at: Long, notify: String = "DEFAULT") =
        ContentPreferenceEntity("ANIME:$id", "ANIME", id, notifyMode = notify, updatedAt = at)

    @Test fun preferencesNewerBackupWins() =
        assertEquals(listOf(pref("a", 200, "ALL")), mergePreferences(listOf(pref("a", 100)), listOf(pref("a", 200, "ALL"))))

    @Test fun preferencesNewerLocalKept() =
        assertEquals(emptyList<ContentPreferenceEntity>(), mergePreferences(listOf(pref("a", 300, "OFF")), listOf(pref("a", 200))))

    @Test fun preferencesMissingLocallyAdded() =
        assertEquals(listOf(pref("b", 50)), mergePreferences(emptyList(), listOf(pref("b", 50))))

    @Test fun preferencesRestoreIsIdempotent() {
        val local = listOf(pref("a", 300))
        val backup = listOf(pref("a", 200), pref("b", 100))
        val once = (local + mergePreferences(local, backup)).associateBy { it.key }.values.toList()
        assertEquals(emptyList<ContentPreferenceEntity>(), mergePreferences(once, backup))
    }

    @Test fun novelProgressNewerWins() {
        val local = listOf(NovelProgressEntity("a", "A", chapterNumber = 5, updatedAt = 10), NovelProgressEntity("b", "B", chapterNumber = 1, updatedAt = 10))
        val backup = listOf(NovelProgressEntity("a", "A", chapterNumber = 9, updatedAt = 20), NovelProgressEntity("b", "B", chapterNumber = 7, updatedAt = 5), NovelProgressEntity("c", "C", chapterNumber = -3, updatedAt = 1))
        assertEquals(listOf("a" to 9, "c" to 0), mergeNovelProgress(local, backup).map { it.slug to it.chapterNumber })
    }

    @Test fun profileXpMaxNotSumAndLocalWins() {
        val local = ProfileEntity(1, "Pino", 100, "ocean")
        val m = mergeProfile(local, ProfileEntity(1, "Other", 250, "gold"))!!
        assertEquals(Triple("Pino", 250L, "ocean"), Triple(m.name, m.xp, m.equippedBorder))
        assertEquals(100L, mergeProfile(local, ProfileEntity(1, "x", 40, null))!!.xp)
    }

    @Test fun blankLocalNameAndNullBorderTakeBackup() {
        val m = mergeProfile(ProfileEntity(1, "", 0, null), ProfileEntity(1, "Pino", 5, "gold"))!!
        assertEquals(Pair("Pino", "gold"), m.name to m.equippedBorder)
        assertEquals(0L, mergeProfile(null, ProfileEntity(1, "n", -50, null))!!.xp)
    }

    @Test fun questClaimedStaysClaimedAndProgressMax() {
        val local = listOf(QuestEntity("q1", 5, 1), QuestEntity("q2", 2, 0))
        val backup = listOf(QuestEntity("q1", 3, 0), QuestEntity("q2", 4, 1), QuestEntity("q3", -1, 0))
        assertEquals(listOf(QuestEntity("q2", 4, 1), QuestEntity("q3", 0, 0)), mergeQuests(local, backup))
    }

    @Test fun countedAndBordersAreUnions() {
        assertEquals(listOf(CountedEntity("b")), newCounted(listOf(CountedEntity("a")), listOf(CountedEntity("a"), CountedEntity("b"))))
        assertEquals(listOf(BorderEntity("ocean")), newBorders(listOf(BorderEntity("gold")), listOf(BorderEntity("gold"), BorderEntity("ocean"), BorderEntity("bogus"))))
    }

    @Test fun importedProfileValuesAreCapped() {
        val huge = ProfileEntity(1, "n".repeat(200), Long.MAX_VALUE, "bogus")
        val fresh = mergeProfile(null, huge)!!
        assertEquals(Triple(10_000_000L, 64, null), Triple(fresh.xp, fresh.name.length, fresh.equippedBorder))
        val merged = mergeProfile(ProfileEntity(1, "", 5, null), huge)!!
        assertEquals(Triple(10_000_000L, 64, null), Triple(merged.xp, merged.name.length, merged.equippedBorder))
        assertEquals("gold", mergeProfile(ProfileEntity(1, "a", 5, null), ProfileEntity(1, "b", 1, "gold"))!!.equippedBorder)
    }

    @Test fun importedQuestProgressIsCappedAtTheTarget() {
        val out = mergeQuests(emptyList(), listOf(QuestEntity("watch_episodes", Int.MAX_VALUE, 0), QuestEntity("mystery", Int.MAX_VALUE, 0)))
        assertEquals(listOf(5, 1_000_000), out.map { it.progress })
    }
}
