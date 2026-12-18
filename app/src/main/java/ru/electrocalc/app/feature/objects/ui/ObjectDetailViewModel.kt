package ru.electrocalc.app.feature.objects.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.electrocalc.app.data.ProjectRepository
import ru.electrocalc.app.data.WorkRepository
import ru.electrocalc.app.data.db.WorkEntry
import ru.electrocalc.app.data.model.SitePackage
import javax.inject.Inject

@HiltViewModel
class ObjectDetailViewModel @Inject constructor(
    private val repo: ProjectRepository,
    private val works: WorkRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<SitePackage?>(null)
    val state: StateFlow<SitePackage?> = _state.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    fun load(id: String) {
        viewModelScope.launch {
            _error.value = null
            runCatching { repo.load(id) }
                .onSuccess { _state.value = it }
                .onFailure { _error.value = it.message ?: "Неизвестная ошибка" }
        }
    }

    /** Кнопка «Выполнил»: запись в учёт работ с привязкой к проекту + отправка в облако. */
    fun markDone(
        projectId: String, date: String, address: String, source: String,
        worksText: String, area: Double?, income: Long,
    ) {
        viewModelScope.launch {
            works.add(
                WorkEntry(date = date, dateText = date, address = address, source = source,
                    works = worksText, areaM2 = area, income = income, projectId = projectId)
            )
            _toast.value = "Добавлено в учёт работ"
            runCatching { works.syncWorks() }
                .onSuccess { _toast.value = "Добавлено в учёт и отправлено в облако" }
        }
    }

    fun consumeToast() { _toast.value = null }
}