# 原子随身听白名单（AtomicWhitelist）

面向 **原子随身听 5.2.0.6**（`com.vivo.musicwidgetmix`，versionCode `5206`）的 **libxposed API 102** 模块。
核心功能是让用户自由追加、排除和接管「原子随身听」的应用白名单，无需修改目标 APK。

- 模块包名：`io.github.atomicwhitelist`
- 模块入口：`io.github.atomicwhitelist.XposedEntry`（`META-INF/xposed/java_init.list`）
- 作用域：`com.vivo.musicwidgetmix`（`staticScope=true`）
- 已构建 APK 见 GitHub Releases（或自行构建，产物在 `dist/`）
- 已在 Vivo 设备（Android 15） + LSPosed 2.2.3（API 102）上实测

---

## 一、逆向结论（5.2.0.6）

目标 APK 只有一个 `classes.dex`，白名单相关逻辑集中在以下经过混淆的类/方法中（以下为 dex 中的真实名字）：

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
| `com.vivo.musicwidgetmix.utils.MusicListUtils#g()List` | 官方移除名单 | 来自 `/data/bbkcore/NanoMusicPlayer_remove_app_lists_2.0.xml` |
| `...MusicListUtils#e(Context)List` | 编辑页「已添加音源」 | 键 `musicwidget_list_pkg_type_key` |
| `...MusicListUtils#h(Context)List` | 编辑页「其他音源」 | 键 `musicwidget_list_pkg_other_type_key` |
| `...MusicListUtils#f(Context)List` | 编辑页「更多支持应用」 | 内置 8 个推荐应用减去已安装和 remove list |
| `t3.v#d()/b()/c()List` | `WhitelistManager` 内置主 / 合作 / 通知岛列表 | 远程配置缺失时的硬编码回退；`c()` 专用于原子岛通知 |
| `t3.a#r(Context)V` | 通知岛管理器初始化 | 用于捕获 Context，辅助无参 Hook 读取配置 |

补充：编辑页路由 `p3.j2#a(...)` 对不在任何内置列表的自定义包会落到通用 `MediaSessionController`（`p3.f2`），因此追加普通媒体应用无需额外 Hook 控制器。配置与选择列表实际存储在 `Settings.Secure` / `Settings.System`（`k2#x/k0/B/n0`）。

---

## 二、功能

1. **追加白名单**
   - 选择已安装应用（带搜索、图标、包名）或手动输入包名。
   - 追加的应用会出现在原子随身听编辑页的「其他音源」中，点击 `+` 即可添加到「已添加音源」。
2. **生效范围独立开关**
   - 主白名单：播放识别、控制中心、媒体会话、常驻保活（`d.P` / `d.Q` / `t3.v.d` 等）。
   - 合作列表：让应用出现在编辑页的「其他」中并可被选择（`d.M` / `d.p/o/t/u/I` / `MusicListUtils.e/h` / `t3.v.b`）。
   - 锁屏白名单（`d.S` / `d.A/z/C`）。
   - 通知岛白名单（`t3.v.c`）。
3. **白名单排除**
   - 被排除的应用会从所有白名单列表和布尔判断中剔除，优先级高于官方名单与自定义追加。
4. **忽略官方移除名单**
   - 让 `MusicListUtils.g()` 返回空列表，适用于设备存在 `NanoMusicPlayer_remove_app_lists_2.0.xml` 时恢复被官方移除的应用（如 QQ 音乐）。
5. **仅使用自定义白名单（实验性）**
   - 清空官方默认、合作、锁屏、通知岛和推荐列表，只保留用户追加的应用。
   - 注意：开启后编辑页保存会覆盖目标原有的选择列表；关闭后重新打开目标应用通常会重新补全已安装官方应用，必要时在编辑页重新调整。
6. **实时同步**
   - 配置保存后立即写入目标进程可读的 libxposed **Remote Preferences**，已运行的目标进程实时更新，无需重启。
   - 同时保留只读 `ContentProvider` 作为回退通道。

---

## 三、配置同步设计

```
模块 App（设置界面）
  ├─ SharedPreferences（本地持久化）
  ├─ XposedService.getRemotePreferences("config").putString("json", ...)  ← 主通道（实时）
  └─ ConfigProvider（content://io.github.atomicwhitelist.provider/config） ← 回退通道

目标进程（com.vivo.musicwidgetmix）
  └─ XposedEntry.config()
       ├─ getRemotePreferences("config").getString("json", null)  ← 实时、无需目标 App 进程常驻
       └─ ConfigStore.get(ctx) 查询 Provider（500ms 缓存，失败则放行原逻辑）
```

