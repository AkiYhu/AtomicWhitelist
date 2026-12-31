package io.github.akiyhu.atomicwhitelist.data

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.akiyhu.atomicwhitelist.Config
import io.github.akiyhu.atomicwhitelist.ConfigStore
import io.github.akiyhu.atomicwhitelist.WhitelistApp
import io.github.libxposed.service.HookedTarget
import io.github.libxposed.service.HotReloadResult
import io.github.libxposed.service.XposedService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

data class ManualOutcome(val success: Boolean, val message: String)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    companion object {
        const val TARGET_PACKAGE = "com.vivo.musicwidgetmix"
        private const val TARGET_EDIT_ACTIVITY =
            "com.vivo.musicwidgetmix.activity.WidgetAppEditActivity"
    }

    private val uiPrefs = UiPrefs(application)

    // ---- Theme / UI settings -------------------------------------------------
    var theme by mutableStateOf(uiPrefs.load())
        private set

    // ---- Hook config ---------------------------------------------------------
    var config by mutableStateOf(loadConfig())
        private set

    // ---- Framework / host status --------------------------------------------
    var serviceConnected by mutableStateOf(false)
        private set
    var frameworkName by mutableStateOf("")
        private set
    var frameworkVersion by mutableStateOf("")
        private set
    var apiVersion by mutableStateOf(0)
        private set
    var inScope by mutableStateOf(false)
        private set
    var runningTargets by mutableStateOf<List<HookedTarget>>(emptyList())
        private set
    var targetInstalled by mutableStateOf(false)
        private set
    var targetVersionName by mutableStateOf("")
        private set
    var targetVersionCode by mutableStateOf(0L)
        private set
    var scopeRequesting by mutableStateOf(false)
        private set
    var hotReloading by mutableStateOf(false)
        private set

    // ---- Apps / picker -------------------------------------------------------
    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set
    var isLoadingApps by mutableStateOf(true)
        private set
    var pickerMode by mutableStateOf<PickerMode?>(null)
        private set
    var pickerSelected by mutableStateOf<Set<String>>(emptySet())
        private set
    var pickerOnlyMedia by mutableStateOf(true)

    // ---- Transient bottom banner --------------------------------------------
    var banner by mutableStateOf<String?>(null)
        private set
    private var bannerJob: Job? = null

    init {
        viewModelScope.launch {
            WhitelistApp.serviceFlow.collect {
                refreshHost()
            }
        }
        refreshHost()
        loadApps()
    }

    private fun loadConfig(): Config =
        Config.fromJson(ConfigStore.loadLocal(getApplication()).toJson())

    private inline fun updateConfig(block: (Config) -> Unit) {
        val next = Config.fromJson(config.toJson())
        block(next)
        next.normalize()
        ConfigStore.saveLocal(getApplication(), next)
        config = Config.fromJson(next.toJson())
    }

    // ---- Framework service ---------------------------------------------------

    fun refreshHost() {
        val service = WhitelistApp.currentService
        serviceConnected = service != null
        if (service == null) {
            frameworkName = ""
            frameworkVersion = ""
            apiVersion = 0
            inScope = false
            runningTargets = emptyList()
        } else {
            frameworkName = service.frameworkName ?: ""
            frameworkVersion = service.frameworkVersion ?: ""
            apiVersion = service.apiVersion
            inScope = runCatching { service.scope?.contains(TARGET_PACKAGE) == true }.getOrDefault(false)
            runningTargets = if (apiVersion >= XposedService.API_102) {
                runCatching { service.runningTargets ?: emptyList() }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
        }
        refreshTargetInfo()
    }

    fun refreshTargetInfo() {
        try {
            val pm = getApplication<Application>().packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(TARGET_PACKAGE, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(TARGET_PACKAGE, 0)
            }
            targetInstalled = true
            targetVersionName = info.versionName ?: ""
            targetVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
        } catch (_: Throwable) {
            targetInstalled = false
            targetVersionName = ""
            targetVersionCode = 0L
        }
    }

    fun requestScope() {
        val service = WhitelistApp.currentService ?: return
        if (scopeRequesting) return
        scopeRequesting = true
        try {
            service.requestScope(listOf(TARGET_PACKAGE), object : XposedService.OnScopeEventListener {
                override fun onScopeRequestApproved(approved: List<String>) {
                    viewModelScope.launch(Dispatchers.Main.immediate) {
                        scopeRequesting = false
                        refreshHost()
                        showBanner("作用域申请成功，请重启一次原子随身听")
                    }
                }

                override fun onScopeRequestFailed(message: String) {
                    viewModelScope.launch(Dispatchers.Main.immediate) {
                        scopeRequesting = false
                        refreshHost()
                        showBanner("作用域申请失败：$message")
                    }
                }
            })
        } catch (t: Throwable) {
            scopeRequesting = false
            showBanner("作用域申请失败：${t.message ?: "未知错误"}")
        }
    }

    fun hotReloadTargets() {
        val service = WhitelistApp.currentService ?: return
        if (service.apiVersion < XposedService.API_102) {
            showBanner("当前框架不支持代码热重载（需要 API 102）")
            return
        }
        val targets = runCatching { service.runningTargets ?: emptyList() }.getOrDefault(emptyList())
        if (targets.isEmpty()) {
            showBanner("没有运行中的原子随身听进程")
            return
        }
        if (hotReloading) return
        hotReloading = true
        val remaining = AtomicInteger(targets.size)
        val succeeded = AtomicInteger(0)
        for (target in targets) {
            try {
                service.hotReloadModule(target, null, XposedService.HotReloadCallback { _, result ->
                    if (result != null && result.status() == HotReloadResult.Status.SUCCEEDED) {
                        succeeded.incrementAndGet()
                    }
                    if (remaining.decrementAndGet() <= 0) {
                        viewModelScope.launch(Dispatchers.Main.immediate) {
                            hotReloading = false
                            refreshHost()
                            showBanner("热重载完成：${succeeded.get()}/${targets.size} 个进程成功")
                        }
                    }
                })
            } catch (_: Throwable) {
                if (remaining.decrementAndGet() <= 0) {
                    hotReloading = false
                    refreshHost()
                    showBanner("热重载完成：${succeeded.get()}/${targets.size} 个进程成功")
                }
            }
        }
    }

    // ---- Config mutations ----------------------------------------------------

    fun setEnabled(value: Boolean) = updateConfig { it.enabled = value }
    fun setAddToMain(value: Boolean) = updateConfig { it.addToMain = value }
    fun setAddToCooperate(value: Boolean) = updateConfig { it.addToCooperate = value }
    fun setAddToLock(value: Boolean) = updateConfig { it.addToLock = value }
    fun setAddToIsland(value: Boolean) = updateConfig { it.addToIsland = value }
    fun setIgnoreRemoveList(value: Boolean) = updateConfig { it.ignoreRemoveList = value }
    fun setReplaceOfficial(value: Boolean) = updateConfig { it.replaceOfficial = value }
    fun setAllowAll(value: Boolean) = updateConfig { it.allowAllPlayers = value }

    fun removeAdded(pkg: String) {
        updateConfig { it.added.remove(pkg) }
        showBanner("已移除 $pkg")
    }

    fun removeExcluded(pkg: String) {
        updateConfig { it.excluded.remove(pkg) }
        showBanner("已移除 $pkg")
    }

    fun applyManualInput(text: String, exclude: Boolean): ManualOutcome {
        var addedCount = 0
        var invalidCount = 0
        val tokens = text.split(Regex("[\\s,;，；]+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return ManualOutcome(false, "请输入至少一个包名")
        updateConfig { c ->
            for (token in tokens) {
                val pkg = token.trim()
                if (!Config.isValidPackageName(pkg)) {
                    invalidCount++
                    continue
                }
                if (exclude) {
                    c.added.remove(pkg)
                    if (c.excluded.add(pkg)) addedCount++
                } else {
                    c.excluded.remove(pkg)
                    if (c.added.add(pkg)) addedCount++
                }
            }
        }
        if (addedCount == 0 && invalidCount > 0) {
            return ManualOutcome(false, "没有有效的包名（示例：com.example.music）")
        }
        if (addedCount == 0) return ManualOutcome(false, "包名已存在，无需重复添加")
        var message = (if (exclude) "已排除 " else "已添加 ") + addedCount + " 个应用"
        if (invalidCount > 0) message += "，忽略 $invalidCount 个无效包名"
        showBanner(message)
        return ManualOutcome(true, message)
    }

    // ---- Installed apps / picker --------------------------------------------

    private fun loadApps() {
        if (!isLoadingApps && apps.isNotEmpty()) return
        isLoadingApps = true
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { AppScanner.scanApps(getApplication(), allSelectedPackages()) }
                    .getOrDefault(emptyList())
            }
            apps = loaded
            isLoadingApps = false
        }
    }

    private fun allSelectedPackages(): Set<String> {
        val c = config
        return c.added.toSet() + c.excluded.toSet()
    }

    fun openPicker(mode: PickerMode) {
        pickerSelected = if (mode == PickerMode.ADD) config.added.toSet() else config.excluded.toSet()
        pickerOnlyMedia = true
        pickerMode = mode
        if (apps.isEmpty() && !isLoadingApps) loadApps()
    }

    fun closePicker() {
        pickerMode = null
    }

    fun togglePickerPackage(pkg: String) {
        pickerSelected = if (pkg in pickerSelected) pickerSelected - pkg else pickerSelected + pkg
    }

    fun confirmPicker() {
        val mode = pickerMode ?: return
        val chosen = pickerSelected.filter { Config.isValidPackageName(it) }
        updateConfig { c ->
            if (mode == PickerMode.ADD) {
                c.added.clear()
                chosen.forEach {
                    c.excluded.remove(it)
                    c.added.add(it)
                }
            } else {
                c.excluded.clear()
                chosen.forEach {
                    c.added.remove(it)
                    c.excluded.add(it)
                }
            }
        }
        pickerMode = null
        showBanner(if (mode == PickerMode.ADD) "已更新追加白名单" else "已更新排除名单")
    }

    // ---- Theme settings ------------------------------------------------------

    fun updateTheme(block: (ThemeSettings) -> ThemeSettings) {
        val next = block(theme)
        uiPrefs.save(next)
        theme = next
    }

    // ---- Misc ----------------------------------------------------------------

    fun showBanner(message: String) {
        banner = message
        bannerJob?.cancel()
        bannerJob = viewModelScope.launch {
            delay(2800)
            if (banner == message) banner = null
        }
    }

    fun openTargetEditor() {
        runCatching {
            val intent = Intent().apply {
                component = ComponentName(TARGET_PACKAGE, TARGET_EDIT_ACTIVITY)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            getApplication<Application>().startActivity(intent)
        }.onFailure { showBanner("无法打开编辑页，请确认已安装原子随身听") }
    }

    fun openTargetApp() {
        val app = getApplication<Application>()
        val launch = app.packageManager.getLaunchIntentForPackage(TARGET_PACKAGE)
        if (launch == null) {
            openTargetEditor()
            return
        }
        runCatching {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(launch)
        }.onFailure { showBanner("无法打开原子随身听") }
    }
}
