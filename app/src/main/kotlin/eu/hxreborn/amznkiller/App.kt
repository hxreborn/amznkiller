package eu.hxreborn.amznkiller

import android.app.Application
import android.content.Context
import android.util.Log
import eu.hxreborn.amznkiller.prefs.Prefs
import eu.hxreborn.amznkiller.prefs.PrefsRepository
import eu.hxreborn.amznkiller.ui.viewmodel.UpdateViewModel
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class XposedState(
    val active: Boolean = false,
    val frameworkVersion: String? = null,
    val frameworkLabel: String? = null,
)

class App :
    Application(),
    XposedServiceHelper.OnServiceListener {
    @Volatile
    private var mService: XposedService? = null

    lateinit var prefsRepository: PrefsRepository
        private set

    private val _xposedState = MutableStateFlow(XposedState())
    val xposedState: StateFlow<XposedState> = _xposedState.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        val local = getSharedPreferences(Prefs.GROUP, MODE_PRIVATE)
        prefsRepository =
            PrefsRepository(local) {
                runCatching { mService?.getRemotePreferences(Prefs.GROUP) }.getOrNull()
            }
        XposedServiceHelper.registerListener(this)
        UpdateViewModel.preload(this)
    }

    override fun onServiceBind(service: XposedService) {
        Log.i(TAG, "service bound: ${service.frameworkName} v${service.frameworkVersion}")
        mService = service
        prefsRepository.syncToRemote()
        _xposedState.value =
            XposedState(
                active = true,
                frameworkVersion = "${service.frameworkName} v${service.frameworkVersion}",
                frameworkLabel = frameworkLabel(service),
            )
    }

    override fun onServiceDied(service: XposedService) {
        Log.w(TAG, "service died")
        mService = null
        _xposedState.value = XposedState()
    }

    private fun frameworkLabel(service: XposedService): String {
        val version =
            Regex("""^\S+(?: \(\d+\))?""").find(service.frameworkVersion)?.value
                ?: service.frameworkVersion
        return "${service.frameworkName} $version\nAPI ${service.apiVersion}"
    }

    companion object {
        private const val TAG = "AmznKiller"

        fun from(context: Context): App = context.applicationContext as App
    }
}
