package com.mehedieh.ventorypro.backup

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

sealed interface DriveAuth {
    data class Granted(val accessToken: String, val email: String?) : DriveAuth
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveAuth
}

@Serializable
data class DriveFile(
    val id: String,
    val name: String,
    val size: String? = null,
    val createdTime: String? = null,
    val appProperties: Map<String, String>? = null,
)

@Serializable
private data class DriveList(val files: List<DriveFile> = emptyList())

class DriveException(message: String) : Exception(message)

/**
 * Optional backup to the user's own Google Drive, in the hidden per-app `appDataFolder`
 * (only Ventory Pro can see these files; they do not count against the visible Drive tree).
 * Every call is user-initiated. Nothing is uploaded automatically.
 */
@Singleton
class DriveBackupService @Inject constructor(@ApplicationContext private val context: Context) {

    private val scope = Scope("https://www.googleapis.com/auth/drive.appdata")
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).writeTimeout(300, TimeUnit.SECONDS).build()

    fun isOnline(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun authorize(): DriveAuth {
        if (!isOnline()) throw DriveException("You're offline. Google Drive backup needs an internet connection; everything else works offline.")
        val request = AuthorizationRequest.builder().setRequestedScopes(listOf(scope)).build()
        val result = try {
            Identity.getAuthorizationClient(context).authorize(request).await()
        } catch (e: ApiException) {
            throw DriveException(authError(e))
        }
        return toAuth(result)
    }

    fun authResultFromIntent(data: Intent?): DriveAuth {
        val result = try {
            Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
        } catch (e: ApiException) {
            throw DriveException(authError(e))
        }
        return toAuth(result)
    }

    private fun toAuth(r: AuthorizationResult): DriveAuth {
        if (r.hasResolution()) return DriveAuth.NeedsConsent(r.pendingIntent!!)
        val token = r.accessToken ?: throw DriveException("Google did not grant Drive access")
        return DriveAuth.Granted(token, r.toGoogleSignInAccount()?.email)
    }

    private fun authError(e: ApiException) = when (e.statusCode) {
        8, 10 -> "Google sign-in is not configured for this build (OAuth client / SHA-1 missing). See BACKUP_AND_RESTORE.md."
        7 -> "Network error while contacting Google."
        16 -> "Google sign-in was cancelled."
        else -> "Google authorization failed (code ${e.statusCode})."
    }

    suspend fun upload(token: String, file: File, onProgress: (Float) -> Unit): DriveFile = withContext(Dispatchers.IO) {
        val meta = """{"name":${Json.encodeToString(String.serializer(), file.name)},"parents":["appDataFolder"],"mimeType":"application/zip","appProperties":{"app":"ventory-pro"}}"""
        val init = Request.Builder()
            .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id,name,size,createdTime")
            .header("Authorization", "Bearer $token")
            .header("X-Upload-Content-Type", "application/zip")
            .header("X-Upload-Content-Length", file.length().toString())
            .post(meta.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()
        val location = http.newCall(init).execute().use { r ->
            if (!r.isSuccessful) throw DriveException(httpError(r.code, r.body?.string()))
            r.header("Location") ?: throw DriveException("Drive did not return an upload session")
        }
        val body = object : RequestBody() {
            override fun contentType() = "application/zip".toMediaType()
            override fun contentLength() = file.length()
            override fun writeTo(sink: BufferedSink) {
                val total = file.length().coerceAtLeast(1)
                var sent = 0L
                file.inputStream().use { input ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        sink.write(buf, 0, n)
                        sent += n
                        onProgress(sent.toFloat() / total)
                    }
                }
            }
        }
        http.newCall(Request.Builder().url(location).put(body).build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw DriveException(httpError(r.code, text))
            json.decodeFromString(DriveFile.serializer(), text)
        }
    }

    suspend fun list(token: String): List<DriveFile> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&orderBy=createdTime%20desc&pageSize=50&fields=files(id,name,size,createdTime,appProperties)")
            .header("Authorization", "Bearer $token").get().build()
        http.newCall(req).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw DriveException(httpError(r.code, text))
            json.decodeFromString(DriveList.serializer(), text).files
        }
    }

    suspend fun download(token: String, fileId: String, dest: File, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
            .header("Authorization", "Bearer $token").get().build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw DriveException(httpError(r.code, r.body?.string()))
            val body = r.body ?: throw DriveException("Empty download")
            val total = body.contentLength().coerceAtLeast(1)
            dest.parentFile?.mkdirs()
            dest.outputStream().use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(256 * 1024)
                    var got = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        got += n
                        onProgress((got.toFloat() / total).coerceAtMost(1f))
                    }
                }
            }
        }
    }

    suspend fun delete(token: String, fileId: String) = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("https://www.googleapis.com/drive/v3/files/$fileId")
            .header("Authorization", "Bearer $token").delete().build()
        http.newCall(req).execute().use { r -> if (!r.isSuccessful && r.code != 404) throw DriveException(httpError(r.code, r.body?.string())) }
    }

    /** Revoke the app's Drive grant for this Google account. */
    suspend fun revoke(token: String) = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("https://oauth2.googleapis.com/revoke")
            .post("token=$token".toRequestBody("application/x-www-form-urlencoded".toMediaType())).build()
        runCatching { http.newCall(req).execute().close() }
    }

    private fun httpError(code: Int, body: String?) = when (code) {
        401 -> "Google session expired. Please try again."
        403 -> if (body?.contains("storageQuotaExceeded") == true) "Your Google Drive is full." else "Drive access was denied."
        404 -> "Backup not found on Drive."
        else -> "Google Drive error ($code)."
    }
}

