package ru.electrocalc.app.feature.objects.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.electrocalc.app.data.model.*
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ObjectDetailScreen(
    id: String,
    onBack: () -> Unit,
    onGoAccounting: () -> Unit,
    vm: ObjectDetailViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsState()
    val error by vm.error.collectAsState()
    val toast by vm.toast.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var showDone by remember { mutableStateOf(false) }

    LaunchedEffect(id) { vm.load(id) }
    LaunchedEffect(toast) { toast?.let { snackbar.showSnackbar(it); vm.consumeToast() } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state?.project?.name ?: "Объект", style = MaterialTheme.typography.titleLarge)
                        val addr = state?.project?.address.orEmpty()
                        if (addr.isNotBlank()) Text(
                            addr, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                },
                actions = {
                    IconButton(onClick = { showDone = true }, enabled = state != null) {
                        Icon(Icons.Default.CheckCircle, "Выполнил", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onGoAccounting) { Icon(Icons.Default.AccountBalance, "Учёт") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            val pkg = state
            when {
                error != null -> Text(
                    "Не удалось открыть проект:\n$error",
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
                pkg == null -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                else -> DetailBody(pkg)
            }
        }
    }

    val pkg = state
    if (showDone && pkg != null) {
        DoneDialog(
            pkg = pkg,
            onDismiss = { showDone = false },
            onSave = { d, a, s, w, m, i ->
                vm.markDone(id, d, a, s, w, m, i)
                showDone = false
            },
        )
    }
}

@Composable
private fun DoneDialog(
    pkg: SitePackage,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Double?, Long) -> Unit,
) {
    val areaSum = pkg.plan.rooms.sumOf { it.areaM2 }
    val defaultIncome = if (pkg.estimate.totals.work > 0) pkg.estimate.totals.work else pkg.estimate.totals.total
    var date by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())) }
    var address by remember { mutableStateOf(pkg.project.address.ifBlank { pkg.project.name }) }
    var source by remember { mutableStateOf("") }
    var works by remember { mutableStateOf("электромонтаж") }
    var area by remember { mutableStateOf(if (areaSum > 0) fmtD(areaSum) else "") }
    var income by remember { mutableStateOf(if (defaultIncome > 0) defaultIncome.toString() else "") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выполнил — в учёт работ") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(date, { date = it }, label = { Text("Дата (гггг-мм-дд)") }, singleLine = true)
                OutlinedTextField(address, { address = it }, label = { Text("Адрес") }, singleLine = true)
                OutlinedTextField(source, { source = it }, label = { Text("Источник (авито/профи/...)") }, singleLine = true)
                OutlinedTextField(works, { works = it }, label = { Text("Работы") })
                OutlinedTextField(area, { area = it }, label = { Text("Площадь, м²") }, singleLine = true)
                OutlinedTextField(income, { income = it }, label = { Text("Доход, ₽") }, singleLine = true)
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(date.trim())) { err = "Дата в формате гггг-мм-дд"; return@TextButton }
                onSave(date.trim(), address.trim(), source.trim(), works.trim(), area.toDoubleOrNull(), income.toLongOrNull() ?: 0L)
            }) { Text("В учёт") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun DetailBody(pkg: SitePackage) {
    val tabs = mutableListOf("Обзор", "План", "Линии", "Щит", "Смета")
    if (pkg.elevations.isNotEmpty() || pkg.dims.isNotEmpty()) tabs.add("Развёртки")
    var tab by rememberSaveable { mutableStateOf(0) }
    val sel = tab.coerceAtMost(tabs.lastIndex)

    Column(Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = sel,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            tabs.forEachIndexed { i, t ->
                Tab(selected = sel == i, onClick = { tab = i }, text = { Text(t) })
            }
        }
        when (tabs[sel]) {
            "Обзор" -> OverviewTab(pkg)
            "План" -> PlanTab(pkg)
            "Линии" -> CircuitsTab(pkg)
            "Щит" -> PanelTab(pkg)
            "Смета" -> EstimateTab(pkg)
            else -> ElevationsTab(pkg)
        }
    }
}

