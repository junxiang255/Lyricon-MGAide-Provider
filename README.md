# 词慕 · 毛怪助手歌词（Lyricon Provider for MG Aide）

通过 LSPosed 将毛怪助手的歌词同步到[词慕（Lyricon）](https://github.com/tomakino/lyricon)，在状态栏显示逐字歌词和翻译。

**v1.1.2 已适配毛怪助手 9.0.000**，修复更新后状态栏不显示歌词的问题。

**[下载最新版 APK（v1.1.2）](https://github.com/junxiang255/Lyricon-MGAide-Provider/releases/download/v1.1.2/Lyricon-MGAide-Provider-1.1.2.apk)** · [安装与升级](#安装与升级) · [更新日志](#更新日志) · [全部版本](https://github.com/junxiang255/Lyricon-MGAide-Provider/releases)

## 安装与升级

**从 v1.1.1 升级：** 直接覆盖安装新版 APK，然后强制停止并重新打开毛怪助手，**无需重启手机**。

首次安装：

1. 安装 APK，在 LSPosed 中启用「词慕 · 毛怪助手歌词」，作用域勾选毛怪助手（`com.sennagi.mgaide`）。
2. 强制停止并重新打开毛怪助手。
3. 打开模块首页的「状态栏歌词」开关，在词慕中选择「毛怪助手」作为歌词来源。
4. 在毛怪助手中播放有歌词的歌曲，查看状态栏是否随进度显示歌词。

## 更新日志

### [v1.1.2](https://github.com/junxiang255/Lyricon-MGAide-Provider/releases/tag/v1.1.2) · 2026-12-27

- 适配毛怪助手 9.0.000 的播放和歌词数据结构，恢复歌曲信息、逐行歌词和逐字时间轴的读取。
- 根据字段和返回类型识别播放对象，不再依赖固定类名，同时保留旧版读取方式。
- 词慕连接就绪后补发当前歌曲、歌词和播放进度，避免首次连接时漏掉歌词。

已在 Android 16、毛怪助手 9.0.000、词慕 1.0.20 上实测，确认状态栏歌词显示正常，播放、暂停和切歌均能同步。

### [v1.1.1](https://github.com/junxiang255/Lyricon-MGAide-Provider/releases/tag/v1.1.1) · 2026-10-30

- 关于页新增本仓库入口，其他项目仅展示 3 个非 fork 仓库。
- 修复信息行标题与内容重叠的问题。

### [v1.1.0](https://github.com/junxiang255/Lyricon-MGAide-Provider/releases/tag/v1.1.0) · 2026-10-30

- 支持逐句歌词、逐字歌词和翻译，状态栏歌词随播放进度滚动。

## 项目信息

- 作者：**junxiang255**（<https://github.com/junxiang255>）
- 参考实现：<https://github.com/tomakino/LyricProvider>
- 词慕开发文档：<https://tomakino.github.io/lyricon/zh-cn/developer/provider/>
- Provider 库：`io.github.proify.lyricon:provider:0.1.70`

## 功能

| 能力 | 状态 |
|:--|:--|
| 把毛怪助手当前播放的歌曲（歌名/歌手/时长）推给词慕 | ✅ |
| 逐句 + **逐字（KTV）** 歌词推送，含翻译行（`subText` → `secondary`） | ✅ |
| 状态栏歌词随播放进度滚动 | ✅ |
| 模块首页「状态栏歌词」开关（Miuix 风格 UI） | ✅ |
| 开关即时生效（无需重启毛怪助手），关闭后清空词慕歌词 | ✅ |

> 不向毛怪助手界面注入任何悬浮窗或界面元素，所有开关都在本模块 App 内。

## 界面

- `首页`：大标题、`歌词`（状态栏歌词开关）、`使用说明`、`状态`（作用域 / 版本 / 歌词来源）
- `关于`：头像 + 名字 + 简介卡片（点击打开 GitHub）、`我的 GitHub 项目`（实时数据，含 fork 标记 / 语言 / star）、`链接`
- 图标：使用作者提供的立绘头像（自适应图标 + 各密度 mipmap）

截图：[首页](screenshot-home.png) · [关于](screenshot-about.png)

## 原理

### 1. 数据来源：按结构定位播放对象

从 9.0.000 起，原来的完整类名已不存在。模块在 Application.onCreate 后检查无参方法的返回类型，
找到包含 `playback$delegate` 的 ViewModel，再从其返回类型中找到具有下表字段的播放类。
只检查类型、监听构造，不主动调用宿主初始化方法。旧版仍回退到 `Constants.VM_CLASS`。

每 200 ms 读取一次 StateFlow：

| 字段 | 内容 |
|:--|:--|
| `currentSong` | 读取 `title` / `artist` / `duration`，缺失时使用旧版 getter |
| `progress` | 播放进度（毫秒） |
| `isPlaying` | 播放状态 |
| `lyrics.lyricsLines` | 旧版直接取 `lyricsLines`。每行含 `time`（毫秒）、`mainText`、`subText` 和 `words`（`startTime` / `endTime` / `text`） |
| `duration` | 时长（毫秒，作为兜底） |

### 2. 推送：Lyricon Provider Bridge

```kotlin
LyriconFactory.createProvider(
    context = app,
    providerPackageName = "io.github.proify.lyricon.mgaprovider",
    playerPackageName = "com.sennagi.mgaide",
).apply { register() }
```

- 歌曲/歌词变化 → `player.setSong(Song(id, name, artist, duration, lyrics = List<RichLyricLine>(...)))`
- 播放状态变化 → `player.setPlaybackState(playing)`
- 进度变化 → `player.setPosition(position)`
- 关闭开关 → `player.setSong(null)`

`RichLyricLine.words` 即逐字时间轴，词慕渲染为 KTV 进度。

### 3. 开关：跨进程配置桥（ContentProvider）

hook 在毛怪助手进程，开关 UI 在模块进程：

- 模块侧写入 `filesDir/config.properties`（`statusbar_lyrics=true/false`）
  —— 用文件而非 SharedPreferences：部分 ROM 的隔离存储会让 prefs 不落地
- `ConfigProvider`（`io.github.proify.lyricon.mgaprovider.config`，exported）用 `call("export")` 返回开关值
- hook 侧 `MgPrefs.isEnabled()` 用 `ContentResolver.call` 读取，800 ms 缓存

### 4. GitHub 项目列表：每天一次

- `LaunchedEffect` 进入关于页时判断 `shouldRefresh()`：距上次拉取 > 24h 或无缓存才请求
- 请求 `api.github.com/users/junxiang255/repos?sort=updated&per_page=30`
- 成功后写 `filesDir/github_repos.json` 与 `filesDir/github_repos.fetched_at`
- 其余时间直接用缓存，无网络请求；失败时回退缓存

## 目录结构

```
mg-aide-provider/
├── settings.gradle.kts
├── build.gradle.kts              # AGP 8.13 / Kotlin 2.3.21 / compose 插件
├── gradle.properties
├── local.properties              # sdk.dir
└── app/
    ├── libs/xposed-api-82.jar    # compileOnly
    └── src/main/
        ├── assets/xposed_init    # io.github.proify.lyricon.mgaprovider.HookEntry
        ├── AndroidManifest.xml   # lyricon_module / xposedmodule / scope / ConfigProvider / INTERNET
        ├── res/mipmap-*/         # 作者头像图标（含 adaptive icon）
        ├── res/drawable-nodpi/avatar.jpg
        └── java/io/github/proify/lyricon/mgaprovider/
            ├── Constants.kt        # 包名、轮询间隔、作者信息
            ├── HookEntry.kt        # IXposedHookLoadPackage 入口
            ├── MgRuntime.kt        # 装配：hook VM、轮询、推送
            ├── MusicState.kt       # 反射读取播放状态 + LRC 行映射
            ├── ProviderBridge.kt   # 词慕 provider 创建/注册/推送/清空
            ├── MgPrefs.kt          # hook 侧读开关（ContentResolver）
            ├── ModulePrefs.kt      # 模块侧读写开关（filesDir/config.properties）
            ├── ConfigProvider.kt   # 跨进程配置出口
            ├── MLog.kt
            └── ui/
                ├── MainActivity.kt # ComponentActivity + Compose
                ├── Theme.kt        # Miuix 风格配色
                ├── Components.kt   # SectionTitle / GroupCard / SwitchRow / 底部导航
                ├── HomeScreen.kt   # 首页
                ├── AboutScreen.kt  # 关于（GitHub 数据 + 缓存）
                └── GithubRepository.kt
```

## 构建

环境：JDK 17+（实测 JDK 24）、Android SDK（platform 36）、Gradle 8.13、Compose BOM 2025.06.01。

```powershell
# AGP 不接受非 ASCII 工程路径，构建目录放纯英文路径
$env:JAVA_HOME="E:\JDK24"
gradle assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

## 旧版验证日志（PME110 / ColorOS, LSPosed 2.1.0）

```
[MGLyricProvider] runtime started, enabled=true
[MGLyricProvider] MusicViewModel captured
[MGLyricProvider] Lyricon provider created & register() sent
[LyricViewController] onSongChanged: Song(name=NIGHT DANCER, artist=Hanser, duration=210337,
    lyrics=[RichLyricLine(begin=1010, text=どうでもいいような夜だけど,
    secondary=虽是怎样都好的夜晚, words=[LyricWord...])])
[MGLyricProvider/Config] write statusbar_lyrics=false -> .../files/config.properties exists=true
[LyricViewController] onSongChanged: null                        # 关闭即清空
[MGLyricProvider/Github] cached 10 repos                         # 首次拉取并缓存
（再次进入关于页无任何请求日志 → 24h 内走缓存）
```

## 兼容性 / 已知限制

- 9.0.000 适配依赖字段名与返回类型结构；若后续版本继续重构，请检查 `MgRuntime.findPlayback` 和 `MusicState`。
- 只在主进程（`com.sennagi.mgaide`）生效；播放服务与主进程同进程，后台播放时仍持续推送。
- GitHub 列表最多 30 个仓库（API `per_page=30`），fork 会带 `fork` 标记。
- 开关默认开启；如需默认关闭改 `ModulePrefs.isEnabled()` 的默认返回值。

## License

Apache-2.0（与 Lyricon / LyricProvider 一致）。
