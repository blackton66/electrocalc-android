package ru.electrocalc.app.feature.objects.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import ru.electrocalc.app.data.ProjectListItem
import ru.electrocalc.app.ui.theme.CopperLight
import ru.electrocalc.app.ui.theme.CopperPrimary
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ObjectsScreen(
    onOpen: (String) -> Unit,
    onImport: () -> Unit,
    onOpenAccounting: () -> Unit,
    onOpenSettings: () -> Unit,
    vm: ObjectsViewModel = hiltViewModel(),
) {
    val items by vm.items.collectAsState()
    val toast by vm.toast.collectAsState()
    val cloudBusy by vm.cloudBusy.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? -> uri?.let { vm.importUri(it) } }

    LaunchedEffect(toast) {
        toast?.let {
            snackbar.showSnackbar(it)
            vm.consumeToast()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("ElectroCalc", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${items.size} ${declOf(items.size, "объект", "объекта", "объектов")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { vm.syncCloud() }, enabled = !cloudBusy) {
                        if (cloudBusy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.CloudSync, "Из облака")
                    }
                    IconButton(onClick = onOpenAccounting) { Icon(Icons.Default.AccountBalance, "Учёт") }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, "Настройки") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { pickLauncher.launch("application/json") },
                icon = { Icon(Icons.Default.FileDownload, null) },
                text = { Text("Импорт проекта") },
                containerColor = CopperPrimary,
                contentColor = Color.White,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (items.isNotEmpty()) {
                var q by remember { mutableStateOf("") }
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it; vm.setQuery(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text("Поиск по названию или адресу") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (q.isNotEmpty()) IconButton(onClick = { q = ""; vm.setQuery("") }) {
                            Icon(Icons.Default.Close, "Очистить")
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
            }
            if (items.isEmpty()) {
                EmptyState(onImport = { pickLauncher.launch("application/json") }, onCloud = { vm.syncCloud() })
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(items, key = { it.id }) { item ->
                        ProjectCard(item, onClick = { onOpen(item.id) }, onDelete = { vm.delete(item.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectCard(
    item: ProjectListItem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    var showDelete by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column {
            // Медная плашка сверху как фирменный акцент
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(CopperPrimary, CopperLight, Color(0xFF1F6FB2))
                        )
                    ),
            )
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.Top,
            ) {
                // Иконка-бейдж
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CopperPrimary.copy(alpha = 0.12f),
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Bolt, null, tint = CopperPrimary)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (item.address.isNotBlank()) {
                        Text(
                            item.address,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (item.objectType.isNotBlank()) {
                            AssistChip(
                                onClick = {},
                                label = { Text(item.objectType) },
                                leadingIcon = {
                                    Icon(Icons.Default.Home, null, Modifier.size(14.dp))
                                },
                            )
                        }
                        AssistChip(
                            onClick = {},
                            label = { Text(formatDate(item.updatedAt)) },
                            leadingIcon = {
                                Icon(Icons.Default.Schedule, null, Modifier.size(14.dp))
                            },
                        )
                    }
                }
                IconButton(onClick = { showDelete = true }) {
                    Icon(Icons.Default.MoreVert, "Меню")
                }
            }
        }
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Удалить объект?") },
            text = { Text("Объект «${item.name}» будет удалён с устройства. В облаке он останется.") },
            confirmButton = {
                TextButton(onClick = { onDelete(); showDelete = false }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun EmptyState(onImport: () -> Unit, onCloud: () -> Unit) {
    Box(
        Modifier.fillMaxSize().padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = CopperPrimary.copy(alpha = 0.12f),
                modifier = Modifier.size(96.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.FolderOff, null,
                        tint = CopperPrimary,
                        modifier = Modifier.size(48.dp),
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Нет объектов", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                "Загрузите проекты из облака Supabase\nили импортируйте JSON из веб-приложения",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onCloud) {
                Icon(Icons.Default.CloudSync, null)
                Spacer(Modifier.width(8.dp))
                Text("Из облака")
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onImport) {
                Icon(Icons.Default.FileDownload, null)
                Spacer(Modifier.width(8.dp))
                Text("Импорт проекта")
            }
        }
    }
}

private fun formatDate(ts: Long): String =
    if (ts <= 0) "—" else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ts))

private fun declOf(n: Int, one: String, few: String, many: String): String {
    val mod10 = n % 10
    val mod100 = n % 100
    return when {
        mod10 == 1 && mod100 != 11 -> one
        mod10 in 2..4 && mod100 !in 12..14 -> few
        else -> many
    }
}