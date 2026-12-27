package com.example.cyberpunktcg.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

// Get the install result, and schedule checks again after the app is replaced.
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_MY_PACKAGE_REPLACED -> UpdateJobService.sync(context)
            ACTION_STATUS -> {
                val updater = AppUpdater.get(context)
                val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                updater.onInstallResult(
                    when (status) {
                        PackageInstaller.STATUS_SUCCESS -> InstallResult.SUCCESS
                        // The player may also have closed the system dialog. The file can still be installed later.
                        PackageInstaller.STATUS_PENDING_USER_ACTION, PackageInstaller.STATUS_FAILURE_ABORTED -> InstallResult.WAITING
                        PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> InstallResult.UNSUITABLE
                        else -> InstallResult.FAILED
                    },
                )
                // Android blocks this dialog from the background. Settings will still offer the update.
                if (status == PackageInstaller.STATUS_PENDING_USER_ACTION && updater.visibleScreens > 0) {
                    intent.confirmation()?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun Intent.confirmation(): Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
    } else {
        getParcelableExtra(Intent.EXTRA_INTENT)
    }

    internal companion object {
        const val ACTION_STATUS = "com.example.cyberpunktcg.action.UPDATE_STATUS"
    }
}
