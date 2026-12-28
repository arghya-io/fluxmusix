package com.fluxmusic.app.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fluxmusic.app.innertube.YouTube
import com.fluxmusic.app.innertube.models.YTItem
import com.fluxmusic.app.innertube.models.filterExplicit
import com.fluxmusic.app.innertube.models.filterVideo
import com.fluxmusic.app.constants.HideExplicitKey
import com.fluxmusic.app.constants.HideVideoKey
import com.fluxmusic.app.db.MusicDatabase
import com.fluxmusic.app.db.entities.SearchHistory
import com.fluxmusic.app.utils.dataStore
import com.fluxmusic.app.utils.get
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OnlineSearchSuggestionViewModel
@Inject
constructor(
    @ApplicationContext val context: Context,
    database: MusicDatabase,
) : ViewModel() {
    val query = MutableStateFlow("")
    private val _trendingItems = MutableStateFlow<List<YTItem>>(emptyList())
    private val _isTrendingLoading = MutableStateFlow(true)
    private val _viewState = MutableStateFlow(SearchSuggestionViewState(isTrendingLoading = true))
    val viewState = _viewState.asStateFlow()

    init {
        viewModelScope.launch {
            _isTrendingLoading.value = true
            YouTube.getChartsPage()
                .onSuccess { page ->
                    val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                    val hideVideo = context.dataStore.get(HideVideoKey, false)
                    val items = page.sections
                        .flatMap { it.items }
                        .distinctBy { it.id }
                        .filterExplicit(hideExplicit)
                        .filterVideo(hideVideo)
                        .take(20)
                    _trendingItems.value = items
                }
                .onFailure {
                    _trendingItems.value = emptyList()
                }
            _isTrendingLoading.value = false
        }

        viewModelScope.launch {
            query
                .flatMapLatest { currentQuery ->
                    if (currentQuery.isEmpty()) {
                        combine(
                            database.searchHistory(),
                            _trendingItems,
                            _isTrendingLoading,
                        ) { history, trending, loading ->
                            SearchSuggestionViewState(
                                history = history,
                                trendingItems = trending,
                                isTrendingLoading = loading,
                            )
                        }
                    } else {
                        val result = YouTube.searchSuggestions(currentQuery).getOrNull()
                        database
                            .searchHistory(currentQuery)
                            .map { it.take(3) }
                            .map { history ->
                                SearchSuggestionViewState(
                                    history = history,
                                    suggestions =
                                    result
                                        ?.queries
                                        ?.filter { q ->
                                            history.none { it.query == q }
                                        }.orEmpty(),
                                    items = result
                                        ?.recommendedItems
                                        ?.filterExplicit(
                                            context.dataStore.get(
                                                HideExplicitKey,
                                                false,
                                            ),
                                        )
                                        ?.filterVideo(context.dataStore.get(HideVideoKey, false)).orEmpty(),
                                )
                            }
                    }
                }.collect {
                    _viewState.value = it
                }
        }
    }
}

data class SearchSuggestionViewState(
    val history: List<SearchHistory> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val items: List<YTItem> = emptyList(),
    val trendingItems: List<YTItem> = emptyList(),
    val isTrendingLoading: Boolean = false,
)
