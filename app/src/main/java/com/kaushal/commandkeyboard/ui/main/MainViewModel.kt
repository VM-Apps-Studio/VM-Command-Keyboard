package com.kaushal.commandkeyboard.ui.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kaushal.commandkeyboard.ckApp
import com.kaushal.commandkeyboard.data.repo.ItemRow
import com.kaushal.commandkeyboard.data.repo.Library
import com.kaushal.commandkeyboard.domain.LibraryFilter
import com.kaushal.commandkeyboard.domain.ListFilter
import com.kaushal.commandkeyboard.domain.SortOrder
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed class LoadState {
    data object Loading : LoadState()
    data class Ready(val library: Library) : LoadState()
    data class Error(val error: Throwable) : LoadState()
}

data class LibraryView(val state: LoadState, val rows: List<ItemRow>, val query: String)

/** Holds search text and filters so they survive the editor round-trip and rotation. */
@OptIn(FlowPreview::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = app.ckApp.library
    private val settings = app.ckApp.settings

    val query = MutableStateFlow("")
    val filter = MutableStateFlow(ListFilter.ALL)
    val categoryId = MutableStateFlow<Long?>(null)
    val sort = MutableStateFlow(SortOrder.TITLE_AZ)
    val favoritesFirst = MutableStateFlow(settings.favoritesFirst)

    val libraryState: StateFlow<LoadState> = repo.observeLibrary()
        .map<Library, LoadState> { LoadState.Ready(it) }
        .catch { emit(LoadState.Error(it)) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, LoadState.Loading)

    private val debouncedQuery = query.debounce(120)

    val view: StateFlow<LibraryView> = combine(
        libraryState, debouncedQuery, filter, categoryId, combine(sort, favoritesFirst) { s, f -> s to f }
    ) { state, q, f, cat, sf ->
        val rows = if (state is LoadState.Ready) LibraryFilter.apply(state.library, q, f, cat, sf.first, sf.second) else emptyList()
        LibraryView(state, rows, q)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, LibraryView(LoadState.Loading, emptyList(), ""))

    fun refreshSettings() { favoritesFirst.value = settings.favoritesFirst }
}
