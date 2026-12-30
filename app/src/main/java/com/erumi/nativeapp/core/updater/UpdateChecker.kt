package com.erumi.nativeapp.core.updater

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val MAX_MANIFEST_BYTES = 256 * 1024L

/**
 * Checks the Cloudflare R2 update manifest and evaluates version eligibility
 * using `versionCode` (never `versionName` string comparison).
 */
class UpdateChecker(
    private val context: Context,
    private val client: OkHttpClient = defaultClient,
    private val gson: Gson = Gson()
) {

    suspend fun checkForUpdate(
        manifestUrl: String = UpdateConfig.manifestUrl
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val (installedCode, installedName) = getInstalledVersion()

        try {
            val request = Request.Builder()
                .url(manifestUrl)
                .get()
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error(
                        message = "Update server returned HTTP ${response.code}"
                    )
                }

                val responseBody = response.body
                    ?: return@withContext UpdateCheckResult.Error("Empty update manifest")
                val contentLength = responseBody.contentLength()
                if (contentLength > MAX_MANIFEST_BYTES) {
                    return@withContext UpdateCheckResult.Error("Update manifest exceeds maximum size")
                }
                val bytes = responseBody.byteStream().use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(4096)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        total += read
                        if (total > MAX_MANIFEST_BYTES) {
                            return@withContext UpdateCheckResult.Error("Update manifest exceeds maximum size")
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
                val body = bytes.toString(Charsets.UTF_8).trim()
                if (body.isEmpty()) {
                    return@withContext UpdateCheckResult.Error("Empty update manifest")
                }

                val manifest = try {
                    gson.fromJson(body, UpdateManifest::class.java)
                } catch (e: JsonSyntaxException) {
                    Log.w(UpdateConfig.TAG, "Invalid manifest JSON", e)
                    return@withContext UpdateCheckResult.Error("Invalid update metadata", e)
                } ?: return@withContext UpdateCheckResult.Error("Empty update metadata")

                when (val validation = UpdateManifestValidator.validate(manifest)) {
                    is ManifestValidationResult.Invalid -> {
                        Log.w(UpdateConfig.TAG, "Manifest rejected: ${validation.reason}")
                        return@withContext UpdateCheckResult.Error(
                            message = "Update metadata failed security validation: ${validation.reason}"
                        )
                    }
                    ManifestValidationResult.Valid -> Unit
                }

                evaluateManifest(manifest, installedCode, installedName)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (throwable: Throwable) {
            val msg = when (throwable) {
                is IOException -> "Unable to reach update server. Check your internet connection."
                else -> "Failed to check for updates: ${throwable.message ?: throwable.javaClass.simpleName}"
            }
            Log.w(UpdateConfig.TAG, "Update check failed: ${throwable.message}", throwable)
            UpdateCheckResult.Error(msg, throwable)
        }
    }

    internal fun evaluateManifest(
        manifest: UpdateManifest,
        installedVersionCode: Long,
        installedVersionName: String
    ): UpdateCheckResult = Companion.evaluateManifest(manifest, installedVersionCode, installedVersionName)

    fun getInstalledVersion(): Pair<Long, String> {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                context.packageName,
                android.content.pm.PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0)
        }
        val code = PackageInfoCompat.getLongVersionCode(info)
        val name = info.versionName ?: "0.0.0"
        return code to name
    }

    companion object {
        internal fun evaluateManifest(
            manifest: UpdateManifest,
            installedVersionCode: Long,
            installedVersionName: String
        ): UpdateCheckResult {
            val isUnsupported = installedVersionCode < manifest.minimumSupportedVersion.toLong()
            val isNewerAvailable = manifest.versionCode.toLong() > installedVersionCode

            return if (isNewerAvailable || isUnsupported) {
                UpdateCheckResult.UpdateAvailable(
                    manifest = manifest,
                    isMandatory = manifest.mandatory || isUnsupported,
                    isUnsupportedVersion = isUnsupported,
                    installedVersionCode = installedVersionCode,
                    installedVersionName = installedVersionName
                )
            } else {
                UpdateCheckResult.UpToDate(installedVersionCode)
            }
        }

        val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(UpdateConfig.CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
                .readTimeout(UpdateConfig.READ_TIMEOUT_SEC, TimeUnit.SECONDS)
                .callTimeout(UpdateConfig.READ_TIMEOUT_SEC + 15L, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(false)
                .addNetworkInterceptor { chain ->
                    val req = chain.request()
                    val url = req.url
                    if (!url.isHttps) {
                        throw IOException("Insecure update URL rejected: ${url.scheme}")
                    }
                    val allowed = UpdateConfig.allowedHosts
                    val host = url.host.lowercase(Locale.US)
                    if (allowed.isEmpty() || host !in allowed) {
                        throw IOException("Untrusted update redirect host rejected: $host")
                    }
                    chain.proceed(req)
                }
                .build()
        }
    }
}
