package com.example.buckme

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import javax.net.ssl.SSLException

/**
 * One published release, read from the app's update.json:
 *
 * {
 *   "versionCode": 3,
 *   "versionName": "1.2.0",
 *   "apkUrl": "https://.../app-release.apk",
 *   "sha256": "<64 hex chars of the APK>",
 *   "size": 12345678,              (optional, bytes)
 *   "releaseNotes": "What changed" (optional)
 * }
 */
data class UpdateRelease(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val size: Long,
    val releaseNotes: String,
)

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    /** Only reported for checks the user started. */
    data object UpToDate : UpdateStatus
    data class Available(val release: UpdateRelease) : UpdateStatus
    /** [percent] is -1 when the server did not say how big the file is. */
    data class Downloading(val release: UpdateRelease, val percent: Int) : UpdateStatus
    data object Verifying : UpdateStatus
    data class ReadyToInstall(val release: UpdateRelease, val file: File) : UpdateStatus
    data class Failed(val message: String, val release: UpdateRelease? = null) : UpdateStatus
}

/**
 * In-app updater for apps installed outside the Play Store.
 *
 * Safety: the manifest and APK must come over https; the APK must match the published
 * SHA-256 (and size, when given), and before Android's installer is opened the archive
 * must have this app's package name, a higher version code than the one installed and
 * the same signing certificate. Nothing is installed without the user confirming in
 * the system installer.
 *
 * One instance per process ([get]), so a download keeps going while the user moves
 * between screens.
 */
