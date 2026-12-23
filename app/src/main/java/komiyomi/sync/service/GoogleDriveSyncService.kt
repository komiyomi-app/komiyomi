// Ported from TachiyomiSY app/src/main/java/eu/kanade/tachiyomi/data/sync/service/GoogleDriveSyncService.kt @ c66aa22
// Komiyomi: no bundled client_secrets.json. The OAuth client comes from KomiyomiLinks or from the
// user's own client ID in Settings (see SyncPreferences.effectiveGoogleClientId). Metro DI -> plain class.
package komiyomi.sync.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.google.api.client.auth.oauth2.TokenResponseException
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeFlow
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeTokenRequest
import com.google.api.client.googleapis.auth.oauth2.GoogleCredential
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse
import com.google.api.client.http.ByteArrayContent
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.JsonFactory
import com.google.api.client.json.jackson2.JacksonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import com.google.api.services.drive.model.File
import eu.kanade.tachiyomi.util.PkceUtil
import komiyomi.KomiyomiLinks
import komiyomi.sync.SyncPreferences
import komiyomi.tracking.KomiLoginGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.komiyomi.KMR
import java.io.IOException

class GoogleDriveSyncService(
    context: Context,
    json: Json,
    syncPreferences: SyncPreferences,
    private val protoBuf: ProtoBuf,
) : SyncService(context, json, syncPreferences) {

    enum class DeleteSyncDataStatus {
        NOT_INITIALIZED,
        NO_FILES,
        SUCCESS,
        ERROR,
    }

    private val remoteFileName = "komiyomi_sync.proto.gz"

    private val googleDriveService = GoogleDriveService(context, syncPreferences)

    override suspend fun doSync(syncData: SyncData): SyncResult {
        return try {
            googleDriveService.refreshToken()

            val remoteSData = pullSyncData()
            if (remoteSData != null) {
                val localDeviceId = syncPreferences.uniqueDeviceID()
                logcat(LogPriority.DEBUG) {
                    "Local device ID: $localDeviceId, last sync device ID: ${remoteSData.deviceId}"
                }

                // The last sync came from this same device: the local data is the newest, overwrite the remote.
                if (remoteSData.deviceId == localDeviceId) {
                    pushSyncData(syncData)
                    SyncResult(syncData.backup, changed = false)
                } else {
                    val mergedSyncData = mergeSyncData(syncData, remoteSData)
                    pushSyncData(mergedSyncData)
                    SyncResult(mergedSyncData.backup, changed = true)
                }
            } else {
                pushSyncData(syncData)
                SyncResult(syncData.backup, changed = false)
            }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Error syncing with Google Drive" }
            SyncResult(null, changed = false, failure = e)
        }
    }

    private suspend fun pullSyncData(): SyncData? = withContext(Dispatchers.IO) {
        val drive = googleDriveService.driveService
            ?: throw Exception(context.stringResource(KMR.strings.sync_google_drive_not_signed_in))

        val fileList = getAppDataFileList(drive)
        if (fileList.isEmpty()) {
            logcat(LogPriority.INFO) { "No sync file in the Drive app data folder" }
            return@withContext null
        }

        val file = fileList[0]
        try {
            val bytes = drive.files().get(file.id).executeMediaAsInputStream().use { it.readBytes() }
            SyncData(
                deviceId = file.appProperties?.get("deviceId") ?: "",
                backup = gunzipBackup(bytes, protoBuf),
            )
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Error downloading sync file" }
            throw Exception("Failed to download sync data: ${e.message}", e)
        }
    }

    private suspend fun pushSyncData(syncData: SyncData) = withContext(Dispatchers.IO) {
        val drive = googleDriveService.driveService
            ?: throw Exception(context.stringResource(KMR.strings.sync_google_drive_not_signed_in))
        val backup = syncData.backup ?: return@withContext

        // SY streams through a pipe; a byte array is simpler and the library is already in memory.
        val mediaContent = ByteArrayContent(MIME_TYPE, gzipBackup(backup, protoBuf))
        val fileList = getAppDataFileList(drive)

        if (fileList.isNotEmpty()) {
            val fileId = fileList[0].id
            val metadata = File().apply {
                name = remoteFileName
                mimeType = MIME_TYPE
                appProperties = mapOf("deviceId" to syncData.deviceId)
            }
            drive.files().update(fileId, metadata, mediaContent).execute()
            logcat(LogPriority.DEBUG) { "Updated sync file in Google Drive: $fileId" }
        } else {
            val metadata = File().apply {
                name = remoteFileName
                mimeType = MIME_TYPE
                parents = listOf("appDataFolder")
                appProperties = mapOf("deviceId" to syncData.deviceId)
            }
            val uploaded = drive.files().create(metadata, mediaContent).setFields("id").execute()
            logcat(LogPriority.DEBUG) { "Created sync file in Google Drive: ${uploaded.id}" }
        }
    }

    private fun getAppDataFileList(drive: Drive): List<File> {
        return try {
            // SY queried mimeType='application/x-gzip' but uploaded octet-stream; match by name only.
            drive.files()
                .list()
                .setSpaces("appDataFolder")
                .setQ("name = '$remoteFileName'")
                .setFields("files(id, name, createdTime, appProperties)")
                .execute()
                .files
                .orEmpty()
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Could not list the Drive app data folder" }
            emptyList()
        }
    }

    suspend fun deleteSyncDataFromGoogleDrive(): DeleteSyncDataStatus {
        val drive = googleDriveService.driveService ?: return DeleteSyncDataStatus.NOT_INITIALIZED
        return withContext(Dispatchers.IO) {
            try {
                googleDriveService.refreshToken()
                val files = getAppDataFileList(drive)
                if (files.isEmpty()) {
                    DeleteSyncDataStatus.NO_FILES
                } else {
                    files.forEach { drive.files().delete(it.id).execute() }
                    DeleteSyncDataStatus.SUCCESS
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Error deleting Drive sync data" }
                DeleteSyncDataStatus.ERROR
            }
        }
    }

    companion object {
        private const val MIME_TYPE = "application/octet-stream"
    }
}

class GoogleDriveService(private val context: Context, private val syncPreferences: SyncPreferences) {
    var driveService: Drive? = null
        private set

    private val jsonFactory: JsonFactory = JacksonFactory.getDefaultInstance()
    private val clientId get() = syncPreferences.effectiveGoogleClientId()

    // Android OAuth clients have no secret: send none rather than an empty one.
    private val clientSecret: String? get() = syncPreferences.effectiveGoogleClientSecret().ifBlank { null }

    init {
        initGoogleDriveService()
    }

    private fun initGoogleDriveService() {
        val accessToken = syncPreferences.googleDriveAccessToken.get()
        val refreshToken = syncPreferences.googleDriveRefreshToken.get()
        driveService = if (accessToken.isEmpty() || refreshToken.isEmpty() || clientId.isBlank()) {
            null
        } else {
            buildDrive(accessToken, refreshToken)
        }
    }

    /** Opens the browser on Google's sign-in page. Callers check [SyncPreferences.isGoogleClientSet] first. */
    fun getSignInIntent(): Intent {
        val flow = GoogleAuthorizationCodeFlow.Builder(
            NetHttpTransport(),
            jsonFactory,
            clientId,
            clientSecret,
            listOf(DriveScopes.DRIVE_FILE, DriveScopes.DRIVE_APPDATA),
        ).setAccessType("offline").build()

        // PKCE: only the app that opened this page can use the code Google sends back
        val pkce = PkceUtil.generateS256Codes()
        syncPreferences.googleDriveCodeVerifier.set(pkce.codeVerifier)

        val url = flow.newAuthorizationUrl()
            .setRedirectUri(KomiyomiLinks.GOOGLE_DRIVE_REDIRECT_URI)
            .setApprovalPrompt("force")
            .setState(KomiLoginGuard.begin(LOGIN_GUARD_KEY))
            .set("code_challenge", pkce.codeChallenge)
            .set("code_challenge_method", "S256")
            .build()

        return Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    internal suspend fun refreshToken() = withContext(Dispatchers.IO) {
        val refreshToken = syncPreferences.googleDriveRefreshToken.get()
        if (refreshToken.isEmpty() || clientId.isBlank()) {
            throw Exception(context.stringResource(KMR.strings.sync_google_drive_not_signed_in))
        }

        val credential = credential()
        credential.refreshToken = refreshToken

        try {
            credential.refreshToken()
            val newAccessToken = credential.accessToken
            syncPreferences.googleDriveAccessToken.set(newAccessToken)
            driveService = buildDrive(newAccessToken, credential.refreshToken ?: refreshToken)
        } catch (e: TokenResponseException) {
            // "invalid_grant" = the refresh token was revoked; the user must sign in again.
            logcat(LogPriority.ERROR, e) { "Failed to refresh the Google access token (${e.details?.error})" }
            throw Exception(e.message ?: "Unknown error", e)
        } catch (e: IOException) {
            logcat(LogPriority.ERROR, e) { "Failed to refresh the Google access token" }
            throw Exception(e.message ?: "Unknown error", e)
        }
    }

    private fun credential(): GoogleCredential = GoogleCredential.Builder()
        .setJsonFactory(jsonFactory)
        .setTransport(NetHttpTransport())
        .setClientSecrets(clientId, clientSecret)
        .build()

    private fun buildDrive(accessToken: String, refreshToken: String): Drive {
        val credential = credential().apply {
            this.accessToken = accessToken
            this.refreshToken = refreshToken
        }
        return Drive.Builder(NetHttpTransport(), jsonFactory, credential)
            .setApplicationName("Komiyomi")
            .build()
    }

    /** Exchanges the code from the redirect for tokens. Runs network I/O: call it off the main thread. */
    fun handleAuthorizationCode(
        authorizationCode: String,
        activity: Activity,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit,
    ) {
        try {
            val tokenResponse: GoogleTokenResponse = GoogleAuthorizationCodeTokenRequest(
                NetHttpTransport(),
                jsonFactory,
                clientId,
                clientSecret,
                authorizationCode,
                KomiyomiLinks.GOOGLE_DRIVE_REDIRECT_URI,
            )
                .setGrantType("authorization_code")
                .set("code_verifier", syncPreferences.googleDriveCodeVerifier.get())
                .execute()

            syncPreferences.googleDriveAccessToken.set(tokenResponse.accessToken)
            syncPreferences.googleDriveRefreshToken.set(tokenResponse.refreshToken.orEmpty())
            initGoogleDriveService()

            activity.runOnUiThread { onSuccess() }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed to handle the Google authorization code" }
            activity.runOnUiThread { onFailure(e.localizedMessage ?: "Unknown error") }
        } finally {
            syncPreferences.googleDriveCodeVerifier.delete()
        }
    }

    fun signOut() {
        syncPreferences.googleDriveAccessToken.delete()
        syncPreferences.googleDriveRefreshToken.delete()
        driveService = null
    }

    companion object {
        /** Name of the Drive sign-in in [KomiLoginGuard]. */
        const val LOGIN_GUARD_KEY = "google-drive"
    }
}
