package uk.pixelinteractor.app.nav

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

object AppLaunch {
    fun launchByName(context: Context, name: String): String {
        val query = name.lowercase().trim()
        if (query.isBlank()) return "Say launch, then the app name."
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        val match = apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase() == query
        } ?: apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase().contains(query)
        } ?: return "I cannot find an app called $name."
        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?: return "Android would not open ${match.loadLabel(pm)}."
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launch)
        return "Opening ${match.loadLabel(pm)}."
    }
}
