package ru.electrocalc.app.feature.accounting.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.electrocalc.app.data.db.WorkEntry
import ru.electrocalc.app.ui.DateFmt
import ru.electrocalc.app.ui.SearchBar
import ru.electrocalc.app.ui.SearchEmptyState
import ru.electrocalc.app.ui.highlightMatches
import ru.electrocalc.app.ui.theme.CopperPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountingScreen(onBack: () -> Unit, vm: AccountingViewModel = hiltViewModel()) {
    val items by vm.items.collectAsState()
    val totals by vm.totals.collectAsState()
    val years by vm.years.collectAsState()
    val sources by vm.sources.collectAsState()
    val year by vm.year.collectAsState()
    val source by vm.source.collectAsState()
    val query by vm.query.collectAsState()
    val toast by vm.toast.collectAsState()
    val syncBusy by vm.syncBusy.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var showAdd by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<WorkEntry?>(null) }

    LaunchedEffect(Unit) { vm.syncOnce() }
    LaunchedEffect(toast) {
        toast?.let { snackbar.showSnackbar(it); vm.consumeToast() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Учёт работ", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                },
                actions = {
                    IconButton(onClick = { vm.syncNow() }, enabled = !syncBusy) {
                        if (syncBusy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.CloudSync, "Синхронизировать с облаком")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAdd = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Добавить") },
                containerColor = CopperPrimary,
                contentColor = Color.White,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp, 8.dp),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "${fmtRub(totals.income)} ₽",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "${totals.count} записей · средний чек ${fmtRub(totals.avg)} ₽ · ${fmtD(totals.area)} м²" +
                                if (totals.expense > 0) " · расход ${fmtRub(totals.expense)} ₽" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            SearchBar(
                value = query,
                onValueChange = vm::setQuery,
                placeholder = "Поиск: адрес, работы, источник, клиент",
                resultCount = items.size,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(selected = year == null, onClick = { vm.setYear(null) }, label = { Text("Все годы") })
                years.forEach { y ->
                    FilterChip(selected = year == y, onClick = { vm.setYear(if (year == y) null else y) }, label = { Text("$y") })
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(selected = source == null, onClick = { vm.setSource(null) }, label = { Text("Все источники") })
                sources.forEach { s ->
                    FilterChip(selected = source == s, onClick = { vm.setSource(if (source == s) null else s) }, label = { Text(s) })
                }
            }
            if (items.isEmpty()) {
                SearchEmptyState(query = query, onReset = { vm.resetFilters() })
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(items, key = { it.id }) { e ->
                        WorkCard(e, query, onDelete = { toDelete = e })
                    }
                }
            }
        }
    }

    if (showAdd) AddWorkDialog(onDismiss = { showAdd = false }, onSave = { d, a, s, w, m, i, e, c ->
        vm.add(d, a, s, w, m, i, e, c); showAdd = false
    })

    toDelete?.let { e ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Удалить запись?") },
            text = { Text("${e.address} · ${DateFmt.workDate(e.date, e.dateText)} · ${fmtRub(e.income)} ₽\nБудет удалена локально и в облаке.") },
            confirmButton = {
                TextButton(onClick = { vm.delete(e.id); toDelete = null }) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun WorkCard(e: WorkEntry, query: String, onDelete: () -> Unit) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        highlightMatches(e.address.ifBlank { "—" }, query),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        DateFmt.workDate(e.date, e.dateText),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(fmtRub(e.income) + " ₽", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "Удалить", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Spacer(Modifier.height(6.dp))
            Text(highlightMatches(e.works, query), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (e.source.isNotBlank()) AssistChip(onClick = {}, label = { Text(highlightMatches(e.source, query)) })
                if (e.areaM2 != null) AssistChip(onClick = {}, label = { Text(fmtD(e.areaM2) + " м²") })
                if (e.client.isNotBlank()) AssistChip(onClick = {}, label = { Text(highlightMatches(e.client, query)) })
                if (e.expense > 0) AssistChip(onClick = {}, label = { Text("расход " + fmtRub(e.expense)) })
                if (e.projectId != null) AssistChip(onClick = {}, label = { Text("из проекта") })
            }
        }
    }
}

@Composable
private fun AddWorkDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Double?, Long, Long, String) -> Unit,
) {
    var date by remember { mutableStateOf(DateFmt.todayDmy()) }
    var address by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    var works by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var income by remember { mutableStateOf("") }
    var expense by remember { mutableStateOf("") }
    var client by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая запись") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(date, { date = it }, label = { Text("Дата (дд.мм.гггг)") }, singleLine = true)
                OutlinedTextField(address, { address = it }, label = { Text("Адрес") }, singleLine = true)
                OutlinedTextField(source, { source = it }, label = { Text("Источник") }, singleLine = true)
                OutlinedTextField(works, { works = it }, label = { Text("Работы") })
                OutlinedTextField(area, { area = it }, label = { Text("Площадь, м²") }, singleLine = true)
                OutlinedTextField(income, { income = it }, label = { Text("Доход, ₽") }, singleLine = true)
                OutlinedTextField(expense, { expense = it }, label = { Text("Расход, ₽ (необязательно)") }, singleLine = true)
                OutlinedTextField(client, { client = it }, label = { Text("Клиент / контакт (необязательно)") }, singleLine = true)
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val iso = DateFmt.isoFromInput(date)
                if (iso == null) { err = "Дата в формате дд.мм.гггг"; return@TextButton }
                if (address.isBlank()) { err = "Укажите адрес"; return@TextButton }
                onSave(
                    iso, address.trim(), source.trim(), works.trim(),
                    area.toDoubleOrNull(), income.toLongOrNull() ?: 0L,
                    expense.toLongOrNull() ?: 0L, client.trim(),
                )
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

private fun fmtD(v: Double): String = if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

private fun fmtRub(v: Long): String = String.format("%,d", v).replace(',', ' ')