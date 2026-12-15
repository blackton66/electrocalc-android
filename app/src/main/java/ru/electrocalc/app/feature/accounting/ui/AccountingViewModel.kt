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

data class WorkTotals(val count: Int, val income: Long, val avg: Long, val area: Double)

@HiltViewModel
class AccountingViewModel @Inject constructor(
    private val repo: WorkRepository,
) : ViewModel() {

    private val _year = MutableStateFlow<Int?>(null)
    val year: StateFlow<Int?> = _year.asStateFlow()

    private val _source = MutableStateFlow<String?>(null)
    val source: StateFlow<String?> = _source.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    val years: StateFlow<List<Int>> = repo.list
        .map { list -> list.mapNotNull { it.date.take(4).toIntOrNull() }.distinct().sortedDescending() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sources: StateFlow<List<String>> = repo.list
        .map { list -> list.map { it.source.ifBlank { "—" } }.distinct().sorted() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val items: StateFlow<List<WorkEntry>> =
        combine(repo.list, _year, _source) { list, y, s ->
            list.filter { e ->
                (y == null || e.date.take(4) == y.toString()) &&
                    (s == null || e.source.ifBlank { "—" } == s)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val totals: StateFlow<WorkTotals> = items
        .map { list ->
            val inc = list.sumOf { it.income }
            WorkTotals(
                count = list.size,
                income = inc,
                avg = if (list.isEmpty()) 0 else inc / list.size,
                area = list.mapNotNull { it.areaM2 }.sum(),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkTotals(0, 0, 0, 0.0))

    fun setYear(y: Int?) { _year.value = y }
    fun setSource(s: String?) { _source.value = s }

    fun add(date: String, address: String, source: String, works: String, area: Double?, income: Long) {
        viewModelScope.launch {
            repo.add(WorkEntry(date = date, dateText = date, address = address,
                source = source, works = works, areaM2 = area, income = income))
            _toast.value = "Запись добавлена"
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repo.delete(id); _toast.value = "Запись удалена" }
    }

    fun consumeToast() { _toast.value = null }
}