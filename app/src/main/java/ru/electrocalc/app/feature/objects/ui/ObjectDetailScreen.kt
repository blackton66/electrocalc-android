package ru.electrocalc.app.feature.objects.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.electrocalc.app.data.model.SitePackage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ObjectDetailScreen(
    id: String,
    onBack: () -> Unit,
    onGoAccounting: () -> Unit,
    vm: ObjectDetailViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsState()

    LaunchedEffect(id) { vm.load(id) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state?.project?.name ?: "Объект") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад")
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            if (state == null) CircularProgressIndicator()
            else Column(Modifier.padding(24.dp)) {
                Text("Детальный просмотр будет на шаге 2", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                Text("Объект: ${state!!.project.name}")
                Text("Адрес: ${state!!.project.address}")
                Text("Комнат: ${state!!.plan.rooms.size}")
                Text("Точек: ${state!!.plan.points.size}")
                Text("Линий: ${state!!.plan.circuits.size}")
                Text("Итого по смете: ${state!!.estimate.totals.total} ₽")
            }
        }
    }
}