package ru.electrocalc.app.data

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import ru.electrocalc.app.data.model.SitePackage
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProjectRepository @Inject constructor(
    @ApplicationContext private val ctx: Context,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val dir: File
        get() = File(ctx.filesDir, "projects").also { it.mkdirs() }

    private val _list = MutableStateFlow<List<ProjectListItem>>(emptyList())
    val list: Flow<List<ProjectListItem>> = _list.asStateFlow()

    init { refreshList() }

    private fun refreshList() {
        val items = dir.listFiles { f -> f.extension == "json" }
            ?.mapNotNull { f ->
                runCatching {
                    val pkg = json.decodeFromString<SitePackage>(f.readText())
                    ProjectListItem(pkg.project.id, pkg.project.name, pkg.project.address,
                        pkg.project.objectType, pkg.project.updatedAt, f.name)
                }.getOrNull()
            }
            ?.sortedByDescending { it.updatedAt }
            ?: emptyList()
        _list.value = items
    }

    /** Импортирует JSON из URI (контент или файл) и сохраняет в приватную папку. */
    suspend fun importFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = ctx.contentResolver.openInputStream(uri)
                ?: error("Не удалось открыть файл")
            val text = stream.use { it.bufferedReader().readText() }
            importFromJson(text)
        }
    }

    suspend fun importFromJson(text: String): String = withContext(Dispatchers.IO) {
        val pkg = json.decodeFromString<SitePackage>(text)
        require(pkg.schema == "electrocalc.site.v1") {
            "Несовместимая схема пакета: ${pkg.schema} (ожидалась electrocalc.site.v1)"
        }
        val file = File(dir, "${pkg.project.id}.json")
        file.writeText(text)
        refreshList()
        pkg.project.id
    }

    suspend fun load(id: String): SitePackage = withContext(Dispatchers.IO) {
        val file = File(dir, "$id.json")
        require(file.exists()) { "Проект $id не найден" }
        json.decodeFromString<SitePackage>(file.readText())
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        File(dir, "$id.json").delete()
        refreshList()
    }
}

data class ProjectListItem(
    val id: String,
    val name: String,
    val address: String,
    val objectType: String,
    val updatedAt: Long,
    val fileName: String,
)