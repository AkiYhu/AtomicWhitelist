package io.github.akiyhu.atomicwhitelist.ui

import android.os.Build
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.akiyhu.atomicwhitelist.BuildConfig
import io.github.akiyhu.atomicwhitelist.data.AccentColorOption
import io.github.akiyhu.atomicwhitelist.data.AppEntry
import io.github.akiyhu.atomicwhitelist.data.AppViewModel
import io.github.akiyhu.atomicwhitelist.data.ColorModeOption
import io.github.akiyhu.atomicwhitelist.data.PickerMode
import io.github.akiyhu.atomicwhitelist.data.UiStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaterialHome(vm: AppViewModel, selectedTab: Int, onSelectTab: (Int) -> Unit) {
    val tabs = HomeTab.entries
    var manualDialog by remember { mutableStateOf<Boolean?>(null) }
    val titles = listOf("原子随身听白名单", "白名单管理", "外观与设置")

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        titles.getOrElse(selectedTab) { titles[0] },
                        fontWeight = FontWeight.SemiBold
                    )
                },
                actions = {
                    if (selectedTab == 1) {
                        IconButton(onClick = { manualDialog = false }) {
                            Icon(Icons.Rounded.Add, contentDescription = "手动添加包名")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { onSelectTab(index) },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            when (selectedTab) {
                0 -> Md3OverviewTab(vm, innerPadding, onJumpToWhitelist = { onSelectTab(1) })
                1 -> Md3WhitelistTab(vm, innerPadding, onManual = { manualDialog = it })
                else -> Md3AppearanceTab(vm, innerPadding)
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
private fun Md3SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 2.dp)
    )
}

@Composable
private fun Md3Card(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column { content() }
    }
}

