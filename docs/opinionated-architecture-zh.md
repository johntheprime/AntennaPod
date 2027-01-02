# AntennaPod Opinionated Fork — 开发与架构说明

## 1. 项目目标与分支策略

AntennaPod 是一个开源 Android 播客管理应用，主体使用 Java 编写（Wear OS 伴生应用使用 Kotlin）。本项目是在上游基础上增加少量“opinionated”自定义功能的 fork，同时尽量保持改动隔离，方便持续同步上游 `develop`。

分支策略：

- `opinionated`：GitHub 默认分支、自定义功能集成分支、发布分支。
- `develop`：只用于镜像上游 `AntennaPod/AntennaPod` 的 `develop`，仅做 fast-forward，不提交自定义代码。
- 功能开发：从 `opinionated` 拉出独立功能分支，开发完成后合并回 `opinionated`。
- 同步上游：先将本地 `develop` fast-forward 到 `upstream/develop` 并推送镜像，再在 `opinionated` 上 `git merge --no-ff upstream/develop`。冲突立即解决，合并结果必须可编译。
- 减少合并冲突的原则：只改必要的上游文件，不重排/格式化上游代码，新功能尽量做成可选项，fork 专属文档放入新文件（如本文件、`FEATURE_FIXES.md`、`FINDINGS.md`）。`AGENTS.md` 和 `README.md` 是有意的 fork 定制修改。
- 持续演进的开发技能位于 `.agent/`，索引为 `.agent/README.md`；代码、架构、工作流或脚本变更时同步更新相关技能。

## 2. 模块结构

项目是多模块 Gradle Android 工程，按职责拆分，多数为纯 Java 库；fork 专属功能代码集中在根目录的 `:opinionated` Android 库模块中。

- **`:app`**：应用入口和集成层。
  - `PodcastApp` 初始化崩溃处理、RxJava 错误处理、EventBus、动态配色、`OpinionatedBootstrap`（在 `ClientConfigurator` 之前）、`ClientConfigurator` 和偏好升级。
  - `ClientConfigurator` 初始化数据库、偏好、下载服务、订阅刷新、自动下载、同步队列、HTTP 客户端、SSL、通知等单例，并把接口绑定到实现。
  - `MainActivity` 承载抽屉/底部导航、Fragment 页面和迷你播放器底部弹层；页面在 `ui/screen/*`，操作按钮在 `actionbutton`。
  - 产品风味：`free` 和 `play`；`play` 增加 Chromecast 与 Wear OS 依赖，`free` 使用空实现存根。
  - `common.gradle`/`playFlavor.gradle` 提供共享配置与风味；`-PopinionatedSuffix=true` 会把 `app_name` 覆盖为 `AntennaPod Opinionated`（release）和 `AntennaPod Opinionated Debug`（debug）。
