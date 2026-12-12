package com.nimzz.nimstream.ui.streak

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimzz.nimstream.data.LibraryRepository
import com.nimzz.nimstream.data.manga.MangaLibrary
import com.nimzz.nimstream.util.epochDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/** Emits once a minute so "today" rolls over at midnight while a screen stays open. */
private fun minuteTicker(): Flow<Unit> = flow {
    while (true) {
        emit(Unit)
        delay(60_000)
    }
}

/** The set of epoch days with activity: the streak's input, also reported to the community leaderboard. */
fun activeDaysFlow(library: LibraryRepository, manga: MangaLibrary): Flow<Set<Int>> =
    combine(library.watchDaily, manga.allHistory, library.allHistory) { daily, mangaRows, animeRows ->
        activeDays(daily, mangaRows.map { it.updatedAt }, animeWatchedAt = animeRows.map { it.updatedAt })
    }.flowOn(Dispatchers.Default)

/** The streak from watch time and manga reading, the same source for the card and the widget. */
fun streakFlow(library: LibraryRepository, manga: MangaLibrary): Flow<StreakState> =
    combine(library.watchDaily, manga.allHistory, library.allHistory, minuteTicker()) { daily, mangaRows, animeRows, _ ->
        val days = activeDays(daily, mangaRows.map { it.updatedAt }, animeWatchedAt = animeRows.map { it.updatedAt })
        computeStreak(days, epochDay(System.currentTimeMillis()))
    }.flowOn(Dispatchers.Default)

class StreakViewModel(library: LibraryRepository, manga: MangaLibrary) : ViewModel() {
    val state: StateFlow<StreakState> = streakFlow(library, manga)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StreakState.Empty)
}
