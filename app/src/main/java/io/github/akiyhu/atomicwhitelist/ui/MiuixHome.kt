package io.github.akiyhu.atomicwhitelist.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.akiyhu.atomicwhitelist.BuildConfig
import io.github.akiyhu.atomicwhitelist.data.AccentColorOption
import io.github.akiyhu.atomicwhitelist.data.AppEntry
import io.github.akiyhu.atomicwhitelist.data.AppViewModel
import io.github.akiyhu.atomicwhitelist.data.ColorModeOption
import io.github.akiyhu.atomicwhitelist.data.PickerMode
import io.github.akiyhu.atomicwhitelist.data.UiStyle
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun MiuixHome(vm: AppViewModel, selectedTab: Int, onSelectTab: (Int) -> Unit) {
    val theme = vm.theme
    val tabs = HomeTab.entries
    var manualDialog by remember { mutableStateOf<Boolean?>(null) }
    val scrollBehavior = MiuixScrollBehavior()
    val titles = listOf("原子随身听白名单", "白名单管理", "外观与设置")

    Scaffold(
        topBar = {
            TopAppBar(
                title = titles.getOrElse(selectedTab) { titles[0] },
                scrollBehavior = scrollBehavior,
                actions = {
                    if (selectedTab == 1) {
                        IconButton(onClick = { manualDialog = false }) {
                            Icon(Icons.Rounded.Add, contentDescription = "手动添加包名", tint = colorScheme.onSurface)
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (theme.floatingBottomBar) {
                FloatingNavigationBar {
                    tabs.forEachIndexed { index, tab ->
                        FloatingNavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { onSelectTab(index) },
                            icon = tab.icon,
                            label = tab.label
                        )
                    }
                }
            } else {
                NavigationBar {
                    tabs.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { onSelectTab(index) },
                            icon = tab.icon,
                            label = tab.label
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
        ) {
            when (selectedTab) {
                0 -> MiuixOverviewTab(vm, innerPadding, onJumpToWhitelist = { onSelectTab(1) })
                1 -> MiuixWhitelistTab(vm, innerPadding, onManual = { manualDialog = it })
                else -> MiuixAppearanceTab(vm, innerPadding)
            }
            BannerHost(
                banner = vm.banner,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = innerPadding.calculateBottomPadding() + 14.dp, start = 20.dp, end = 20.dp)
            )
        }
    }

    manualDialog?.let { exclude ->
        ManualPackageDialog(
            exclude = exclude,
            onDismiss = { manualDialog = null },
            onSubmit = { vm.applyManualInput(it, exclude) }
        )
    }
}

@Composable
private fun MiuixOverviewTab(
    vm: AppViewModel,
    contentPadding: PaddingValues,
    onJumpToWhitelist: () -> Unit
) {
    val config = vm.config
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .scrollEndHaptic(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
            start = 12.dp,
            end = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { MiuixStatusCard(vm) }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                MiuixSwitchRow(
                    icon = Icons.Rounded.Bolt,
                    title = "启用模块",
                    summary = if (config.enabled) "配置通过 Remote Preferences 实时生效" else "已停用，原子随身听原逻辑生效",
                    checked = config.enabled,
                    onCheckedChange = vm::setEnabled
                )
            }
        }

        item {
            SmallTitle(text = "当前策略")
            Card(modifier = Modifier.fillMaxWidth()) {
                BasicComponent(
                    title = "追加白名单 · ${config.added.size} 个应用",
                    summary = buildString {
                        append("主白名单")
                        if (config.addToCooperate) append(" / 合作列表")
                        if (config.addToLock) append(" / 锁屏")
                        if (config.addToIsland) append(" / 通知岛")
                        if (config.replaceOfficial) append(" · 仅自定义模式")
                        if (config.allowAllPlayers) append(" · 全局放行")
                    },
                    startAction = {
                        Icon(
                            Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    },
                    endActions = {
                        Text("管理 ›", color = colorScheme.primary, fontSize = 13.sp)
                    },
                    onClick = onJumpToWhitelist
                )
                BasicComponent(
                    title = "排除名单 · ${config.excluded.size} 个应用",
                    summary = "排除项优先级最高，会从所有白名单与判断中移除",
                    startAction = {
                        Icon(
                            Icons.Rounded.Security,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    }
                )
            }
        }

        item {
            SmallTitle(text = "原子随身听")
            Card(modifier = Modifier.fillMaxWidth()) {
                BasicComponent(
                    title = if (vm.targetInstalled) "v${vm.targetVersionName} (${vm.targetVersionCode})" else "未检测到原子随身听",
                    summary = if (vm.targetInstalled) {
                        "5.2.0.x 兼容配置 · ${AppViewModel.TARGET_PACKAGE}"
                    } else {
                        "请安装原子随身听 5.2.0.6"
                    },
                    startAction = {
                        Icon(
                            Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = if (vm.targetInstalled) colorScheme.primary else colorScheme.error,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        text = "打开编辑页",
                        onClick = vm::openTargetEditor,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        text = "打开原子随身听",
                        onClick = vm::openTargetApp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MiuixStatusCard(vm: AppViewModel) {
    val state = when {
        !vm.serviceConnected -> Triple("未连接 LSPosed", Icons.Rounded.ErrorOutline, colorScheme.error)
        !vm.inScope -> Triple("缺少作用域", Icons.Rounded.ErrorOutline, colorScheme.error)
        vm.runningTargets.isNotEmpty() -> Triple("运行中", Icons.Rounded.CheckCircle, colorScheme.primary)
        else -> Triple("等待目标进程", Icons.Rounded.Sync, colorScheme.onSurfaceVariantSummary)
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(state.second, contentDescription = null, tint = state.third)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = state.first,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .then(Modifier)
                ) {
                    Text(
                        text = if (vm.serviceConnected) "API ${vm.apiVersion}" else "libxposed",
                        color = state.third,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (vm.serviceConnected) {
                    "${vm.frameworkName} ${vm.frameworkVersion} · ${if (vm.inScope) "作用域已授权" else "尚未授权作用域"}"
                } else {
                    "请在 LSPosed / 支持 libxposed API 的框架中启用本模块"
                },
                fontSize = 13.sp,
                color = colorScheme.onSurfaceVariantSummary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (vm.runningTargets.isEmpty()) {
                    "运行中的目标：暂无（打开原子随身听后自动出现）"
                } else {
                    "运行中的目标：" + vm.runningTargets.joinToString("、") {
                        "${it.processName} (PID ${it.pid})"
                    }
                },
                fontSize = 13.sp,
                color = colorScheme.onSurfaceVariantSummary
            )

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    text = when {
                        !vm.serviceConnected -> "等待服务"
                        vm.scopeRequesting -> "申请中…"
                        vm.inScope -> "作用域已授权"
                        else -> "申请作用域"
                    },
                    onClick = { if (vm.serviceConnected && !vm.inScope && !vm.scopeRequesting) vm.requestScope() },
                    enabled = vm.serviceConnected && !vm.inScope && !vm.scopeRequesting,
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (vm.serviceConnected && !vm.inScope && !vm.scopeRequesting) 1f else 0.45f)
                )
                TextButton(
                    text = when {
                        vm.hotReloading -> "正在热重载…"
                        !vm.serviceConnected -> "热重载模块"
                        vm.apiVersion < 102 -> "热重载需 API 102"
                        vm.runningTargets.isEmpty() -> "热重载模块"
                        else -> "热重载模块 (${vm.runningTargets.size})"
                    },
                    onClick = { vm.hotReloadTargets() },
                    enabled = vm.serviceConnected && vm.apiVersion >= 102 &&
                        vm.runningTargets.isNotEmpty() && !vm.hotReloading,
                    modifier = Modifier
                        .weight(1f)
                        .alpha(
                            if (vm.serviceConnected && vm.apiVersion >= 102 &&
                                vm.runningTargets.isNotEmpty() && !vm.hotReloading
                            ) 1f else 0.45f
                        )
                )
            }
        }
    }
}

@Composable
private fun MiuixWhitelistTab(
    vm: AppViewModel,
    contentPadding: PaddingValues,
    onManual: (Boolean) -> Unit
) {
    val config = vm.config
    val appMap = remember(vm.apps) { vm.apps.associateBy { it.packageName } }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .scrollEndHaptic(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 4.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
            start = 12.dp,
            end = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SmallTitle(text = "追加白名单 (${config.added.size})")
            Card(modifier = Modifier.fillMaxWidth()) {
                if (config.added.isEmpty()) {
                    BasicComponent(
                        title = "尚未添加应用",
                        summary = "从已安装应用中选择，或手动输入包名",
                        startAction = {
                            Icon(
                                Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(end = 12.dp)
                            )
                        }
                    )
                } else {
                    config.added.forEach { pkg ->
                        val app = appMap[pkg] ?: AppEntry(pkg, pkg, true, false, false, null)
                        BasicComponent(
                            title = app.label,
                            summary = if (app.isInstalled) app.packageName else "${app.packageName} (未安装)",
                            startAction = {
                                Box(modifier = Modifier.padding(end = 12.dp)) {
                                    AppIconBox(
                                        app = app,
                                        fallbackLabel = pkg,
                                        size = 38.dp,
                                        corner = 10.dp,
                                        fallbackColor = colorScheme.secondaryContainer,
                                        fallbackTint = colorScheme.onSecondaryContainer
                                    )
                                }
                            },
                            endActions = {
                                IconButton(onClick = { vm.removeAdded(pkg) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "移除",
                                        tint = colorScheme.error
                                    )
                                }
                            }
                        )
                    }
                }
                BasicComponent(
                    title = "选择已安装应用",
                    summary = "带搜索与媒体应用筛选，可多选",
                    startAction = {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    },
                    onClick = { vm.openPicker(PickerMode.ADD) }
                )
                BasicComponent(
                    title = "手动输入包名",
                    summary = "支持换行或逗号分隔，适合未安装/隐藏应用",
                    startAction = {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    },
                    onClick = { onManual(false) }
                )
            }
        }

        item {
            SmallTitle(text = "生效范围")
            Card(modifier = Modifier.fillMaxWidth()) {
                MiuixSwitchRow(
                    icon = Icons.Rounded.Bolt,
                    title = "主白名单",
                    summary = "播放识别、控制中心、媒体会话与常驻保活",
                    checked = config.addToMain,
                    onCheckedChange = vm::setAddToMain
                )
                MiuixSwitchRow(
                    icon = Icons.Rounded.Apps,
                    title = "合作列表（编辑页显示）",
                    summary = "让应用出现在原子随身听编辑页「其他音源」中并可被选择",
                    checked = config.addToCooperate,
                    onCheckedChange = vm::setAddToCooperate
                )
                MiuixSwitchRow(
                    icon = Icons.Rounded.Memory,
                    title = "锁屏白名单",
                    summary = "锁屏音乐组件可显示并控制该应用",
                    checked = config.addToLock,
                    onCheckedChange = vm::setAddToLock
                )
                MiuixSwitchRow(
                    icon = Icons.Rounded.Sync,
                    title = "通知岛白名单",
                    summary = "OriginOS 原子岛 / 超级通知可显示该应用",
                    checked = config.addToIsland,
                    onCheckedChange = vm::setAddToIsland
                )
            }
        }

        item {
            SmallTitle(text = "高级规则")
            Card(modifier = Modifier.fillMaxWidth()) {
                MiuixSwitchRow(
                    icon = Icons.Rounded.Refresh,
                    title = "忽略官方移除名单",
                    summary = "让 remove_app_lists 失效，恢复被官方移除的应用",
                    checked = config.ignoreRemoveList,
                    onCheckedChange = vm::setIgnoreRemoveList
                )
                MiuixSwitchRow(
                    icon = Icons.Rounded.Security,
                    title = "仅使用自定义白名单",
                    summary = "清空官方默认、合作、锁屏和推荐列表（实验性）",
                    checked = config.replaceOfficial,
                    onCheckedChange = vm::setReplaceOfficial
                )
                MiuixSwitchRow(
                    icon = Icons.Rounded.OpenInNew,
                    title = "全局放行所有应用",
                    summary = "除系统核心、官方进程黑名单和排除项外全部放行（实验性）",
                    checked = config.allowAllPlayers,
                    onCheckedChange = vm::setAllowAll
                )
            }
        }

        item {
            SmallTitle(text = "白名单排除 (${config.excluded.size})")
            Card(modifier = Modifier.fillMaxWidth()) {
                if (config.excluded.isEmpty()) {
                    BasicComponent(
                        title = "尚未排除任何应用",
                        summary = "排除项会从所有白名单与判断中移除",
                        startAction = {
                            Icon(
                                Icons.Rounded.Security,
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(end = 12.dp)
                            )
                        }
                    )
                } else {
                    config.excluded.forEach { pkg ->
                        val app = appMap[pkg] ?: AppEntry(pkg, pkg, true, false, false, null)
                        BasicComponent(
                            title = app.label,
                            summary = if (app.isInstalled) app.packageName else "${app.packageName} (未安装)",
                            startAction = {
                                Box(modifier = Modifier.padding(end = 12.dp)) {
                                    AppIconBox(
                                        app = app,
                                        fallbackLabel = pkg,
                                        size = 38.dp,
                                        corner = 10.dp,
                                        fallbackColor = colorScheme.secondaryContainer,
                                        fallbackTint = colorScheme.onSecondaryContainer
                                    )
                                }
                            },
                            endActions = {
                                IconButton(onClick = { vm.removeExcluded(pkg) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "移除",
                                        tint = colorScheme.error
                                    )
                                }
                            }
                        )
                    }
                }
                BasicComponent(
                    title = "选择要排除的应用",
                    summary = "从已安装应用中选择",
                    startAction = {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = null,
                            tint = colorScheme.error,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    },
                    onClick = { vm.openPicker(PickerMode.EXCLUDE) }
                )
                BasicComponent(
                    title = "手动输入排除包名",
                    summary = "支持换行或逗号分隔",
                    startAction = {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    },
                    onClick = { onManual(true) }
                )
            }
        }
    }
}

@Composable
private fun MiuixAppearanceTab(vm: AppViewModel, contentPadding: PaddingValues) {
    val theme = vm.theme
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .scrollEndHaptic(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 4.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
            start = 12.dp,
            end = 12.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SmallTitle(text = "界面风格")
            Card(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.padding(12.dp)) {
                    TabRowWithContour(
                        tabs = UiStyle.entries.map { it.label },
                        selectedTabIndex = theme.uiStyle.ordinal,
                        onTabSelected = { index ->
                            vm.updateTheme { it.copy(uiStyle = UiStyle.entries[index]) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            SmallTitle(text = "颜色模式")
            Card(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.padding(12.dp)) {
                    TabRowWithContour(
                        tabs = ColorModeOption.entries.map { it.label },
                        selectedTabIndex = theme.colorMode.ordinal,
                        onTabSelected = { index ->
                            vm.updateTheme { it.copy(colorMode = ColorModeOption.entries[index]) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                MiuixSwitchRow(
                    icon = Icons.Rounded.Bolt,
                    title = "Monet 动态取色",
                    summary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        "从壁纸提取主题色；选择自定义主题色时自动使用所选颜色"
                    } else {
                        "需要 Android 12 及以上"
                    },
                    checked = theme.useMonet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                    onCheckedChange = { enabled -> vm.updateTheme { it.copy(useMonet = enabled) } },
                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                )
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        text = "主题色",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface
                    )
                    Spacer(Modifier.height(10.dp))
                    AccentColorPickerRow(theme.accentColor) { option ->
                        vm.updateTheme { it.copy(accentColor = option) }
                    }
                }
            }
        }

        item {
            SmallTitle(text = "Miuix 选项")
            Card(modifier = Modifier.fillMaxWidth()) {
                MiuixSwitchRow(
                    icon = Icons.Rounded.Tune,
                    title = "悬浮胶囊底栏",
                    summary = "仅在 Miuix 风格下生效",
                    checked = theme.floatingBottomBar,
                    onCheckedChange = { enabled -> vm.updateTheme { it.copy(floatingBottomBar = enabled) } }
                )
            }
        }

        item {
            SmallTitle(text = "关于")
            Card(modifier = Modifier.fillMaxWidth()) {
                BasicComponent(
                    title = "AtomicWhitelist",
                    summary = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · libxposed API 101 / 102",
                    startAction = {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    }
                )
                BasicComponent(
                    title = "设计目标",
                    summary = "自由、开放、简洁、美观；仅解除本地限制与云控，不联网、不上传数据"
                )
                BasicComponent(
                    title = "当前主题环境",
                    summary = "${UiStyle.entries[theme.uiStyle.ordinal].label} · ${ColorModeOption.entries[theme.colorMode.ordinal].label}" +
                        " · ${AccentColorOption.entries[theme.accentColor.ordinal].label}"
                )
            }
        }
    }
}

@Composable
private fun MiuixSwitchRow(
    icon: ImageVector,
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    BasicComponent(
        title = title,
        summary = summary,
        startAction = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(end = 12.dp)
            )
        },
        endActions = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled
            )
        },
        onClick = { if (enabled) onCheckedChange(!checked) }
    )
}
