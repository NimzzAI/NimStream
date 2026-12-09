package com.nimzz.nimstream.util

import androidx.compose.runtime.Composable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import com.nimzz.nimstream.AppContainer
import com.nimzz.nimstream.NimApp

private fun CreationExtras.container(): AppContainer = (this[APPLICATION_KEY] as NimApp).container

/** `val vm: HomeViewModel = nimViewModel { c, _ -> HomeViewModel(c.animeRepository) }` */
@Composable
inline fun <reified VM : ViewModel> nimViewModel(
    key: String? = null,
    crossinline create: (AppContainer, SavedStateHandle) -> VM,
): VM = viewModel(
    key = key,
    factory = viewModelFactory {
        initializer { create(containerOf(this), createSavedStateHandle()) }
    },
)

@PublishedApi
internal fun containerOf(extras: CreationExtras): AppContainer = extras.container()
