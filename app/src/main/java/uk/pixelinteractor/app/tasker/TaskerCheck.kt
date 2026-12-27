package uk.pixelinteractor.app.tasker

import android.content.Context
import android.content.pm.PackageManager

object TaskerCheck {
    const val PACKAGE = "net.dinglisch.android.taskerm"

    fun installed(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo(PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun spokenStatus(context: Context): String {
        return if (installed(context)) {
            "Tasker is installed. Detecting it is not the same as controlling it. Using Tasker needs Tasker's permission for outside apps to run tasks, which you turn on in Tasker."
        } else {
            "Tasker is not installed. If you install it later, Watson can detect it. Using it still needs Tasker's permission for outside apps to run tasks, which you turn on in Tasker."
        }
    }
}
