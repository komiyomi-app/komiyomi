// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/sync/service/SyncYomiSyncService.kt @ c66aa22
// and .../SyncYomiApi.kt (v1 endpoints only). Komiyomi speaks SyncYomi protocol v1: download, merge on the
// device, upload. v1 stores the backup as an opaque blob, so anime travels too. (v2 = server-side merge of
// SY's manga-only schema; not ported.)
package komiyomi.sync.service

import android.content.Context
import android.os.Build
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.PUT
import eu.kanade.tachiyomi.network.await
import komiyomi.sync.SyncNotifier
import komiyomi.sync.SyncPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import logcat.LogPriority
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import okio.GzipSink
import okio.GzipSource
import okio.buffer
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

class SyncYomiSyncService(
    context: Context,
    json: Json,
    syncPreferences: SyncPreferences,
    private val notifier: SyncNotifier,
    private val protoBuf: ProtoBuf,
) : SyncService(context, json, syncPreferences) {

    private val client = Injekt.get<NetworkHelper>().client
    private val host = syncPreferences.clientHost.get().trim().trimEnd('/')

    @Serializable
    private data class SyncEvent(
        val event: SyncEventStatus,
        @SerialName("device_id")
        val deviceId: String? = null,
        @SerialName("device_name")
        val deviceName: String? = null,
        val message: String? = null,
    )

    @Serializable
    private enum class SyncEventStatus {
        SYNC_STARTED,
        SYNC_SUCCESS,
        SYNC_FAILED,
        SYNC_ERROR,
        SYNC_CANCELLED,
    }

    override suspend fun doSync(syncData: SyncData): SyncResult {
        if (host.isBlank()) {
            val e = IllegalStateException("SyncYomi server URL is not set")
            notifier.showSyncError(e.message)
            return SyncResult(null, changed = false, failure = e)
        }
        reportSyncEvent(SyncEventStatus.SYNC_STARTED)
        return try {
            val (remoteData, etag) = pullSyncData()

            val finalSyncData = if (remoteData != null) {
                logcat(LogPriority.DEBUG) { "Try update remote data with ETag($etag)" }
                mergeSyncData(syncData, remoteData)
            } else {
                // init or overwrite remote data
                logcat(LogPriority.DEBUG) { "Try overwrite remote data with ETag($etag)" }
                syncData
            }

            val success = pushSyncData(finalSyncData, etag)
            if (success) {
                reportSyncEvent(SyncEventStatus.SYNC_SUCCESS)
            } else {
                reportSyncEvent(SyncEventStatus.SYNC_FAILED, "Failed to push sync data")
            }
            SyncResult(finalSyncData.backup, changed = remoteData != null)
        } catch (e: CancellationException) {
            reportSyncEvent(SyncEventStatus.SYNC_CANCELLED, e.message)
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Error syncing" }
            notifier.showSyncError(e.message)
            reportSyncEvent(SyncEventStatus.SYNC_ERROR, e.message)
            SyncResult(null, changed = false, failure = e)
        }
    }

    private suspend fun pullSyncData(): Pair<SyncData?, String> = withContext(Dispatchers.IO) {
        val lastETag = syncPreferences.lastSyncEtag.get()
        val headers = baseHeaders()
        if (lastETag.isNotEmpty()) headers.add("If-None-Match", lastETag)

        client.newCall(GET("$host/api/sync/content", headers.build())).await().use { response ->
            when {
                // not modified: nothing new on the server
                response.code == HTTP_NOT_MODIFIED -> Pair(null, lastETag)
                // maybe got deleted from remote
                response.code == HTTP_NOT_FOUND -> Pair(null, "")
                response.isSuccessful -> {
                    val newETag = response.header("ETag")?.takeIf { it.isNotEmpty() }
                        ?: throw IllegalStateException("Missing ETag")
                    // the server may store the gzip stream as-is; OkHttp only unzips Content-Encoding
                    val raw = response.body.bytes()
                    val bytes = if (raw.isGzip()) gunzip(raw) else raw
                    try {
                        Pair(SyncData(backup = protoBuf.decodeFromByteArray(Backup.serializer(), bytes)), newETag)
                    } catch (_: SerializationException) {
                        logcat(LogPriority.INFO) { "Bad content from server; it will be overwritten" }
                        Pair(null, "")
                    }
                }
                else -> {
                    val message = "Failed to download sync data: ${response.code}"
                    notifier.showSyncError(message)
                    throw IllegalStateException(message)
                }
            }
        }
    }

    /** Returns true if the upload succeeded. */
    private suspend fun pushSyncData(syncData: SyncData, eTag: String): Boolean = withContext(Dispatchers.IO) {
        val backup = syncData.backup ?: return@withContext true

        val body = gzipBackup(backup, protoBuf).toRequestBody(OCTET_STREAM)
        val headers = baseHeaders().add("Content-Encoding", "gzip")
        if (eTag.isNotEmpty()) headers.add("If-Match", eTag)

        client.newCall(PUT("$host/api/sync/content", headers.build(), body)).await().use { response ->
            when {
                response.isSuccessful -> {
                    val newETag = response.header("ETag")?.takeIf { it.isNotEmpty() }
                        ?: throw IllegalStateException("Missing ETag")
                    syncPreferences.lastSyncEtag.set(newETag)
                    true
                }
                // other clients updated remote data, will try next time
                response.code == HTTP_PRECONDITION_FAILED -> false
                else -> {
                    notifier.showSyncError("Failed to upload sync data: ${response.code}")
                    false
                }
            }
        }
    }

    private suspend fun reportSyncEvent(event: SyncEventStatus, message: String? = null) {
        withContext(NonCancellable + Dispatchers.IO) {
            try {
                val body = json.encodeToString(
                    SyncEvent.serializer(),
                    SyncEvent(event, syncPreferences.uniqueDeviceID(), Build.MODEL, message),
                ).toRequestBody(JSON)
                client.newCall(POST("$host/api/sync/event", baseHeaders().build(), body)).await().close()
            } catch (e: Exception) {
                logcat(LogPriority.ERROR) { "Failed to report sync event: ${e.message}" }
            }
        }
    }

    private fun baseHeaders(): Headers.Builder = Headers.Builder()
        .add("X-API-Token", syncPreferences.clientAPIKey.get())
        .add("X-Device-ID", syncPreferences.uniqueDeviceID())
        .add("X-Device-Name", Build.MODEL)
        .add("X-App-Name", APP_NAME)
        .add("X-App-Version", BuildConfig.VERSION_NAME)

    private fun ByteArray.isGzip() = size > 2 && this[0] == 0x1f.toByte() && this[1] == 0x8b.toByte()

    companion object {
        private const val APP_NAME = "Komiyomi"
        private const val HTTP_NOT_MODIFIED = 304
        private const val HTTP_NOT_FOUND = 404
        private const val HTTP_PRECONDITION_FAILED = 412
        private val OCTET_STREAM = "application/octet-stream".toMediaType()
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}

/** The backup as gzipped protobuf, the same format as a backup file. */
internal fun gzipBackup(backup: Backup, protoBuf: ProtoBuf): ByteArray {
    val bytes = protoBuf.encodeToByteArray(Backup.serializer(), backup)
    val out = Buffer()
    GzipSink(out).buffer().use { it.write(bytes) }
    return out.readByteArray()
}

internal fun gunzip(bytes: ByteArray): ByteArray =
    GzipSource(Buffer().write(bytes)).buffer().use { it.readByteArray() }

/** Reverse of [gzipBackup]. */
internal fun gunzipBackup(bytes: ByteArray, protoBuf: ProtoBuf): Backup =
    protoBuf.decodeFromByteArray(Backup.serializer(), gunzip(bytes))