class ApkUpdater private constructor(
    private val context: Context,
    private val manifestUrl: String,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.getSharedPreferences("in_app_updates", Context.MODE_PRIVATE)
    private val dir = File(context.cacheDir, "updates")
    private var job: Job? = null

    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val status: StateFlow<UpdateStatus> = _status.asStateFlow()

    val installedVersionName: String get() = packageInfo().versionName ?: "?"
    val installedVersionCode: Long get() = versionCodeOf(packageInfo())

    /**
     * Checks the manifest. Automatic checks ([manual] = false) run at most every
     * [AUTO_CHECK_INTERVAL_MS], stay silent on network errors, and do not re-offer a
     * version the user postponed with [later] until a day has passed.
     */
    fun check(manual: Boolean) {
        if (isBusy()) return
        if (!manual && System.currentTimeMillis() - prefs.getLong(KEY_LAST_CHECK, 0) < AUTO_CHECK_INTERVAL_MS) return
        job = scope.launch {
            _status.value = UpdateStatus.Checking
            try {
                val release = withContext(Dispatchers.IO) { fetchManifest() }
                prefs.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
                _status.value = when {
                    release == null || release.versionCode <= installedVersionCode ->
                        if (manual) UpdateStatus.UpToDate else UpdateStatus.Idle
                    !manual && isPostponed(release) -> UpdateStatus.Idle
                    else -> verifiedDownload(release)?.let { UpdateStatus.ReadyToInstall(release, it) }
                        ?: UpdateStatus.Available(release)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _status.value = if (manual) UpdateStatus.Failed(friendly(e)) else UpdateStatus.Idle
            }
        }
    }

    /** Downloads and verifies [release]; ends in [UpdateStatus.ReadyToInstall] or [UpdateStatus.Failed]. */
    fun download(release: UpdateRelease) {
        if (isBusy()) return
        job = scope.launch {
            try {
                val file = withContext(Dispatchers.IO) { downloadAndVerify(release) }
                _status.value = UpdateStatus.ReadyToInstall(release, file)
            } catch (e: CancellationException) {
                _status.value = UpdateStatus.Available(release)
                throw e
            } catch (e: Exception) {
                _status.value = UpdateStatus.Failed(friendly(e), release)
            }
        }
    }

    fun cancelDownload() { job?.cancel() }

    /** Android 8+ needs the user to allow this app to install apps once. */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Opens the system screen where the user allows installs from this app. */
    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    /** Hands the verified APK to Android's installer. Returns false if permission is still needed. */
    fun install(): Boolean {
        val ready = _status.value as? UpdateStatus.ReadyToInstall ?: return false
        if (!canInstall()) { openInstallPermissionSettings(); return false }
        if (!ready.file.isFile) { _status.value = UpdateStatus.Available(ready.release); return false }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", ready.file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }
            .onFailure { _status.value = UpdateStatus.Failed("Could not open the installer: ${it.message}", ready.release) }
            .isSuccess
    }

    /** "Later": hide the prompt; automatic checks will not offer this version again for a day. */
    fun later() {
        val release = when (val s = _status.value) {
            is UpdateStatus.Available -> s.release
            is UpdateStatus.ReadyToInstall -> s.release
            is UpdateStatus.Failed -> s.release
            else -> null
        }
        if (release != null) prefs.edit()
            .putLong(KEY_POSTPONED_CODE, release.versionCode)
            .putLong(KEY_POSTPONED_AT, System.currentTimeMillis())
            .apply()
        dismiss()
    }

    /** Closes any message without changing what is downloaded. */
    fun dismiss() {
        if (isBusy()) return
        _status.value = UpdateStatus.Idle
    }

    private fun isBusy() = _status.value.let {
        it is UpdateStatus.Checking || it is UpdateStatus.Downloading || it is UpdateStatus.Verifying
    }

    private fun isPostponed(release: UpdateRelease) =
        prefs.getLong(KEY_POSTPONED_CODE, -1) == release.versionCode &&
            System.currentTimeMillis() - prefs.getLong(KEY_POSTPONED_AT, 0) < POSTPONE_MS

    // ---------------------------------------------------------------- network

    /** Returns null when no release has been published yet (HTTP 404). */
    private fun fetchManifest(): UpdateRelease? {
        val conn = open(manifestUrl)
        try {
            if (conn.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("Update server answered HTTP ${conn.responseCode}")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            if (text.length > 64 * 1024) throw IOException("Update information is too large")
            return parseManifest(text)
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun downloadAndVerify(release: UpdateRelease): File {
        verifiedDownload(release)?.let { return it }
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() } // only one update kept at a time
        val part = File(dir, "${context.packageName}-${release.versionCode}.apk.part")
        val target = File(dir, "${context.packageName}-${release.versionCode}.apk")

        _status.value = UpdateStatus.Downloading(release, 0)
        val digest = MessageDigest.getInstance("SHA-256")
        val conn = open(release.apkUrl)
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("Download failed: HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.size
            if (release.size > 0 && conn.contentLengthLong > 0 && conn.contentLengthLong != release.size) {
                throw IOException("The download is not the published size; it was not installed.")
            }
            var done = 0L
            var lastPercent = -2
            conn.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        kotlin.coroutines.coroutineContext.ensureActive() // "Cancel" stops the download
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        done += n
                        if (release.size > 0 && done > release.size) throw IOException("The download is larger than published; it was not installed.")
                        val percent = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else -1
                        if (percent != lastPercent) { _status.value = UpdateStatus.Downloading(release, percent); lastPercent = percent }
                    }
                }
            }
        } catch (e: Exception) {
            part.delete()
            throw e
        } finally {
            conn.disconnect()
        }

        _status.value = UpdateStatus.Verifying
        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        if (!sha.equals(release.sha256, ignoreCase = true)) {
            part.delete()
            throw SecurityException("The download did not match the published checksum; it was not installed.")
        }
        if (!part.renameTo(target)) { part.delete(); throw IOException("Could not save the update.") }
        try {
            checkArchive(target, release)
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        return target
    }

    /** A previously downloaded file for [release] that still verifies, or null. */
    private fun verifiedDownload(release: UpdateRelease): File? {
        val f = File(dir, "${context.packageName}-${release.versionCode}.apk")
        if (!f.isFile) return null
        return runCatching {
            if (!sha256(f).equals(release.sha256, ignoreCase = true)) error("stale")
            checkArchive(f, release)
            f
        }.getOrElse { f.delete(); null }
    }

    /** The APK must be this app, the advertised version, newer than installed, and signed by the same key. */
    private fun checkArchive(file: File, release: UpdateRelease) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
        else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flags)
            ?: throw SecurityException("The download is not a valid app package; it was not installed.")
        if (archive.packageName != context.packageName) throw SecurityException("The download is a different app (${archive.packageName}); it was not installed.")
        val code = versionCodeOf(archive)
        if (code != release.versionCode) throw SecurityException("The download is version $code, not the published ${release.versionCode}; it was not installed.")
        if (code <= installedVersionCode) throw SecurityException("The download is not newer than the installed version.")
        val installed = signers(packageInfo(flags))
        val incoming = signers(archive)
        if (installed.isEmpty() || incoming.isEmpty() || installed != incoming) {
            throw SecurityException("The update is signed with a different key than this app; it was not installed.")
        }
    }

    // ---------------------------------------------------------------- helpers

    private fun open(url: String): HttpURLConnection {
        require(url.startsWith("https://")) { "Updates are only downloaded over https." }
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true // https -> https only; HttpURLConnection never downgrades
            setRequestProperty("User-Agent", "${context.packageName}/$installedVersionName")
            setRequestProperty("Cache-Control", "no-cache")
        }
    }

    private fun packageInfo(flags: Int = 0): PackageInfo =
        context.packageManager.getPackageInfo(context.packageName, flags)

    @SuppressLint("NewApi")
    private fun signers(info: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val s = info.signingInfo ?: return emptySet()
            if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION") info.signatures
        } ?: return emptySet()
        return sigs.map { sha256(it.toByteArray()) }.toSet()
    }

    private fun friendly(e: Exception): String = when (e) {
        is UnknownHostException -> "No internet connection. Check your network and try again."
        is SocketTimeoutException -> "The update server took too long to answer. Try again later."
        is SSLException -> "Secure connection failed. Check that the device's date and time are correct."
        is SecurityException -> e.message ?: "The update failed a security check and was not installed."
        else -> e.message ?: "Something went wrong while updating."
    }

    companion object {
        const val AUTO_CHECK_INTERVAL_MS = 12L * 60 * 60 * 1000
        private const val POSTPONE_MS = 24L * 60 * 60 * 1000
        private const val KEY_LAST_CHECK = "last_check"
        private const val KEY_POSTPONED_CODE = "postponed_code"
        private const val KEY_POSTPONED_AT = "postponed_at"

        @Volatile private var shared: ApkUpdater? = null

        /** The process-wide updater. [manifestUrl] must be https. */
        fun get(context: Context, manifestUrl: String): ApkUpdater =
            shared ?: synchronized(this) {
                shared ?: ApkUpdater(context.applicationContext, manifestUrl).also { shared = it }
            }

        /** Parses and validates update.json; throws IOException when it is malformed. */
        fun parseManifest(text: String): UpdateRelease {
            val json = try { JSONObject(text) } catch (e: Exception) { throw IOException("Update information is not valid JSON.") }
            fun str(key: String) = json.optString(key, "").trim()
            val release = UpdateRelease(
                versionCode = json.optLong("versionCode", -1),
                versionName = str("versionName"),
                apkUrl = str("apkUrl"),
                sha256 = str("sha256").lowercase(),
                size = json.optLong("size", -1),
                releaseNotes = str("releaseNotes"),
            )
            if (release.versionCode <= 0) throw IOException("Update information has no valid versionCode.")
            if (release.versionName.isEmpty()) throw IOException("Update information has no versionName.")
            if (!release.apkUrl.startsWith("https://")) throw IOException("Update download address must use https.")
            if (!Regex("^[0-9a-f]{64}$").matches(release.sha256)) throw IOException("Update information has no valid sha256.")
            return release
        }

        private fun versionCodeOf(info: PackageInfo): Long =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
            else @Suppress("DEPRECATION") info.versionCode.toLong()

        private fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        private fun sha256(file: File): String {
            val d = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) { val n = input.read(buf); if (n < 0) break; d.update(buf, 0, n) }
            }
            return d.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