- Remote preferences 在目标进程通过 `XposedModule#getRemotePreferences` 获取；框架通过回调推送更新。
- 模块 App 启动时由 `WhitelistApp` 注册 `XposedServiceHelper` 并在服务绑定后把本地配置推送到远端。
- 若框架不支持 Remote Preferences，或模块服务尚未绑定，则回退到 `ConfigProvider`。
- 任何 Hook 都设置了 `ExceptionMode.PROTECTIVE`，且内部逻辑出错时保持原有返回，不会导致目标崩溃。

---

## 四、界面与使用

1. 安装 `dist/AtomicWhitelist-1.0.apk`。
2. 在 LSPosed（需支持 libxposed API 101/102，实测 2.2.3）中启用模块，作用域勾选「原子随身听」。
3. 打开「原子随身听白名单」：
   - 首次进入会弹出 Vivo 系统的「读取已安装应用列表」授权，请选择**允许**（用于应用选择器）。
   - 在「白名单追加」中点击「选择已安装应用」或「手动输入包名」。
   - 按需调整「生效范围」与「高级规则」。
   - 在「白名单排除」中添加要彻底屏蔽的应用。
4. 强行停止并重新打开原子随身听，进入应用管理/编辑页，追加的应用会出现在「其他音源」，点击 `+` 添加即可。
5. 可在模块内直接点击「打开编辑页 ›」跳转目标页面。

已验证的端到端场景：
- 追加 `com.salt.music`：编辑页「其他音源」出现 Salt Player，点击 `+` 后保存并持久化到「已添加音源」。
- 追加 `moe.ouom.neriplayer` 并排除 `com.ximalaya.ting.android`：前者出现在「其他音源」，后者不出现。
- 开启「仅使用自定义白名单」：编辑页只保留自定义应用，官方合作/推荐列表为空；关闭后恢复。

---

## 五、构建

项目不依赖 Gradle/AndroidX，仅使用 Android SDK 命令行工具手动构建：

```bash
cd AtomicWhitelist
ANDROID_JAR=$HOME/android.jar ./build.sh
```

依赖：
- `libs/api-102.0.0.jar`（compileOnly，libxposed API）
- `libs/service-102.0.0.jar`、`libs/interface-102.0.0.jar`（implementation，用于框架服务通信与 Remote Preferences）
- 工具：`aapt2`、`javac`、`d8`、`zipalign`、`apksigner`、`zip`、`keytool`
- 签名：`keystore/atomicwhitelist.jks`（口令 `android`，仅用于测试/侧载；正式分发请替换为自己的签名）

构建脚本会生成 `dist/AtomicWhitelist-1.0.apk` 并执行 `apksigner verify`。

---

## 六、目录结构

```
AtomicWhitelist/
├── AndroidManifest.xml
├── build.sh
├── README.md
├── dist/AtomicWhitelist-1.0.apk
├── keystore/atomicwhitelist.jks
├── libs/  (api / service / interface jars)
├── resources/META-INF/xposed/{java_init.list,module.prop,scope.list}
├── res/{values,drawable}
└── src/io/github/atomicwhitelist/
    ├── XposedEntry.java        # libxposed 入口与全部 Hook
    ├── Config.java             # 配置模型 / JSON / 校验
    ├── ConfigStore.java        # 本地存储 / Remote 回退读取
    ├── WhitelistApp.java       # Application，绑定 XposedService 并推送 Remote Prefs
    ├── ConfigProvider.java     # 只读回退 Provider
    ├── MainActivity.java       # 设置界面
    ├── AppPickerActivity.java  # 应用选择器
    └── Ui.java                 # 纯代码 UI 工具
```

## 七、说明与限制

- 本模块针对 **5.2.0.6（5206）** 的混淆名编写；目标应用升级后类/方法名可能变化，需要重新分析并更新 `XposedEntry`。
- 「仅使用自定义白名单」为实验性开关，会隐藏并可能覆盖目标原有选择列表，请谨慎使用。
- 「忽略官方移除名单」仅在设备上的官方 remove 配置非空时有可见效果；本机测试环境中该配置文件为 0 字节，因此无法通过 UI 观察到差异，但 Hook 逻辑已覆盖 `MusicListUtils.g()`。
- 通知岛与锁屏白名单的 Hook 已按真实调用链实现，但未在锁屏/原子岛前台场景中做可视化验证。
- 模块仅用于本地功能自定义，请遵守相关软件许可与所在地区法律法规。

---

## 八、许可证

本项目以 [GNU General Public License v3.0](LICENSE) 开源。libxposed 依赖（`libs/` 下的 jar，构建时从 Maven Central 获取）遵循其自身的 Apache License 2.0。
