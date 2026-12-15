package ru.electrocalc.app.feature.objects.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.electrocalc.app.data.ProjectRepository
import ru.electrocalc.app.data.model.SitePackage
import javax.inject.Inject

@HiltViewModel
class ObjectDetailViewModel @Inject constructor(
    private val repo: ProjectRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<SitePackage?>(null)
    val state: StateFlow<SitePackage?> = _state.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun load(id: String) {
        viewModelScope.launch {
            _error.value = null
            runCatching { repo.load(id) }
                .onSuccess { _state.value = it }
                .onFailure { _error.value = it.message ?: "Неизвестная ошибка" }
        }
    }
}