@Composable
private fun OverviewTab(pkg: SitePackage) {
    val totalM = pkg.plan.circuits.sumOf { it.meters }
    val totalW = pkg.plan.points.sumOf { it.powerW }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            InfoCard("Проект") {
                Kv("Тип", pkg.project.objectType.ifBlank { "—" })
                Kv("Обновлён", fmtDate(pkg.project.updatedAt))
                Kv("Экспорт пакета", pkg.exportedAt.ifBlank { "—" })
            }
        }
        item {
            InfoCard("Ключевые показатели") {
                Kv("Помещений", "${pkg.plan.rooms.size}")
                Kv("Точек", "${pkg.plan.points.size}")
                Kv("Линий", "${pkg.plan.circuits.size}")
                Kv("Кабель, м", fmtD(totalM))
                Kv("Нагрузка, Вт", fmtD(totalW.toDouble()))
                Kv("Модулей в щите", "${pkg.panel.modulesTotal}")
                Kv("Итого по смете", "${fmtRub(pkg.estimate.totals.total)} ₽")
            }
        }
        item {
            InfoCard("Настройки") {
                Kv("Потолок", "${pkg.settings.ceilingMm} мм")
                Kv("Напряжение", "${pkg.settings.voltage} В")
                Kv("Запас", "${pkg.settings.reservePercent}%")
                Kv("Режим трасс", pkg.settings.routeMode)
                Kv("Отступ от стены", "${pkg.settings.wallOffsetMm} мм")
            }
        }
        if (pkg.estimate.lines.isEmpty() && pkg.plan.circuits.all { it.meters == 0.0 }) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        "Импортирован обычный экспорт проекта: расчётные метры и смета считаются " +
                                "только в пакете site.v1 (облако Supabase).",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanTab(pkg: SitePackage) {
    val byRoom = pkg.plan.points.groupBy { it.roomName.ifBlank { "Без помещения" } }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            InfoCard("Помещения (${pkg.plan.rooms.size})") {
                pkg.plan.rooms.forEach { r ->
                    Kv(
                        r.name.ifBlank { "—" } + " · " + r.kindLabel.ifBlank { roomKindLabel(r.kind) },
                        fmtD(r.areaM2) + " м²" + if (r.heightMm > 0) " · ${r.heightMm} мм" else "",
                    )
                }
                if (pkg.plan.rooms.isEmpty()) Text("Нет помещений", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            InfoCard("Стены: ${pkg.plan.walls.size} · Проёмы: ${pkg.plan.openings.size}") {
                pkg.plan.openings.forEach { o ->
                    val wall = pkg.plan.walls.firstOrNull { it.id == o.wallId }
                    Kv(
                        "${if (o.kind == "window") "Окно" else "Дверь"} · ${wall?.name?.ifBlank { "стена" } ?: "стена"}",
                        "${o.width} мм, отступ ${o.along} мм",
                    )
                }
                if (pkg.plan.openings.isEmpty()) Text("Проёмов нет", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        byRoom.forEach { (room, pts) ->
            item {
                InfoCard("$room — ${pts.size} тчк") {
                    pts.forEach { p ->
                        val label = p.kindLabel.ifBlank { pointKindLabel(p.kind) }
                        Kv(
                            "${p.name} ($label)" + if (p.posts > 1) " · ${p.posts} пост" else "",
                            "${p.heightMm} мм" +
                                    (if (p.powerW > 0) " · ${p.powerW} Вт" else "") +
                                    (if (p.circuitName.isNotBlank()) " · ${p.circuitName}" else ""),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CircuitsTab(pkg: SitePackage) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (pkg.plan.circuits.isEmpty()) item { Text("Линии не заданы") }
        pkg.plan.circuits.forEach { c ->
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(c.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            AssistChip(onClick = {}, label = { Text(c.typeLabel.ifBlank { circuitTypeLabel(c.type) }) })
                        }
                        Spacer(Modifier.height(8.dp))
                        val prot = if (c.rcd && c.rcdMa > 0) "+ ВДТ ${c.rcdMa} мА" else if (c.rcd) "+ ВДТ" else ""
                        Kv("Автомат", (c.breaker?.let { "$it А" } ?: "—") + if (prot.isNotEmpty()) " $prot" else "")
                        Kv("Кабель", c.cable.ifBlank { "—" })
                        Kv("Точек / мощность", "${c.points} · ${c.totalW} Вт")
                        Kv("Расчётный ток", fmtD(c.currentA) + " А (допуск ${c.allowA} А, КС ${fmtD(c.ks)})")
                        Kv(
                            "Метры",
                            "м ${fmtD(c.meters)} = план ${fmtD(c.planM)} + опуск ${fmtD(c.dropM)} " +
                                    "+ комм ${fmtD(c.commM)} + штроб ${fmtD(c.chaseM)} + перемычки ${fmtD(c.jumpM)}",
                        )
                        Kv("Коробки", "${c.boxes}")
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelTab(pkg: SitePackage) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            InfoCard("Щит") {
                Kv("Источник", if (pkg.panel.source == "constructor") "конструктор" else "расчёт линий")
                Kv("Модулей", "${pkg.panel.modulesTotal}")
                Kv("Корпус", "${pkg.panel.enclosure} мод.")
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row {
                        Text("Аппарат", Modifier.weight(1.1f), style = MaterialTheme.typography.labelMedium)
                        Text("Линия", Modifier.weight(1.6f), style = MaterialTheme.typography.labelMedium)
                        Text("Защита", Modifier.weight(1.4f), style = MaterialTheme.typography.labelMedium)
                        Text("Мод", Modifier.weight(0.5f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    pkg.panel.rows.forEach { r ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text(r.tag, Modifier.weight(1.1f), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(r.name, Modifier.weight(1.6f), style = MaterialTheme.typography.bodySmall)
                            Text(
                                listOf(r.breaker, r.rcd).filter { it.isNotBlank() && it != "—" }.joinToString(" + ").ifBlank { "—" },
                                Modifier.weight(1.4f), style = MaterialTheme.typography.bodySmall,
                            )
                            Text("${r.modules}", Modifier.weight(0.5f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                        }
                    }
                    if (pkg.panel.rows.isEmpty()) Text("Устройство щита не задано", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun EstimateTab(pkg: SitePackage) {
    val sections = listOf("mat" to "Материалы", "work" to "Работы", "other" to "Прочее")
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            InfoCard("Итоги") {
                val t = pkg.estimate.totals
                Kv("Материалы", fmtRub(t.mat) + " ₽")
                Kv("Работы", fmtRub(t.work) + " ₽")
                Kv("Прочее", fmtRub(t.other) + " ₽")
                Kv("Наценка", fmtRub(t.markup) + " ₽ (${pkg.estimate.coefs.markupPercent}%)")
                Kv("НДС", fmtRub(t.vat) + " ₽ (${pkg.estimate.coefs.vatPercent}%)")
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Kv("ВСЕГО", fmtRub(t.total) + " ₽")
            }
        }
        sections.forEach { (key, label) ->
            val lines = pkg.estimate.lines.filter { it.section == key }
            if (lines.isNotEmpty()) item {
                InfoCard("$label (${lines.size})") {
                    lines.forEach { l ->
                        Kv(
                            l.name + " · ${fmtD(l.qty)} ${l.unit}",
                            "${fmtD(l.price)} × ${fmtD(l.qty)} = ${fmtRub(l.sum.toInt())} ₽",
                        )
                    }
                }
            }
        }
        if (pkg.estimate.lines.isEmpty()) item {
            Text(
                "Строки сметы приходят только в пакете site.v1 (облако). Здесь видны коэффициенты.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ElevationsTab(pkg: SitePackage) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        pkg.elevations.forEach { e ->
            item {
                InfoCard("${e.title} · ${e.span}×${e.H} мм") {
                    e.pts.forEach { p ->
                        Kv(
                            p.name + " (" + p.kindLabel.ifBlank { pointKindLabel(p.kind) } + ")",
                            "вдоль ${p.along} · выс ${p.heightMm}",
                        )
                    }
                    e.ops.forEach { o ->
                        Kv(if (o.kind == "window") "Окно" else "Дверь", "вдоль ${o.along} · шир ${o.width} · ${o.sill}–${o.head}")
                    }
                }
            }
        }
        if (pkg.dims.isNotEmpty()) item {
            InfoCard("Размеры (${pkg.dims.size})") {
                pkg.dims.forEach { d ->
                    Kv(d.name + (if (d.onWall) " · ${d.wallName}" else ""), "${d.c1} / ${d.c2} см · выс ${d.heightMm}")
                }
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun Kv(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.End,
        )
    }
}

private fun fmtD(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

private fun fmtRub(v: Int): String = String.format("%,d", v).replace(',', ' ')

private fun fmtDate(ts: Long): String =
    if (ts <= 0) "—" else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ts))