- **`:opinionated`**：fork 功能包（Android 库，命名空间 `de.danoeh.antennapod.opinionated`）。包含 `OpinionatedBootstrap`、启动自动播放（`AutoPlayPreferences`、`AutoPlayVolumeRule`、`AutoPlayOnLaunchController`、`OpinionatedPlaybackPreferences`、`AutoPlayVolumeScheduleDialogFragment`）、小宇宙/喜马拉雅拦截器/生成器/搜索器及测试、更新说明（`WhatsNew` 与 `assets/opinionated-release-notes.json`），以及 GPL 界面/添加订阅辅助类（`OpinionatedUi`、`OpinionatedAboutFragment`、`OpinionatedBugReportFragment`、`AddFeedWebsiteAction`）。上游模块永不依赖它；`:app` 依赖它并只调用一次 bootstrap。
- **`:model`**：纯数据模型（`Feed`、`FeedItem`、`FeedMedia`、`Chapter`、`Playable`），不依赖 Android，不含业务逻辑。
- **`:event`**：GreenRobot EventBus 事件对象，用于跨组件通信（播放状态、下载进度、订阅刷新、睡眠定时等）。
- **`:net:common`**：共享 OkHttp 客户端（`AntennapodHttpClient`）、User-Agent/认证/代理拦截器、网络工具，以及供 fork 包使用的通用 `addInterceptor(Interceptor)` 扩展接口。
- **`:net:discovery`**：播客搜索/发现接口 `PodcastSearcher` 及实现（iTunes、fyyd、Podcast Index 等）和通用 `addSearchProvider(PodcastSearcher, float)` 扩展接口；注册表负责聚合搜索与 URL 解析。
- **`:net:download:service-interface` / `:net:download:service`**：下载与订阅刷新实现，通过接口解耦；使用 WorkManager 调度（`EpisodeDownloadWorker`、`FeedUpdateWorker`）；自动下载和清理算法在 `episode/autodownload`。
- **`:net:ssl`**：面向旧版 Android 的 Conscrypt/TLS 支持。
- **`:net:sync:*`**：同步抽象（`SyncProvider`、`SynchronizationQueue`）以及 gPodder/Nextcloud 后端；`SyncService` 负责把本地变更队列同步到后端。
- **`:parser:feed`**：SAX RSS/Atom 解析器，输出 `:model` 对象。
- **`:parser:media`**：媒体标签/章节解析（ID3、Vorbis 等）。
- **`:parser:transcript`**：SRT/VTT/JSON 字幕解析。
- **`:playback:base` / `:playback:cast` / `:playback:service`**：
  - UI 通过 `PlaybackController` 绑定 Media3 `MediaController` 到播放服务。
  - `Media3PlaybackService` 是基于 Media3 `MediaLibraryService` 和 ExoPlayer（可叠加 Cast 播放器）的核心服务，负责播放状态、队列切换、睡眠定时、通知/MediaSession、进度保存、播放历史、已播放状态同步。
  - `:playback:cast` 在 `play` 风味包装 Cast 播放器，`free` 提供存根。
  - `:playback:base` 提供 `MediaItemAdapter`、`PlaybackServiceInterface`、`PlayerStatus` 等共享类型，以及通用 `QueueContinuationRegistry` 扩展点。
  - `Media3PlaybackService` 仅在上游未找到下一队列项时询问 `QueueContinuationRegistry`，保留上游队列结束清理逻辑。
- **`:storage:database`**：主 SQLite 数据库（原生 SQLite，非 Room）。`PodDBAdapter` 管理表结构和数据库升级；`DBReader` 在调用线程读取（调用方不得阻塞主线程）；`DBWriter` 用单线程 Executor 串行写。表包括 `Feeds`、`FeedItems`、`FeedMedia`、`Queue`、`Favorites`、`SimpleChapters`、`DownloadLog`。
- **`:storage:preferences`**：SharedPreferences 封装（`UserPreferences`、`PlaybackPreferences`、`SleepTimerPreferences`、同步设置、使用统计等），保存设置而非订阅数据。
- **`:storage:importexport`**：OPML 与完整备份导入导出。
- **`:storage:database-maintenance-service`**：WorkManager 定期数据库维护/清理。
- **`:system`**：崩溃报告、包信息/线程/系统工具。
- **`:ui:*`**：UI 功能模块：
  - `ui:common` 基础 Activity/Fragment/View/主题工具；
  - `ui:i18n` 纯资源翻译模块（上游/共享文案；fork 专属文案位于 `:opinionated` 资源）；
  - `ui:preferences` 基于 `PreferenceFragmentCompat` 的设置界面；
  - `ui:episodes` 剧集列表通用 Adapter/ViewHolder；
  - 其余：`ui:discovery`、`ui:echo`、`ui:statistics`、`ui:widget`、`ui:chapters`、`ui:notifications`、`ui:transcript`、`ui:glide`、`ui:app-start-intent`。
- **`:app-wearos`**：独立 Wear OS 应用（Compose UI、数据层）；`:net:sync:wear-interface` 提供序列化器和 Wear 路径。

## 3. 运行时架构与数据流

1. **启动流程**
   - `PodcastApp.onCreate()` 设置崩溃/RxJava 处理器、EventBus 默认配置、Material 动态配色，先调用 `OpinionatedBootstrap.initialize(...)` 再调用 `ClientConfigurator.initialize()`，执行偏好升级。
   - `MainActivity` 渲染抽屉/底部导航并加载 Fragment；`SplashActivity` 处理启动/深链；`MainActivityStarter` 构造打开播放器或指定页面的 Intent。
   - 迷你播放器 `ExternalPlayerFragment` 作为 `MainActivity` 底部弹层存在，根据播放状态事件显示/隐藏。