@Composable
private fun Md3SwitchRow(
    icon: ImageVector,
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    ListItem(
        leadingContent = {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(summary, fontSize = 12.5.sp) },
        trailingContent = {
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(enabled = enabled) { onCheckedChange(!checked) }
    )
}

@Composable
private fun Md3ActionRow(
    icon: ImageVector,
    title: String,
    summary: String,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    trailingText: String? = null,
    onClick: () -> Unit
) {
    ListItem(
        leadingContent = { Icon(icon, contentDescription = null, tint = iconTint) },
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(summary, fontSize = 12.5.sp) },
        trailingContent = trailingText?.let { { Text(it, color = MaterialTheme.colorScheme.primary) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@Composable
private fun Md3OverviewTab(
    vm: AppViewModel,
    contentPadding: PaddingValues,
    onJumpToWhitelist: () -> Unit
) {
    val config = vm.config
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
            start = 14.dp,
            end = 14.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Md3StatusCard(vm) }

        item {
            Md3Card {
                Md3SwitchRow(
                    icon = Icons.Rounded.Bolt,
                    title = "启用模块",
                    summary = if (config.enabled) "配置通过 Remote Preferences 实时生效"
                    else "已停用，原子随身听原逻辑生效",
                    checked = config.enabled,
                    onCheckedChange = vm::setEnabled
                )
            }
        }

        item {
            Md3SectionHeader("当前策略")
            Md3Card {
                Md3ActionRow(
                    icon = Icons.Rounded.MusicNote,
                    title = "追加白名单 · ${config.added.size} 个应用",
                    summary = buildString {
                        append("主白名单")
                        if (config.addToCooperate) append(" / 合作列表")
                        if (config.addToLock) append(" / 锁屏")
                        if (config.addToIsland) append(" / 通知岛")
                        if (config.replaceOfficial) append(" · 仅自定义模式")
                        if (config.allowAllPlayers) append(" · 全局放行")
                    },
                    trailingText = "管理 ›",
                    onClick = onJumpToWhitelist
                )
                ListItem(
                    leadingContent = {
                        Icon(
                            Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    headlineContent = { Text("排除名单 · ${config.excluded.size} 个应用", fontWeight = FontWeight.Medium) },
                    supportingContent = { Text("排除项优先级最高，会从所有白名单与判断中移除", fontSize = 12.5.sp) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
        }

        item {
            Md3SectionHeader("原子随身听")
            Md3Card {
                ListItem(
                    leadingContent = {
                        Icon(
                            Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = if (vm.targetInstalled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error
                        )
                    },
                    headlineContent = {
                        Text(
                            if (vm.targetInstalled) "v${vm.targetVersionName} (${vm.targetVersionCode})"
                            else "未检测到原子随身听",
                            fontWeight = FontWeight.Medium
                        )
                    },
                    supportingContent = {
                        Text(
                            if (vm.targetInstalled) "5.2.0.x 兼容配置 · ${AppViewModel.TARGET_PACKAGE}"
                            else "请安装原子随身听 5.2.0.6",
                            fontSize = 12.5.sp
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = vm::openTargetEditor,
                        modifier = Modifier.weight(1f)
                    ) { Text("打开编辑页") }
                    FilledTonalButton(
                        onClick = vm::openTargetApp,
                        modifier = Modifier.weight(1f)
                    ) { Text("打开原子随身听") }
                }
            }
        }
    }
}

@Composable
private fun Md3StatusCard(vm: AppViewModel) {
    val connected = vm.serviceConnected
    val running = vm.runningTargets.isNotEmpty()
    val error = connected && !vm.inScope
    val container = when {
        error -> MaterialTheme.colorScheme.errorContainer
        connected && running -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val onContainer = when {
        error -> MaterialTheme.colorScheme.onErrorContainer
        connected && running -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val title = when {
        !connected -> "未连接 LSPosed"
        !vm.inScope -> "缺少作用域"
        running -> "运行中"
        else -> "等待目标进程"
    }
    val icon = when {
        !connected || !vm.inScope -> Icons.Rounded.ErrorOutline
        running -> Icons.Rounded.CheckCircle
        else -> Icons.Rounded.Sync
    }

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = container,
        contentColor = onContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = onContainer)
                Spacer(Modifier.width(8.dp))
                Text(title, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (connected) "API ${vm.apiVersion}" else "libxposed",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = onContainer.copy(alpha = 0.8f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (connected) {
                    "${vm.frameworkName} ${vm.frameworkVersion} · ${if (vm.inScope) "作用域已授权" else "尚未授权作用域"}"
                } else {
                    "请在 LSPosed / 支持 libxposed API 的框架中启用本模块"
                },
                fontSize = 13.sp,
                color = onContainer.copy(alpha = 0.86f)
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
                color = onContainer.copy(alpha = 0.86f)
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val canScope = connected && !vm.inScope && !vm.scopeRequesting
                val tonalColors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    contentColor = onContainer,
                    disabledContainerColor = onContainer.copy(alpha = 0.10f),
                    disabledContentColor = onContainer.copy(alpha = 0.58f)
                )
                FilledTonalButton(
                    onClick = { vm.requestScope() },
                    enabled = canScope,
                    colors = tonalColors,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        when {
                            !connected -> "等待服务"
                            vm.scopeRequesting -> "申请中…"
                            vm.inScope -> "作用域已授权"
                            else -> "申请作用域"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val canReload = connected && vm.apiVersion >= 102 && running && !vm.hotReloading
                FilledTonalButton(
                    onClick = { vm.hotReloadTargets() },
                    enabled = canReload,
                    colors = tonalColors,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        when {
                            vm.hotReloading -> "正在热重载…"
                            !connected -> "热重载模块"
                            vm.apiVersion < 102 -> "需 API 102"
                            !running -> "热重载模块"
                            else -> "热重载 (${vm.runningTargets.size})"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun Md3WhitelistTab(
    vm: AppViewModel,
    contentPadding: PaddingValues,
    onManual: (Boolean) -> Unit
) {
    val config = vm.config
    val appMap = remember(vm.apps) { vm.apps.associateBy { it.packageName } }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
            start = 14.dp,
            end = 14.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Md3SectionHeader("追加白名单 (${config.added.size})")
            Md3Card {
                if (config.added.isEmpty()) {
                    ListItem(
                        leadingContent = {
                            Icon(
                                Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        headlineContent = { Text("尚未添加应用", fontWeight = FontWeight.Medium) },
                        supportingContent = { Text("从已安装应用中选择，或手动输入包名") },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                } else {
                    config.added.forEach { pkg ->
                        val app = appMap[pkg] ?: AppEntry(pkg, pkg, true, false, false, null)
                        ListItem(
                            leadingContent = {
                                AppIconBox(
                                    app = app,
                                    fallbackLabel = pkg,
                                    size = 40.dp,
                                    fallbackColor = MaterialTheme.colorScheme.secondaryContainer,
                                    fallbackTint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            },
                            headlineContent = {
                                Text(app.label, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                Text(
                                    if (app.isInstalled) app.packageName else "${app.packageName} (未安装)",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingContent = {
                                IconButton(onClick = { vm.removeAdded(pkg) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "移除",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                }
                Md3ActionRow(
                    icon = Icons.Rounded.Add,
                    title = "选择已安装应用",
                    summary = "带搜索与媒体应用筛选，可多选",
                    onClick = { vm.openPicker(PickerMode.ADD) }
                )
                Md3ActionRow(
                    icon = Icons.Rounded.Tune,
                    title = "手动输入包名",
                    summary = "支持换行或逗号分隔，适合未安装/隐藏应用",
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = { onManual(false) }
                )
            }
        }

        item {
            Md3SectionHeader("生效范围")
            Md3Card {
                Md3SwitchRow(Icons.Rounded.Bolt, "主白名单", "播放识别、控制中心、媒体会话与常驻保活", config.addToMain, vm::setAddToMain)
                Md3SwitchRow(Icons.Rounded.Apps, "合作列表（编辑页显示）", "让应用出现在编辑页「其他音源」中并可被选择", config.addToCooperate, vm::setAddToCooperate)
                Md3SwitchRow(Icons.Rounded.Memory, "锁屏白名单", "锁屏音乐组件可显示并控制该应用", config.addToLock, vm::setAddToLock)
                Md3SwitchRow(Icons.Rounded.Sync, "通知岛白名单", "OriginOS 原子岛 / 超级通知可显示该应用", config.addToIsland, vm::setAddToIsland)
            }
        }

        item {
            Md3SectionHeader("高级规则")
            Md3Card {
                Md3SwitchRow(Icons.Rounded.Refresh, "忽略官方移除名单", "让 remove_app_lists 失效，恢复被官方移除的应用", config.ignoreRemoveList, vm::setIgnoreRemoveList)
                Md3SwitchRow(Icons.Rounded.Security, "仅使用自定义白名单", "清空官方默认、合作、锁屏和推荐列表（实验性）", config.replaceOfficial, vm::setReplaceOfficial)
                Md3SwitchRow(Icons.Rounded.OpenInNew, "全局放行所有应用", "除系统核心、官方进程黑名单和排除项外全部放行（实验性）", config.allowAllPlayers, vm::setAllowAll)
            }
        }

        item {
            Md3SectionHeader("白名单排除 (${config.excluded.size})")
            Md3Card {
                if (config.excluded.isEmpty()) {
                    ListItem(
                        leadingContent = {
                            Icon(
                                Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        headlineContent = { Text("尚未排除任何应用", fontWeight = FontWeight.Medium) },
                        supportingContent = { Text("排除项会从所有白名单与判断中移除") },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                } else {
                    config.excluded.forEach { pkg ->
                        val app = appMap[pkg] ?: AppEntry(pkg, pkg, true, false, false, null)
                        ListItem(
                            leadingContent = {
                                AppIconBox(
                                    app = app,
                                    fallbackLabel = pkg,
                                    size = 40.dp,
                                    fallbackColor = MaterialTheme.colorScheme.secondaryContainer,
                                    fallbackTint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            },
                            headlineContent = {
                                Text(app.label, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                Text(
                                    if (app.isInstalled) app.packageName else "${app.packageName} (未安装)",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingContent = {
                                IconButton(onClick = { vm.removeExcluded(pkg) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "移除",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        )
                    }
                }
                Md3ActionRow(
                    icon = Icons.Rounded.Add,
                    title = "选择要排除的应用",
                    summary = "从已安装应用中选择",
                    iconTint = MaterialTheme.colorScheme.error,
                    onClick = { vm.openPicker(PickerMode.EXCLUDE) }
                )
                Md3ActionRow(
                    icon = Icons.Rounded.Tune,
                    title = "手动输入排除包名",
                    summary = "支持换行或逗号分隔",
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = { onManual(true) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Md3AppearanceTab(vm: AppViewModel, contentPadding: PaddingValues) {
    val theme = vm.theme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
            start = 14.dp,
            end = 14.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Md3SectionHeader("界面风格")
            Md3Card {
                Column(modifier = Modifier.padding(16.dp)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        UiStyle.entries.forEachIndexed { index, style ->
                            SegmentedButton(
                                selected = theme.uiStyle == style,
                                onClick = { vm.updateTheme { it.copy(uiStyle = style) } },
                                shape = SegmentedButtonDefaults.itemShape(index, UiStyle.entries.size)
                            ) { Text(style.label) }
                        }
                    }
                }
            }
        }

        item {
            Md3SectionHeader("颜色模式与主题色")
            Md3Card {
                Column(modifier = Modifier.padding(16.dp)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ColorModeOption.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = theme.colorMode == mode,
                                onClick = { vm.updateTheme { it.copy(colorMode = mode) } },
                                shape = SegmentedButtonDefaults.itemShape(index, ColorModeOption.entries.size)
                            ) { Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("主题色", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(10.dp))
                    AccentColorPickerRow(theme.accentColor) { option ->
                        vm.updateTheme { it.copy(accentColor = option) }
                    }
                }
                Md3SwitchRow(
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
            }
        }

        item {
            Md3SectionHeader("Miuix 选项")
            Md3Card {
                Md3SwitchRow(
                    icon = Icons.Rounded.Tune,
                    title = "悬浮胶囊底栏",
                    summary = "仅在 Miuix 风格下生效",
                    checked = theme.floatingBottomBar,
                    onCheckedChange = { enabled -> vm.updateTheme { it.copy(floatingBottomBar = enabled) } }
                )
            }
        }

        item {
            Md3SectionHeader("关于")
            Md3Card {
                ListItem(
                    leadingContent = {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    headlineContent = { Text("AtomicWhitelist", fontWeight = FontWeight.Medium) },
                    supportingContent = {
                        Text("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · libxposed API 101 / 102")
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
                ListItem(
                    headlineContent = { Text("设计目标", fontWeight = FontWeight.Medium) },
                    supportingContent = {
                        Text("自由、开放、简洁、美观；仅解除本地限制与云控，不联网、不上传数据")
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
                ListItem(
                    headlineContent = { Text("当前主题环境", fontWeight = FontWeight.Medium) },
                    supportingContent = {
                        Text(
                            "${UiStyle.entries[theme.uiStyle.ordinal].label} · " +
                                "${ColorModeOption.entries[theme.colorMode.ordinal].label} · " +
                                AccentColorOption.entries[theme.accentColor.ordinal].label
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
        }
    }
}
