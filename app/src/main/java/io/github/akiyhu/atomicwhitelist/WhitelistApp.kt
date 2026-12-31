package io.github.akiyhu.atomicwhitelist

import android.app.Application
import android.content.SharedPreferences
import android.util.Log
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Module app Application. Binds to the libxposed framework service and mirrors
 * the config into framework remote preferences, which are readable (and pushed
 * live) inside the hooked target process.
 */
class WhitelistApp : Application(), XposedServiceHelper.OnServiceListener {

    companion object {
        private const val TAG = "AtomicWhitelist"

        private val _serviceFlow = MutableStateFlow<XposedService?>(null)
        val serviceFlow: StateFlow<XposedService?> = _serviceFlow.asStateFlow()

        val currentService: XposedService?
            get() = _serviceFlow.value

        /** Pushes the config JSON to framework remote preferences if connected. */
        @JvmStatic
        fun pushRemote(json: String?): Boolean {
            val service = _serviceFlow.value ?: return false
            if (json == null) return false
            return try {
                val prefs: SharedPreferences =
                    service.getRemotePreferences(ConfigStore.REMOTE_GROUP)
                prefs.edit().putString(ConfigStore.REMOTE_KEY, json).commit()
            } catch (t: Throwable) {
                Log.w(TAG, "push remote prefs failed", t)
                false
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        XposedServiceHelper.registerListener(this)
    }

    override fun onServiceBind(service: XposedService) {
        _serviceFlow.value = service
        runCatching {
            pushRemote(ConfigStore.loadLocal(this).toJson())
        }.onFailure { Log.w(TAG, "initial remote sync failed", it) }
    }

    override fun onServiceDied(service: XposedService) {
        if (_serviceFlow.value === service) {
            _serviceFlow.value = null
        }
    }
}