2. **订阅与订阅源解析**
   - `AddFeedFragment` 支持 RSS URL、网站 URL、搜索和 OPML 导入。
   - `OnlineFeedViewActivity` 获取并规范化订阅源 URL（需要时调用 `PodcastSearcherRegistry` 的 URL 解析），用 `:parser:feed` 解析为 `Feed`/`FeedItem`。
   - `DBWriter` 写入订阅与剧集，EventBus 通知列表与 `MainActivity` 刷新。
   - 订阅刷新通过 `FeedUpdateManagerImpl`/`FeedUpdateWorker`，媒体下载通过 `EpisodeDownloadWorker`；下载文件保存在应用外部目录 `/storage/emulated/0/Android/data/<package>/files/media`，订阅源缓存位于 `.../files/cache`。

3. **播放流程**
   - UI 调用 `PlaybackController.bindToMedia3Service()` 获取 Media3 `MediaController`。
   - `Media3PlaybackService` 通过 `MediaItemAdapter` 按 ID 加载 `FeedMedia`，准备 ExoPlayer 并响应播放器事件。
   - 播放位置/进度通过 `PlaybackPreferences` 与 `DBWriter` 持久化；状态变化通过 EventBus 广播（`PlayerStatusEvent`、`PlaybackPositionEvent`、`PlaybackServiceEvent`、倍速/睡眠事件等）。
   - `PlayableUtils.updateDatabaseAfterPlayback(...)` 负责标记已播放、加入同步队列、移出队列、自动删除/收藏保留规则、写入播放历史。
   - 队列顺序存在 `Queue` 表，`DBReader.getNextInQueue(item)` 决定下一集；上游未找到下一集时，`Media3PlaybackService` 询问 `QueueContinuationRegistry`，由 pack 提供的实现根据 follow-queue 设置回绕到队列第一条剩余项，同时保留上游队列结束清理逻辑。

4. **后台任务与同步**
   - 下载、订阅刷新、维护均使用 WorkManager Worker，应用退出后仍可运行并遵守约束。
   - 本地变更写入 `SynchronizationQueue`，由 `SyncService` 发送到 gPodder/Nextcloud。
   - Wear OS 通过 DataLayer 消息通信，`WearListenerService`（play 风味）和共享序列化器处理。

5. **设置**
   - 设置界面通过 `UserPreferences` 等封装读写；应用级偏好与播放状态（当前播放媒体、上次播放、临时倍速/睡眠状态）分开保存在 `PlaybackPreferences`。

## 4. 开发规范与质量要求

- 上游 diff 最小化；避免顺手重构/重命名，不修复无关警告。
- Java 21 工具链；编译器启用 `-Xlint:all` 与 `-Werror`，新增警告可能导致编译失败。
- 禁止主线程访问数据库：`DBReader` 在调用线程执行，写操作统一走 `DBWriter`。
- 跨组件状态更新用 EventBus，持久化用 `DBWriter`，可延迟后台任务用 WorkManager，异步用 RxJava/Executor。
- 在某个领域开展工作前先阅读 `.agent/README.md` 和 `.agent/skills/` 下的相关技能；代码/工作流变更时保持技能及其演进日志同步。
- 新的 fork 功能逻辑放在 `:opinionated`；上游模块不得依赖它，只暴露少量通用扩展点。
- 上游/共享文案放在英文 `ui/i18n/src/main/res/values/strings.xml`，fork 专属文案放在 `opinionated/src/main/res/values/strings.xml` 并使用唯一 `opinionated_` 前缀；不要修改 `values-*` 翻译文件。
- Checkstyle/SpotBugs/Lint 已配置（`./gradlew checkstyle lint`）；CI 包含 wrapper 校验、静态分析、Play debug/release 与 free release 单元测试、模拟器测试。
- 风味/包名：debug 的 applicationId 加 `.debug` 后缀（`de.danoeh.antennapod.debug`）；启用 `-PopinionatedSuffix=true` 时 release 加 `.opinionated` 后缀（`de.danoeh.antennapod.opinionated`）并使用独立 provider authority，可与官方 `de.danoeh.antennapod` 同时安装；未启用该属性的 release 仍为 `de.danoeh.antennapod`。

## 5. Fork 自定义功能实现细节

### 5.1 启动自动播放

