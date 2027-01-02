<div align="center">

# AtomicWhitelist

**原子随身听白名单**

自由追加、排除和接管「原子随身听」的应用白名单，解除本地限制与云控，无需修改目标 APK。

[![Release](https://img.shields.io/github/v/release/AkiYhu/AtomicWhitelist)](https://github.com/AkiYhu/AtomicWhitelist/releases)
[![License](https://img.shields.io/github/license/AkiYhu/AtomicWhitelist)](LICENSE)
[![Platform](https://img.shields.io/badge/Android-10%2B%20%C2%B7%20tested%20on%2015-brightgreen)](#兼容性)
[![Framework](https://img.shields.io/badge/libxposed-API%20101%20%2F%20102-blue)](#要求)
[![UI](https://img.shields.io/badge/UI-Miuix%20%2B%20Material%203-blueviolet)](#功能)

[下载](#下载) · [功能](#功能) · [使用](#使用) · [构建](#构建) · [工作原理](#工作原理)

</div>

---

## 简介

AtomicWhitelist 是一个面向 **原子随身听**（`com.vivo.musicwidgetmix`，实测 **5.2.0.6**）的 **libxposed API 101 / 102** 模块，使用 Jetpack Compose 构建，支持 **Miuix** 与 **Material 3** 两种界面风格。模块通过 [LuckyPray/DexKit](https://github.com/LuckyPray/DexKit) 在目标进程运行时动态定位混淆后的白名单类与方法。

原子随身听内置了一份应用白名单，只有名单内的音乐应用才能出现在编辑页、被播放识别、显示在锁屏与原子岛上，并会受到云端配置下发的影响。AtomicWhitelist 让你完全掌控这份名单：把任意应用加进去、把不想要的踢出去，甚至只保留你自己的名单——全程不需要修改目标 APK，不联网、无云控、不附加多余功能。

## 功能

- **Miuix / Material 3 双风格** — 默认 Miuix（KernelSU 风格大圆角卡片、分段控件、可选悬浮胶囊底栏），设置页可随时切换为 Material 3（分段圆角卡片组）
- **人性化外观** — 跟随系统 / 浅色 / 深色 / 纯黑 AMOLED，Monet 动态取色，6 组圆形主题色卡（壁纸、海蓝、翡翠、紫藤、珊瑚、樱粉）
- **追加白名单** — 从已安装应用中选择（带搜索、媒体应用筛选、图标、多选）或手动输入包名，追加的应用会出现在原子随身听编辑页的「其他音源」中，点击 `+` 即可添加
- **生效范围独立开关** — 主白名单（播放识别 / 控制中心 / 媒体会话 / 常驻保活）、合作列表、锁屏白名单、通知岛白名单，各自独立控制
- **白名单排除** — 被排除的应用从所有名单与判断中剔除，优先级高于官方名单与自定义追加
- **忽略官方移除名单** — 让云控下发的 `remove_app_lists` 失效，恢复被官方移除的应用（如 QQ 音乐）
- **仅使用自定义白名单**（实验性）— 清空全部官方列表，只保留你追加的应用
- **全局放行所有应用**（实验性）— 除系统核心、官方进程黑名单和排除项外，所有应用都视为白名单成员
- **DexKit 运行时定位** — 通过稳定字符串与调用关系查询宿主 dex，动态解析混淆类 / 方法（实测 5.2.0.6 下 27/27 目标、23/23 方法全部由 DexKit 命中，不回退硬编码符号）；DexKit 不可用时回退到 5.2.0.6 已知符号
- **配置实时同步** — 配置经 libxposed Remote Preferences 即时推送到目标进程，改完立即生效，无需重启；ContentProvider 作为回退通道
- **代码热重载（API 102）** — 完整实现 `onHotReloading` / `onHotReloaded`，通过 `HookHandle.replaceHook()` 原子替换全部 Hook；重载时会重新用 DexKit 解析目标。注意：模块内置 DexKit 原生库，LSPosed 2.2.3 会跳过含原生库模块的热重载（日志：`Hot reload with native libraries is supported only for stale targets, skipping`），更新模块后需重启目标进程
- **模块状态面板** — 显示框架版本 / API、作用域授权、运行中的目标进程 PID；支持「一键申请作用域」与「热重载模块」
- **安全兜底** — 所有 Hook 均使用 `ExceptionMode.PROTECTIVE`，内部出错时保持原逻辑，不会导致目标崩溃

## 要求

- 支持 **libxposed API 101 / 102** 的框架，如 LSPosed 2.x（实测 2.2.3，API 102）
- 代码热重载需要框架支持 **API 102** 且允许含原生库模块热重载；LSPosed 2.2.3 实测会跳过（见上方说明），更新模块后请重启目标进程
- 原子随身听 **5.2.0.6**（`com.vivo.musicwidgetmix`）实测通过；DexKit 已替代固定混淆符号，但其他版本（含 OriginOS 6 17.x）未逐一实测，解析失败时会安全降级
- Android 10 及以上（minSdk 29）；Vivo 设备实测 Android 15

## 下载

前往 [Releases](https://github.com/AkiYhu/AtomicWhitelist/releases) 下载最新 APK，或[自行构建](#构建)。

## 使用

1. 安装 APK，在 LSPosed / 支持 libxposed API 的框架中启用模块，作用域勾选「原子随身听」
2. 打开「原子随身听白名单」，首次进入时允许「读取已安装应用列表」授权（用于应用选择器与媒体应用筛选）
3. 在「概览」查看框架 / 作用域 / 目标进程状态；未授权作用域时可点击「申请作用域」一键授权
4. 在「白名单」追加应用或填写排除名单，按需调整「生效范围」与「高级规则」
5. 强行停止并重新打开原子随身听，进入编辑页，追加的应用会出现在「其他音源」，点击 `+` 添加即可
6. 后续修改配置实时生效；更新模块 APK 后，如框架不支持含原生库热重载（LSPosed 2.2.3 默认如此），请强行停止并重新打开原子随身听；支持 API 102 热重载的框架也可在「概览」手动点击「热重载模块」

也可以在模块内直接点击「打开编辑页」或「打开原子随身听」跳转目标页面。

## 兼容性

| 项目 | 已验证 |
| --- | --- |
| 目标应用 | 原子随身听 5.2.0.6（versionCode 5206） |
| 动态解析 | DexKit 2.3.1，实测 `dexkitResolved=27/27`、`methods=23/23`、`legacyFallback=false` |
| 框架 | LSPosed 2.2.3（libxposed API 102） |
| 设备 | Vivo，Android 15 |
| 界面 | Miuix 0.9.3 + Material 3 1.4.0（Compose BOM 2026.02.01） |
| 模块包名 | `io.github.akiyhu.atomicwhitelist` |
| 作用域 | `com.vivo.musicwidgetmix`（`staticScope=true`） |
| 代码热重载 | API 102 实现保留；LSPosed 2.2.3 因模块含原生库跳过，实测更新后需重启目标进程 |

已验证的端到端场景：

- 启动目标进程：DexKit 完成全部 27 个类/方法目标解析，`legacyFallback=false`，21 个 Hook 全部挂载成功（`failed=0`）
- 追加 `com.salt.music`：编辑页「其他音源」出现 Salt Player，点击 `+` 后保存并持久化到「已添加音源」
- 追加 `com.apple.android.music`：配置实时同步后重启编辑页，「其他音源」出现 Apple Music，可点击 `+` 添加
- 追加 `moe.ouom.neriplayer` 并排除 `com.ximalaya.ting.android`：前者出现在「其他音源」，后者不出现
- 开启「仅使用自定义白名单」：编辑页只保留自定义应用，官方合作 / 推荐列表为空；关闭后恢复
- Miuix / Material 3 切换、浅色 / 深色 / 纯黑 AMOLED、自定义主题色与悬浮胶囊底栏正常渲染
- 在模块内点击「热重载模块」：LSPosed 2.2.3 输出 `Hot reload with native libraries is supported only for stale targets, skipping`，目标进程不被热替换
- 从没有 `onHotReloading` 的 v1.0 升级到新版本时，旧代码会拒绝热重载，需先重启一次目标进程

## 构建

项目使用 Gradle + Android Gradle Plugin 构建，需要 **JDK 17+** 与 **Android SDK Platform 37**（可通过 `ANDROID_HOME` 或 `local.properties` 中的 `sdk.dir` 指定 SDK）：

```bash
git clone https://github.com/AkiYhu/AtomicWhitelist.git
cd AtomicWhitelist
./gradlew :app:assembleRelease
# 或使用便捷脚本（自动读取同级 Workspace / AndroidSecrets）
./build.sh
```

本地目录约定（源码目录保持干净，构建产物、测试物料与签名配置不放进仓库）：

```text
AtomicWhitelist/             # 仅源码与 README.md 等仓库文件
AtomicWhitelist-Workspace/   # 构建输出、project cache、测试 APK / 日志等
AndroidSecrets/              # release.jks 与 signing.properties（签名及配置）
```

- 检测到同级 `AtomicWhitelist-Workspace/` 时，Gradle 构建目录自动重定向到 `../AtomicWhitelist-Workspace/build/`，`build.sh` 同时把 project cache 放到 `../AtomicWhitelist-Workspace/.gradle-project/`
- 产物位于 `AtomicWhitelist-Workspace/build/app/outputs/apk/release/app-release.apk`（没有 Workspace 目录时仍为默认 `app/build/outputs/apk/release/app-release.apk`）
- Compose、Miuix、Material 3、libxposed 与 DexKit 依赖由 Gradle 自动解析
- 未配置签名时 release 会回退到 debug 签名；`build.sh` 会自动读取同级 `AndroidSecrets/signing.properties`（可用 `ANDROID_SECRETS` 覆盖），也可通过环境变量或 `local.properties` 配置自己的密钥：

```properties
# local.properties（已被 .gitignore 忽略，切勿提交）
signing.storeFile=/path/to/release.jks
signing.storePassword=your_store_password
signing.keyAlias=your_key_alias
signing.keyPassword=your_key_password
```

对应环境变量：`SIGNING_STORE_FILE`、`SIGNING_STORE_PASSWORD`、`SIGNING_KEY_ALIAS`、`SIGNING_KEY_PASSWORD`（同时兼容 `KEYSTORE`、`KS_PASS`、`KEY_ALIAS`），也可用 Gradle 属性 `-Psigning.storeFile=...` 等传入。DexKit 原生库会随 APK 打包（`arm64-v8a` / `armeabi-v7a` / `x86` / `x86_64`）。

## 项目结构

```
AtomicWhitelist/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/io/github/akiyhu/atomicwhitelist/
│       │   ├── XposedEntry.java          # libxposed 入口、21 个 Hook、热重载
│       │   ├── TargetResolver.java       # DexKit 动态解析宿主编名类 / 方法
│       │   ├── Config.java               # 配置模型 / JSON / 校验
│       │   ├── ConfigStore.java          # 本地存储 / Remote 回退读取
│       │   ├── ConfigProvider.java       # 只读回退 Provider
│       │   ├── WhitelistApp.kt           # Application，绑定 XposedService 并推送 Remote Prefs
│       │   ├── MainActivity.kt           # Compose 入口、边到边、状态栏样式
│       │   ├── data/                     # 主题设置、应用扫描、ViewModel
│       │   └── ui/                       # Miuix / Material 3 界面、主题、应用选择器
│       └── resources/META-INF/xposed/    # java_init.list / module.prop / scope.list
├── gradle/ + gradlew                     # Gradle Wrapper
├── build.gradle.kts / settings.gradle.kts
├── build.sh
├── LICENSE
└── README.md

AtomicWhitelist-Workspace/   # 同级目录：Gradle build/、project cache、测试 APK / 日志
AndroidSecrets/              # 同级目录：release.jks、signing.properties
```

## 工作原理

<details>
<summary>配置同步设计</summary>

```
模块 App（Jetpack Compose 设置界面）
  ├─ SharedPreferences：Config JSON + 独立 UI 偏好
  ├─ XposedService.getRemotePreferences("config").putString("json", ...)  ← 主通道（实时）
  └─ ConfigProvider（content://io.github.akiyhu.atomicwhitelist.provider/config） ← 回退通道

目标进程（com.vivo.musicwidgetmix）
  └─ XposedEntry.config()
       ├─ getRemotePreferences("config").getString("json", null)  ← 实时、无需目标 App 进程常驻
       └─ ConfigStore.get(ctx) 查询 Provider（500ms 缓存，失败则放行原逻辑）
```

- Remote Preferences 在目标进程通过 `XposedModule#getRemotePreferences` 获取，框架通过回调推送更新
- 模块 App 启动时由 `WhitelistApp` 注册 `XposedServiceHelper`，服务绑定后把本地配置推送到远端
- 框架不支持 Remote Preferences 或服务尚未绑定时，回退到 `ConfigProvider`

</details>

<details>
<summary>DexKit 动态解析（LuckyPray/DexKit 2.3.1）</summary>

```
XposedEntry.onPackageReady()
  └─ TargetResolver.resolve(hostClassLoader)
       ├─ System.loadLibrary("dexkit")
       ├─ DexKitBridge.create(hostClassLoader, false)
       ├─ findClass / ClassData.getMethods / MethodData.getInvokes / getUsingStrings
       │    ├─ MusicListUtils：按编辑器列表 key 与 remove 配置字符串定位
       │    ├─ AppUtils：按白名单 key / 日志字符串定位，并用调用关系分类
       │    │    （p→b()、o→p()+g()、u→p()、z→A()、M→o()、S→z()）
       │    ├─ WhitelistManager：从 AppUtils.P / AppUtils.p 的 invoke 目标反推
       │    └─ IslandNotificationManager：按 "IslandNotificationManager" + init(Context)
       └─ 反射取回 Class / Method，交给 Hook 安装；DexKit 不可用时回退 5.2.0.6 符号
```

- 不再依赖单一的 V5 混淆映射；解析结果与耗时写入 LSPosed 日志（`target resolution: ...` / `hooks: ...`）
- 实测 5.2.0.6：`dexkitResolved=27/27`、`methods=23/23`、`legacyFallback=false`，解析耗时约 0.3–0.6s（仅目标进程启动 / 重载时执行一次）
- 目标特征来自稳定资源 key、配置文件名、日志字符串与跨方法调用关系，避免依赖会被混淆的类名 / 方法名

</details>

<details>
<summary>代码热重载（libxposed API 102）</summary>

```
onHotReloading()  → 返回 true 允许重载（配置由 Remote Preferences 重新读取）
onHotReloaded()   → 从旧 HookHandle 的 Executable 取回宿主 ClassLoader
                  → 重新用 DexKit 解析目标类 / 方法 / Hooker
                  → 按 Executable 匹配旧 HookHandle，调用 replaceHook() 原子替换
                  → 新版本不再需要的旧 Hook 统一 unhook()
```

- 每个 Hook 通过 `HookBuilder.setId()` 分配稳定 ID（如 `AppUtils.P`、`MusicListUtils.e`）
- 兼容旧版没有 ID 的 HookHandle：只要 `Executable` 相同也会被复用替换
- 某个 Hook 替换失败时会先 `unhook()` 旧句柄再重新注册；目标类 / 方法缺失只记录到 `failed` 列表，不影响其他 Hook
- `module.prop` 已声明 `autoHotReload=true`
- 注意：模块包含 `libdexkit.so`，LSPosed 2.2.3 对含原生库的模块跳过常规热重载（`Hot reload with native libraries is supported only for stale targets, skipping`），此时需重启目标进程

</details>

<details>
<summary>目标语义（原子随身听 5.2.0.6 实测映射）</summary>

下列名称是 5.2.0.6 的混淆结果，模块运行时由 DexKit 查询语义特征而不是直接引用这些名字；DexKit 失败时才使用它们作为回退：

| 真实类 / 方法 | 原语义 | 用途 |
| --- | --- | --- |
| `com.vivo.musicwidgetmix.utils.d#P(Context,String)Z` | `isInWhiteList` | 主白名单 / 播放识别 / 保活判断 |
| `...d#Q(Context,String)Z` | 常驻白名单判断 | 读取 `resident_music_app_white_list`，空则回退内置表 |
| `...d#M(Context,String)Z` | 合作白名单判断 | 是否允许绑定音乐服务等 |
| `...d#S(Context,String)Z` | 锁屏白名单判断 | 锁屏组件是否支持该应用 |
| `...d#d(Context,String)Z` | 版本 / 支持检查 | 过滤锁屏、支持列表 |
| `...d#p(Context)List` | 合作白名单基础列表 | 静态 `h0` 为空时回退 `t3.v#b()` |
| `...d#o(Context)List` | 合作白名单（减去 remove list） | 编辑页应用来源 |
| `...d#u(Context)List` / `#t(Context)List` | 已安装合作列表 | `t` 额外减去 remove list |
| `...d#A(Context)List` / `#z(Context)List` | 锁屏白名单（`z` 减去 remove list） | 锁屏 / 保活 |
| `...d#C(Context)ArrayList` | 已安装锁屏支持列表 | 供锁屏组件使用 |
| `...d#I(Context)List` | 已安装合作支持列表 | `getSupportPkgList` |
| `...MusicListUtils#g()List` | 官方移除名单 | 来自 `/data/bbkcore/NanoMusicPlayer_remove_app_lists_2.0.xml` |
| `...MusicListUtils#e(Context)List` | 编辑页「已添加音源」 | 键 `musicwidget_list_pkg_type_key` |
| `...MusicListUtils#h(Context)List` | 编辑页「其他音源」 | 键 `musicwidget_list_pkg_other_type_key` |
| `...MusicListUtils#f(Context)List` | 编辑页「更多支持应用」 | 内置 8 个推荐应用减去已安装和 remove list |
| `t3.v#d()/b()/c()List` | `WhitelistManager` 内置主 / 合作 / 通知岛列表 | 远程配置缺失时的硬编码回退；`c()` 专用于原子岛通知 |
| `t3.a#r(Context)V` | 通知岛管理器初始化 | 捕获 Context，辅助无参 Hook 读取配置 |
| `...d#O(Context,String)Z` | 官方进程黑名单判断 | 全局放行模式排除 `music_black_list` 中的进程 |

编辑页路由 `p3.j2#a(...)` 对不在任何内置列表的自定义包会落到通用 `MediaSessionController`（`p3.f2`），因此追加普通媒体应用无需额外 Hook 控制器。配置与选择列表实际存储在 `Settings.Secure` / `Settings.System`（`k2#x/k0/B/n0`）。

</details>

## 说明与限制

- 当前在 **5.2.0.6（5206）** 上完成实测；DexKit 动态解析已替代固定混淆符号，但其他版本（含 OriginOS 6 17.x）的特征字符串 / 调用链可能变化，尚未逐一实测（解析失败会安全降级，不会导致目标崩溃）
- 「仅使用自定义白名单」为实验性开关，会隐藏并可能覆盖目标原有选择列表，请谨慎使用；关闭后重新打开目标应用通常会重新补全已安装官方应用，必要时在编辑页重新调整
- 「忽略官方移除名单」仅在设备上的官方 remove 配置非空时有可见效果
- 应用选择器的「仅媒体应用」基于 `MediaBrowserService` 声明与名称 / 包名关键词启发式过滤，可在选择器内切换为「全部应用」
- 通知岛与锁屏白名单的 Hook 已按真实调用链实现，但未在锁屏 / 原子岛前台场景中做可视化验证
- 代码热重载实现保留（API 102），但模块内置 DexKit 原生库，LSPosed 2.2.3 会跳过常规热重载；API 101 或框架不允许原生库热重载时，更新模块代码需重启目标进程
- 本模块仅用于本地功能自定义，请遵守相关软件许可与所在地区法律法规

## 致谢

- [LuckyPray/DexKit](https://github.com/LuckyPray/DexKit) — 运行时 dex 解析与混淆类 / 方法检索
- [Pimeng/island_music_unlock](https://github.com/Pimeng/island_music_unlock) — 同类项目参考（全局放行、应用扫描与 Miuix / Material 3 主题设计）
- [libxposed/api](https://github.com/libxposed/api) & [libxposed/service](https://github.com/libxposed/service) — 现代 Xposed API 与热重载框架接口
- [compose-miuix-ui/miuix](https://github.com/compose-miuix-ui/miuix) — Miuix 组件库
- [LSPosed/LSPosed](https://github.com/LSPosed/LSPosed) — 测试框架

## 许可证

[GNU General Public License v3.0](LICENSE)

libxposed 依赖遵循其自身的 [Apache License 2.0](https://github.com/libxposed/api)；DexKit 遵循 [LGPL-3.0 / Apache-2.0](https://github.com/LuckyPray/DexKit)。
