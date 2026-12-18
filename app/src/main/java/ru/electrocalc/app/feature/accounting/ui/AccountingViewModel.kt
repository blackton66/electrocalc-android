package ru.electrocalc.app.feature.accounting.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.electrocalc.app.data.WorkRepository
import ru.electrocalc.app.data.db.WorkEntry
import javax.inject.Inject

data class WorkTotals(val count: Int, val income: Long, val expense: Long, val avg: Long, val area: Double)

@HiltViewModel
class AccountingViewModel @Inject constructor(
    private val repo: WorkRepository,
) : ViewModel() {

    private val _year = MutableStateFlow<Int?>(null)
    val year: StateFlow<Int?> = _year.asStateFlow()

    private val _source = MutableStateFlow<String?>(null)
    val source: StateFlow<String?> = _source.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private val _syncBusy = MutableStateFlow(false)
    val syncBusy: StateFlow<Boolean> = _syncBusy.asStateFlow()

    private var syncedOnce = false

    val years: StateFlow<List<Int>> = repo.list
        .map { list -> list.mapNotNull { it.date.take(4).toIntOrNull() }.distinct().sortedDescending() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sources: StateFlow<List<String>> = repo.list
        .map { list -> list.map { it.source.ifBlank { "—" } }.distinct().sorted() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val items: StateFlow<List<WorkEntry>> =
        combine(repo.list, _year, _source, _query) { list, y, s, q ->
            val needle = q.trim().lowercase()
            list.filter { e ->
                (y == null || e.date.take(4) == y.toString()) &&
                        (s == null || e.source.ifBlank { "—" } == s) &&
                        (needle.isEmpty() ||
                                e.address.lowercase().contains(needle) ||
                                e.works.lowercase().contains(needle) ||
                                e.source.lowercase().contains(needle) ||
                                e.client.lowercase().contains(needle) ||
                                e.dateText.lowercase().contains(needle))
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totals: StateFlow<WorkTotals> = items
        .map { list ->
            val inc = list.sumOf { it.income }
            val exp = list.sumOf { it.expense }
            WorkTotals(
                count = list.size,
                income = inc,
                expense = exp,
                avg = if (list.isEmpty()) 0 else inc / list.size,
                area = list.mapNotNull { it.areaM2 }.sum(),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkTotals(0, 0, 0, 0, 0.0))

    fun setYear(y: Int?) { _year.value = y }
    fun setSource(s: String?) { _source.value = s }
    fun setQuery(q: String) { _query.value = q }

    fun resetFilters() {
        _year.value = null
        _source.value = null
        _query.value = ""
    }

    /** Автосинхронизация при первом входе на экран. */
    fun syncOnce() {
        if (syncedOnce) return
        syncedOnce = true
        syncNow(silent = true)
    }

    fun syncNow(silent: Boolean = false) {
        if (_syncBusy.value) return
        viewModelScope.launch {
            _syncBusy.value = true
            repo.syncWorks().fold(
                onSuccess = { s ->
                    if (!silent || s.pulled + s.pushed + s.removed > 0) {
                        _toast.value = "Облако: получено ${s.pulled}, отправлено ${s.pushed}, " +
                                "связано ${s.linked}, удалено ${s.removed}"
                    }
                },
                onFailure = { e -> if (!silent) _toast.value = "Ошибка синхронизации: ${e.message}" },
            )
            _syncBusy.value = false
        }
    }

    fun add(
        date: String, address: String, source: String, works: String,
        area: Double?, income: Long, expense: Long, client: String,
    ) {
        viewModelScope.launch {
            repo.add(
                WorkEntry(date = date, dateText = date, address = address, source = source,
                    works = works, areaM2 = area, income = income, expense = expense, client = client)
            )
            _toast.value = "Запись добавлена"
            repo.syncWorks().onSuccess { _toast.value = "Запись добавлена и отправлена в облако" }
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            repo.delete(id)
            _toast.value = "Запись удалена"
            repo.syncWorks().onSuccess { _toast.value = "Запись удалена локально и в облаке" }
        }
    }

    fun consumeToast() { _toast.value = null }
}