- **设置与存储（`:opinionated`）**：`AutoPlayPreferences` 读取默认 SharedPreferences 中已有的 `prefAutoPlayOnLaunch`（布尔，默认 `false`）和 `prefAutoPlayVolume`（百分比字符串，默认 `50`）键，保留用户原有设置。分时段规则以 JSON 数组保存在 `prefAutoPlayVolumeRules`，每项为 `{start, end, volume}`；`volume` 为 `0..100` 百分比或 `AutoPlayVolumeRule.SUPPRESS`（`-1`，“Do not play”）。规则支持任意区间、跨夜区间、起止相同表示全天、包含开始不包含结束；重叠时后匹配的规则优先，无匹配规则时回退到 `prefAutoPlayVolume`，未设置规则则保持原有行为。`PlaybackPreferencesFragment` 调用 `OpinionatedUi.addPlaybackPreferences(this)`，由 `OpinionatedPlaybackPreferences` 添加 “App start” 分类、开关、依赖的音量列表（显示 25%/50%/75%/100%，值 25/50/75/100）以及依赖自动播放开关的 “Time-based volume” 偏好项，后者汇总所有规则并通过 Fragment Result API 刷新，点击打开 `AutoPlayVolumeScheduleDialogFragment`。
- **时段编辑器（`AutoPlayVolumeScheduleDialogFragment`）**：列出规则，使用 Material 对话框新增时段（开始/结束时间选择器和音量），通过 `MaterialTimePicker` 修改开始/结束时间，通过 Material `Slider` 修改 `0..100` 任意整数音量或打开 “Do not play” 开关，并可删除时段。
- **启动/前后台判断（`AutoPlayOnLaunchController`）**：
  - `OpinionatedBootstrap.initialize(...)` 注册 `ProcessLifecycleOwner` 在进程退到后台时设置 `processStopped = true`，并一次性注册 `Application.ActivityLifecycleCallbacks` 区分真正前后台切换与应用内跳转/配置变化：启动非 Main/Splash Activity 会取消“从后台返回”标记；配置变化设置 `suppressForegroundAutoPlay`。
  - `MainActivity` 在 `onStart()` 末尾调用 `OpinionatedBootstrap.onMainActivityStarted(this)`，在 `restartActivity()` 中调用 `OpinionatedBootstrap.onMainActivityRestarting()`；pack 的 `AutoPlayOnLaunchController` 先解析当前匹配的时段规则，若规则为禁止播放则直接跳过，否则直接通过 Media3 `MediaController` 绑定 `Media3PlaybackService`（不再依赖 `PlaybackController` 重载），按匹配规则音量或默认 `prefAutoPlayVolume` 设置系统媒体音量（尊重固定音量），并依次尝试恢复 MediaController 当前媒体 → `PlaybackPreferences.getCurrentlyPlayingFeedMediaId()` → 在 IO 线程查询队列第一条作为兜底。
- **队列续播（`QueueContinuationRegistry`）**：`OpinionatedBootstrap` 注册 provider，仅在 follow-queue 开启且上游没有下一集时返回队列第一条。`Media3PlaybackService.startNextInQueue` 保留上游 `PlayableUtils.updateDatabaseAfterPlayback(...)` 清理逻辑，仅在上游未找到下一集时调用该扩展点；否则按上游行为停止服务并清空播放状态。
- **测试**：`AutoPlayPreferencesTest` 验证键、默认值与取值兼容性，规则持久化、时间匹配（跨夜、重叠、全天、禁止播放、畸形数据）及时间解析/格式化；`OpinionatedUiTest` 验证偏好分类/顺序与规则汇总、About/BugReport 的 fork 界面、主设置链接和添加订阅网站 URL 对话框。

### 5.2 小宇宙/喜马拉雅 URL 订阅

- **HTTP 拦截（`:opinionated` 通过 `:net:common` 扩展点）**：`OpinionatedBootstrap` 通过 `AntennapodHttpClient.addInterceptor(Interceptor)` 注册 `XiaoyuzhouFeedInterceptor` 与 `XimalayaFeedInterceptor`；上游 `net/common` 不含任何 fork 类名。
  - 小宇宙 feed URL（`https://www.xiaoyuzhoufm.com/podcast/<id>/feed.xml`）及单集 URL 会被拦截，带内部 `X-Internal-Fetch` 请求头抓取网页（避免递归拦截），由 `XiaoyuzhouFeedGenerator` 解析 `__NEXT_DATA__` JSON 合成 RSS。
  - 喜马拉雅专辑 feed URL 会被拦截，`XimalayaFeedGenerator` 结合移动端专辑 API 与单集 JSON 合成 RSS。
  - 单集分享链接会解析到所属播客的规范 feed，订阅单集链接等价于订阅整个播客。
