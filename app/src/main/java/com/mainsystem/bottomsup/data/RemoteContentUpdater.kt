package com.mainsystem.bottomsup.data

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.mainsystem.bottomsup.BuildConfig

/**
 * Checks Firebase Remote Config for newer card packs. One parameter per mode, named
 * `content_<mode id>`, holding the same JSON as assets/content/<mode>.json. The app never
 * waits for this: it plays on whatever is stored locally and silently picks up new content.
 *
 * If the app was built without a google-services.json, Firebase isn't configured and this is a no-op.
 */
object RemoteContentUpdater {
    private const val TAG = "RemoteContentUpdater"
    const val KEY_PREFIX = "content_"

    fun check(context: Context, repository: ContentRepository) {
        val app = try {
            FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)
        } catch (e: Exception) {
            null
        }
        if (app == null) {
            Log.i(TAG, "Firebase not configured; using bundled content only")
            return
        }
        try {
            val config = FirebaseRemoteConfig.getInstance()
            config.setConfigSettingsAsync(
                FirebaseRemoteConfigSettings.Builder()
                    .setMinimumFetchIntervalInSeconds(if (BuildConfig.DEBUG) 60 else 3600)
                    .build()
            )
            // Apply anything fetched on a previous launch first, then look for something newer.
            applyFrom(config, repository)
            config.fetchAndActivate().addOnCompleteListener { task ->
                if (task.isSuccessful) applyFrom(config, repository)
                else Log.i(TAG, "Remote Config fetch failed (probably offline)", task.exception)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Remote Config unavailable", e)
        }
    }

    private fun applyFrom(config: FirebaseRemoteConfig, repository: ContentRepository) {
        for (mode in GameMode.playable) {
            val json = config.getString(KEY_PREFIX + mode.id)
            if (json.isNotBlank()) repository.offerUpdate(mode, json)
        }
    }
}
