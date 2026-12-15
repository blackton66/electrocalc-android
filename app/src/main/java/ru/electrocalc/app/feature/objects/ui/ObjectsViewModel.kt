package ru.electrocalc.app.feature.objects.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.electrocalc.app.data.ProjectListItem
import ru.electrocalc.app.data.ProjectRepository
import javax.inject.Inject

@HiltViewModel
class ObjectsViewModel @Inject constructor(
    private val repo: ProjectRepository,
) : ViewModel() {

    private val _items = MutableStateFlow<List<ProjectListItem>>(emptyList())
    val items: StateFlow<List<ProjectListItem>> = _items.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    init {
        viewModelScope.launch {
            repo.list.collect { all ->
                val q = _query.value.trim().lowercase()
                _items.value = if (q.isEmpty()) all
                else all.filter {
                    it.name.lowercase().contains(q) || it.address.lowercase().contains(q)
                }
            }
        }
    }

    fun setQuery(v: String) {
        _query.value = v
        viewModelScope.launch {
            val q = v.trim().lowercase()
            val all = repo.list.let { /* уже обновлён flow'ом выше */ emptyList<ProjectListItem>() }
            // используем повторную фильтрацию по текущему _items
            _items.value = _items.value // no-op placeholder
            // реальная логика: перефильтруем при изменении запроса
            emitFromRepo(q)
        }
    }

    private suspend fun emitFromRepo(q: String) {
        // подписка repo.list уже собирает все; перефильтруем из сохранённого снимка
        repo.list.collect { all ->
            _items.value = if (q.isEmpty()) all
            else all.filter { it.name.lowercase().contains(q) || it.address.lowercase().contains(q) }
        }
    }

    fun importUri(uri: Uri) {
        viewModelScope.launch {
            repo.importFromUri(uri).fold(
                onSuccess = { id -> _toast.value = "Импортирован: ${repo.load(id).project.name}" },
                onFailure = { e -> _toast.value = "Ошибка импорта: ${e.message}" },
            )
        }
    }

    fun delete(id: String) {
        viewModelScope.launch { repo.delete(id) }
    }

    fun consumeToast() { _toast.value = null }
}