- **发现与搜索（`:opinionated` 通过 `:net:discovery` 扩展点）**：`XiaoyuzhouPodcastSearcher` 将 iTunes 搜索结果/Apple 页面映射为小宇宙规范 feed，并用 `lookupUrl` 解析播客/单集页面 URL；`XimalayaPodcastSearcher` 解析喜马拉雅专辑/页面 URL；两者由 `OpinionatedBootstrap` 通过 `PodcastSearcherRegistry.addSearchProvider(PodcastSearcher, float)` 注册。
- **界面（`:app` 钩子 + `:opinionated` 实现）**：`AddFeedFragment` 调用 `OpinionatedUi.addFeedActions(this, viewBinding.searchPodcastIndexButton)`；pack 拥有“网站 URL”按钮布局、URL 对话框和 `opinionated_` 字符串。上游 `addfeed.xml` 与 `ui/i18n` 保持不变。
- **测试（`:opinionated`）**：`XiaoyuzhouFeedGeneratorTest`、`XimalayaFeedGeneratorTest`、`XiaoyuzhouPodcastSearcherTest`、`XimalayaPodcastSearcherTest`。

### 5.3 设备数据迁移脚本（`scripts/`）

- `transfer_debug_to_release.py`（新增，手动执行，需要 root）：
  - 要求两个包都已安装：源 `de.danoeh.antennapod.debug`，目标 `de.danoeh.antennapod.opinionated`。
  - 先强制停止两个应用，拉取 debug SQLite 主库（含 journal/wal/shm 恢复与完整性/版本校验）、偏好文件和文件统计。
  - 将数据库/偏好中所有 debug 包路径改写为 release 包路径（`/storage/emulated/0/Android/data/...`、`/data/user/0/...`、`/data/data/...`），并重命名默认偏好文件。
  - 在设备上通过 `cp -a` 复制 debug `files/`（媒体+缓存，当前手机约 11GB）到 release 并修正属主；推送改写后的数据库和偏好到 release；重启 release 应用。
  - **绝不删除/清空 debug 数据**（复制而非移动），并在本机 `~/AntennaPodTransferBackup/debug-to-release-<timestamp>/` 备份双方数据库与偏好；检查剩余空间；支持 `--dry-run`。
- `transfer_downloads_to_debug.py`：把 release 数据库中的已下载剧集合并到 debug 数据库，复制媒体/字幕/章节并改写路径，备份数据库，保留 debug 原有数据。
- `add_downloaded_episodes_to_queue.py`：把已下载但不在队列中的剧集按指定顺序追加到队列，备份数据库，支持 `--dry-run`。
- 三个脚本都通过 `su` 访问 `/data/data/<package>/databases`，因此需要设备 root。

### 5.4 构建、发布与无线 ADB 流水线

- `scripts/adb-wireless.sh`：通过 mDNS/缓存主机/动态端口扫描/局域网 `:5555` 扫描发现手机；支持配对、连接；命令包括：
  - `test`：`./gradlew --console=plain testPlayDebugUnitTest testDebugUnitTest`
  - `build-debug` / `build-release`
  - `install-debug` / `install-release`（构建+安装+启动，release 使用本地 keystore 属性）
  - `pipeline-debug` / `pipeline-release`（连接+测试+构建+安装+启动）
  - `logcat`、`crash`、`status`、`pair`、`connect`、`disconnect`、`enable-tcpip`
  - 缓存目录：`~/.cache/antennapod-adb`。
  - Debug APK：`app/build/outputs/apk/play/debug/app-play-debug.apk`；Release APK：`app/build/outputs/apk/play/release/app-play-release.apk`。
  - `ALLOW_UNINSTALL=1` 可在签名/版本冲突时先卸载冲突包（只丢 `de.danoeh.antennapod.opinionated` 数据，不影响官方 `de.danoeh.antennapod` 与 debug 数据）。
- Opinionated 版本号：`opinionated-version.txt` 保存我们自己的语义化版本（初始 `1.0.0`）。启用 `-PopinionatedSuffix=true` 时，versionName 为 `<我们的 semver>+upstream.<上游版本>`，例如 `1.0.1+upstream.3.13.0-beta4`。每次代码变更都需手动递增 patch 版本，并在 `opinionated/src/main/assets/opinionated-release-notes.json` 添加对应的非空条目；发布工作流只校验并按当前版本构建，不再自动递增版本号。
- `scripts/build-opinionated.sh` 委托给 `adb-wireless.sh pipeline-debug`。
- `scripts/build-opinionated-release.sh` 使用本地 keystore 构建 `:app:assembleRelease`。
- `scripts/generate-keystore.sh` 在缺失时生成 `release-keystore.jks`（幂等，`FORCE=1` 可覆盖重生成）；默认别名 `opinionated`，密码 `android`（仅本地开发方便，可用环境变量覆盖）。
- `scripts/sync-release-secrets.sh` 通过 `gh` 把 keystore base64、密码和别名写入 GitHub Secrets。
- `.github/workflows/release-opinionated.yml` 在推送到 `opinionated` 或手动触发时：读取并校验 `opinionated-version.txt`、把对应的更新说明 JSON 条目提取为 GitHub Release 说明、校验 secrets、解码 keystore、以 `-PopinionatedSuffix=true` 构建已签名 free/play release APK，并创建/更新包含 APK 与说明的 GitHub Release `opinionated-v<semver>`。
- Release 签名 Gradle 属性：`releaseStoreFile`、`releaseStorePassword`、`releaseKeyAlias`、`releaseKeyPassword`（见 `app/build.gradle` 的 `signingConfigs.releaseConfig`）。

