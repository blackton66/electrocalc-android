package ru.electrocalc.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Строка таблицы Supabase.works (имена колонок как в web-модуле worksCloud.ts). */
@Serializable
data class WorkRow(
    val id: String,
    val date: String,
    @SerialName("date_text") val dateText: String = "",
    val address: String = "",
    val source: String = "",
    val works: String = "",
    @SerialName("area_m2") val areaM2: Double? = null,
    val income: Long = 0,
    val expense: Long = 0,
    val client: String = "",
    @SerialName("project_id") val projectId: String? = null,
    val note: String = "",
    @SerialName("updated_at") val updatedAt: String? = null,
)

/** REST-клиент таблицы works: та же anon-сессия (CloudAuth), что и у проектов. */
object WorksCloud {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private const val BASE = "/rest/v1/works"

    private fun auth(token: String) = mapOf(
        "apikey" to CloudConfig.KEY,
        "Authorization" to "Bearer $token",
    )

    private suspend fun withAuth(
        ctx: Context,
        call: (String) -> String,
    ): String {
        val token = CloudAuth.token(ctx, CloudConfig.URL, CloudConfig.KEY)
        return try {
            call(token)
        } catch (e: HttpStatusException) {
            if (e.code != 401) throw e
            CloudAuth.invalidate(ctx)
            val fresh = CloudAuth.token(ctx, CloudConfig.URL, CloudConfig.KEY)
            call(fresh)
        }
    }

    suspend fun list(ctx: Context): List<WorkRow> = withContext(Dispatchers.IO) {
        val body = withAuth(ctx) { t ->
            CloudHttp.exchange("GET", CloudConfig.URL + BASE + "?select=*&order=date.desc", auth(t))
        }
        json.decodeFromString(ListSerializer(WorkRow.serializer()), body)
    }

    suspend fun upsert(ctx: Context, rows: List<WorkRow>) = withContext(Dispatchers.IO) {
        if (rows.isEmpty()) return@withContext
        val payload = json.encodeToString(ListSerializer(WorkRow.serializer()), rows)
        withAuth(ctx) { t ->
            CloudHttp.exchange(
                "POST",
                CloudConfig.URL + BASE + "?on_conflict=id",
                auth(t) + ("Prefer" to "return=minimal,resolution=merge-duplicates"),
                payload,
            )
        }
        Unit
    }

    suspend fun remove(ctx: Context, id: String) = withContext(Dispatchers.IO) {
        withAuth(ctx) { t ->
            CloudHttp.exchange(
                "DELETE",
                CloudConfig.URL + BASE + "?id=eq." + id,
                auth(t) + ("Prefer" to "return=minimal"),
            )
        }
        Unit
    }
}