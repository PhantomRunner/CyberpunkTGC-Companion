package com.example.cyberpunktcg.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal enum class InstallResult { SUCCESS, WAITING, UNSUITABLE, FAILED }

internal interface UpdateInstaller {
    // Whether Android can install without asking the player.
    val unattended: Boolean

    // Whether the file is a later build of this app signed with the same key.
    suspend fun accepts(apk: File): Boolean

    // UpdateReceiver gets the result. A successful update stops this process.
    suspend fun install(apk: File)
}

internal class PackageUpdateInstaller(private val context: Context) : UpdateInstaller {
    override val unattended
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && context.packageManager.canRequestPackageInstalls()

    override suspend fun accepts(apk: File): Boolean = withContext(Dispatchers.IO) {
        val candidate = context.packageManager.getPackageArchiveInfo(apk.path, SIGNERS) ?: return@withContext false
        val installed = context.packageManager.getPackageInfo(context.packageName, SIGNERS)
        val signers = candidate.signers()
        candidate.packageName == context.packageName && candidate.code() > installed.code() &&
            // Some devices cannot read signers from a file. Android checks them again when installing.
            (signers.isEmpty() || signers.containsAll(installed.signers()))
    }

    override suspend fun install(apk: File) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        for (old in installer.mySessions) runCatching { installer.abandonSession(old.sessionId) }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { output ->
                    apk.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                // Android adds the result to this explicit intent, so it must be mutable.
                val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val status = Intent(context, UpdateReceiver::class.java).setAction(UpdateReceiver.ACTION_STATUS)
                session.commit(
                    PendingIntent.getBroadcast(context, id, status, PendingIntent.FLAG_UPDATE_CURRENT or mutable).intentSender,
                )
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    private companion object {
        // Before Android 13 the certificates of a file are read only with the older flag.
        @Suppress("DEPRECATION")
        val SIGNERS = PackageManager.GET_SIGNATURES or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0
    }
}

@Suppress("DEPRECATION")
private fun PackageInfo.code(): Long =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) longVersionCode else versionCode.toLong()

@Suppress("DEPRECATION")
private fun PackageInfo.signers(): Set<Signature> {
    val current = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) signingInfo?.apkContentsSigners else null
    return (current ?: signatures).orEmpty().toSet()
}