### 5.5 更新说明（What's new）

- **单一数据源**：`opinionated/src/main/assets/opinionated-release-notes.json` 以精确 semver 字符串（如 `1.0.7`）为键，值为纯文本条目数组；应用内弹窗与 GitHub Release 工作流都读取该文件。
- **应用内（`:opinionated`）**：`WhatsNew` 读取包 `versionName`，去掉 `+upstream...` 后缀，加载该版本说明，并用 `MaterialAlertDialogBuilder` 每版本仅展示一次（SharedPreferences `opinionated_whats_new` 的 `last_seen_version` 键）；`OpinionatedBootstrap.onMainActivityStarted(Context)` 在主界面启动时调用 `WhatsNew.showIfNeeded(Context)`。
- **关于页入口**：`OpinionatedAboutFragment` 在 fork About 条目后插入 “What's new”，并将后续偏好顺序后移 2；点击显示当前版本说明或不可用提示。fork 专属字符串使用 `opinionated_` 前缀放在 `opinionated/src/main/res/values/strings.xml`。
- **发布要求**：`opinionated-version.txt` 中的每个版本都必须有匹配的非空 JSON 条目，否则发布工作流失败。

### 5.6 GPL 合规与衍生版界面

- AntennaPod 采用 GPL-3.0；本 fork 保留 `LICENSE`，并新增 `NOTICE` 记录修改说明与源码地址。
- `MainPreferencesFragment` 移除了上游针对非官方包名的哈希检查与警告；Project 分类保持显示，并把 about/report bug 页面创建以及文档/贡献链接覆盖（连同隐藏上游论坛链接）委托给 `OpinionatedUi`。
- `OpinionatedAboutFragment` 新增 “AntennaPod Opinionated (unofficial)” 条目链接到本 fork 仓库以及 What's new 入口；`OpinionatedBugReportFragment` 链接到本 fork 的 GitHub Issues，隐藏上游论坛按钮，并显示 fork 专属提示。fork 专属字符串位于 `opinionated/src/main/res/values/strings.xml`；上游 `AboutFragment`、`BugReportFragment`、`preferences_about.xml` 和 `ui/i18n` 保持不变。
- 发布 tag 与源码归档提供已发布 APK 对应的完整源码。

## 6. 架构/实现取舍说明

- **优先降低上游合并成本**：自定义代码集中在少量文件，新增文档独立成文件，上游 README/模块文档更新时不会冲突。
- **功能可选**：自动播放、网站 URL 订阅等由用户设置/操作触发，默认行为尽量与上游一致。
- **数据迁移安全**：设备脚本以读取/复制为主，本地备份，校验 SQLite 完整性和版本，显式重写包路径，空间不足或包缺失时立即失败；源 debug 数据永不删除。
- **发布密钥管理**：keystore 被 git 忽略，CI 通过 GitHub Secrets 接收 base64；本地默认值仅方便开发，正式使用应覆盖环境变量或生成自己的密钥。
- **服务解耦**：下载/同步/播放通过接口、EventBus、数据库和 Media3 Session 通信，避免模块直接耦合，便于维护 `free`/`play` 风味和 Wear OS 集成。

## 7. 开发技能

- `.agent/README.md` 汇总 `.agent/skills/` 下持续演进的技能，覆盖架构、fork 扩展点、fork 功能、构建/测试/设备、发布/版本、上游同步、代码风格和设备数据脚本。
- 代码、架构、工作流或脚本变更时应同步更新对应技能，并在索引的演进日志中记录重要更新。

---

英文版：[opinionated-architecture-en.md](opinionated-architecture-en.md)
