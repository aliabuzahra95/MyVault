package com.myvault.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.myvault.app.data.quran.QuranSearchQuery
import com.myvault.app.data.quran.QuranTextRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
internal class QuranSearchViewModel @Inject constructor(
    private val repository: QuranTextRepository,
) : ViewModel() {
    suspend fun search(request: QuranSearchQuery, chapterType: String) =
        repository.searchVerses(request, chapterType)
}
