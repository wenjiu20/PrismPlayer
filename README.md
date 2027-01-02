<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" alt="PrismPlayer" width="108" />

# 棱镜 · PrismPlayer

**原生 Android 液态玻璃视频播放器 · 手机 / 平板双端适配 · Emby / Jellyfin · Media3 + libmpv 双内核**

[![License: GPL-3.0-or-later](https://img.shields.io/badge/License-GPL--3.0--or--later-3b82f6.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20%7C%20API%2026%2B-3ddc84.svg?logo=android&logoColor=white)](app/build.gradle.kts)
[![ABI](https://img.shields.io/badge/ABI-arm64--v8a-7c5cff.svg)](app/build.gradle.kts)
[![Kotlin · Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-a855f7.svg?logo=kotlin&logoColor=white)](app/build.gradle.kts)
[![Android checks](https://github.com/wenjiu20/PrismPlayer/actions/workflows/android.yml/badge.svg)](https://github.com/wenjiu20/PrismPlayer/actions/workflows/android.yml)
[![Release](https://img.shields.io/github/v/release/wenjiu20/PrismPlayer?include_prereleases&color=38d9f5)](https://github.com/wenjiu20/PrismPlayer/releases)

[界面预览](#-界面预览) · [核心特性](#-核心特性) · [双内核对比](#-media3--libmpv-双内核) · [架构概览](#-架构概览) · [下载安装](#-下载与安装) · [源码构建](#-源码构建) · [开源致谢](#-开源致谢)

</div>

---

**PrismPlayer（棱镜）** 是一款使用 **Kotlin + Jetpack Compose** 打造的原生 Android 视频播放器，专注于 **Emby / Jellyfin 多服务器媒体库管理**、**手机 / 平板双端自适应**、**Liquid Glass 液态玻璃美学** 与 **Media3 + libmpv 双内核画质体验**。除了流畅的播放与硬解能力，还完整打通了多设备会话隔离、三套原创矢量徽章与原创矢量评分图标、分层静默同步、磁盘预读起播优化、弹幕、字幕、蓝光 ISO 直放、追剧日历、观影统计、离线缓存与本地视频打开等日常观影场景。

> 应用本身**不附带任何媒体资源、账号信息或在线服务密钥**。

---

## 📱 界面预览

<p align="center">
  <img src="docs/screenshots/02-player-engine.jpg" alt="Media3 + libmpv 双内核播放与切核面板" width="100%" />
  <br />
  <sub><b>Media3 + libmpv 双内核播放</b> · 顶部规格胶囊 · 实时解码信息 · 液态玻璃一键切核面板</sub>
</p>

<table align="center">
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/01-home.jpg" alt="首页高清轮播与液态玻璃底栏" width="260" /><br />
      <sub><b>首页轮播与动态氛围</b><br />高清大图 · 多源聚合评分 · 液态玻璃底栏</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/03-servers.jpg" alt="多服务器媒体库管理" width="260" /><br />
      <sub><b>多服务器管理</b><br />Emby / Jellyfin 切换 · 线路延迟 · 数量统计</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/04-continue-watching.jpg" alt="跨服继续观看" width="260" /><br />
      <sub><b>继续观看</b><br />按服务器分组 · 进度与剩余时长一目了然</sub>
    </td>
  </tr>
</table>

<table align="center">
  <tr>
    <td align="center" width="50%">
      <img src="docs/screenshots/05-calendar.jpg" alt="追剧日历与更新排期" width="260" /><br />
      <sub><b>追剧日历</b><br />月/周视图切换 · 订阅筛选 · 开播提醒</sub>
    </td>
    <td align="center" width="50%">
      <img src="docs/screenshots/06-stats.jpg" alt="观影统计与时段分布" width="260" /><br />
      <sub><b>观影统计</b><br />累计时长 · 连续天数 · 偏好与时段分布</sub>
    </td>
  </tr>
</table>

> <sub>说明：以上截图来自作者个人测试环境（早期版本）。公开仓库与 GitHub Actions 构建包默认内置 **100% 原创矢量评分图标** 与 **三套原创矢量徽章（「流光色阶（默认）」「无界字标」「线性图徽」，覆盖 64 项影音规格）**，不含第三方品牌商标图。如需社区图片徽章，可在「设置 → 徽章」中自行导入 JSON / `.zip` 或 URL 徽章包。</sub>

---

## ✨ 核心特性

### 1. 液态玻璃美学、流畅动效与性能调优
- **Liquid Glass 实时折射磨砂**：基于 `kyant0/backdrop` 打造半透明浮动底栏、胶囊控件、切核面板与弹窗。
- **海报氛围动态取色与自适应标题（`PosterAmbient`）**：自动提取当前海报主色并平滑融入背景与详情页头图，首页进入详情页直接继承已调色调色板；无艺术字 Logo 时按剧照明暗自动切换黑白标题字色与投影。
- **一镜到底飞行转场（`ContainerTransform` + `HeroCaptions`）**：重构展开/收回曲线与评分像素对齐消除重影，详情页下滚半屏内返回依旧支持原路丝滑飞回，滚离顶部后切换为从下向上羽化上移淡出；退出播放截帧保留最后画面并叠画控制层，告别黑色空洞。
- **高清全屏轮播 & 静默换批**：支持竖屏/宽屏高清海报加载、图片完整性校验与多源评分渐进预取，放大艺术字并减少多余白雾，停留满 **10 分钟自动静默切换下一批**。
- **深度性能调优与回弹控制**：背景模糊升级为半分辨率渲染，关闭液态玻璃或底栏折叠时暂停离屏录制，限制大图解码尺寸并支持切页取消预取、海报卡片点击时惰性计算边界、Logo 亮暗异步检测与毛玻璃截帧减负；新增可随配置备份导出/导入的「**列表边缘回弹**」开关。

### 2. 平板模式与大屏自适应
- **宽屏自适应布局（`PrismAdaptive`）**：支持平板模式下横竖屏自由切换、左侧悬浮导航栏、宽屏多列媒体库、双栏设置页、宽屏分栏追剧日历与更沉浸的平板详情页（按钮排序与手机端一致）。
- **双端统一横向选集与网格浏览**：平板全屏选集页升级为多列网格布局；手机与平板播放器内选集统一为单行横向 **16:9 剧照长条**（保留当前集蓝边高亮与「正在播放」角标）；进入详情页或切换季时自动将当前观看剧集居中显示。

### 3. 100% 原创矢量视觉体系（三套内置徽章 + 评分图标）
- **流光色阶（默认，`SpectrumBadge`）**：全彩缎面画质色阶微章，分级图标清晰醒目。
- **无界字标（`BorderlessTypeBadge`）**：零外框影院级单行严格对齐纯排版字标，随深浅主题自适应。
- **线性图徽（`MonoSpecs`）**：极简线性图标 + 单色排版，全套无底框，覆盖 **64 项影音规格**（含新版 SDR 图标与艺术分辨率字标）。
- **100% 原创纯矢量评分图标（`OriginalRatingIcons`）**：全套采用 Jetpack Compose `Canvas` 绘制，任意 DPI 锐利清晰、零第三方商标位图；同时支持在「设置 → 徽章」导入社区 JSON、本地 `.zip` 或远程 URL 自定义徽章包。

### 4. Media3 + libmpv 双内核与画质增强
- **智能双核调度与防误切核**：`DualEngineController` 支持**自动决策**、**锁定 ExoPlayer (Media3)**、**锁定 MPV (libmpv)** 三档策略；自动模式优先 ExoPlayer 零拷贝硬解，结合持续掉帧检测降低误切核，无法播放或持续掉帧时切至 MPV 续播，原盘直通自动使用 MPV，观影途中支持热切换并延续进度。
- **ExoPlayer ASS 字幕双模式**：新增 **Canvas（默认）/ OpenGL** 渲染切换与屏幕物理像素上限控制，兼顾特效字幕兼容与高分屏性能。
- **多段真实磁盘预读 & 极速起播（`PlaybackDiskCache`）**：起播阶段采用轻量预读并异步初始化/预热缓存，待首帧出画与内存缓冲就绪后再启动后台持续预读，消除与起播抢带宽及锁竞争；支持仅 Wi-Fi 预读与缓存上限控制。
- **杜比视界 & HDR 兼容策略**：支持 **Dolby Vision P5 / P8 RPU 解析**（`DolbyVisionRpuParser` / `DvP5RpuSurface`）及「**优先 HDR10**」兼容基础层策略（P5 保留杜比处理，P8 实际传递特性以片源为准）。
- **Anime4K 实时超分与着色器**：内置 10 组 Anime4K GLSL 着色器与水平镜像着色器，搭配 `libmpv` 实现动漫及低分辨率片源实时增强。
- **蓝光 ISO 免解压直播 & 实时诊断 HUD**：通过 `UdfIsoParser`、`IsoMagicProbe` 与 `LocalIsoHttpProxy` 直放蓝光原盘 ISO；`DiagnosticsHud` 实时展示当前内核、帧率、码率、编码、分辨率、硬件解码状态与轨道信息。

### 5. 多服务器管理、弹幕字幕与全链路观影体验
- **多源媒体库 & 多设备会话隔离（`ServerSessions`）**：支持 **Emby / Jellyfin**（及可选飞牛影视客户端），按安装、服务器配置与用户名区分身份，修复多设备登录冲突，飞牛图片按账号隔离，401 失效后保留配置支持点击重新验证。
- **分层静默同步与并发刷新**：支持冷启动与 **30 分钟分层静默同步**，修复新增/删除媒体库及合集同步问题；首页下拉刷新全并发拉取并优先渲染首屏，搭配实时测速、连接失败状态识别与备用线路自动切换。
- **多源聚合评分**：集成 **TMDB、豆瓣、IMDb / MDBList**；豆瓣默认走**免 Cookie 移动端公共接口**并具备限流保护、Cookie 容错与回退（减少误缓存）；MDBList 支持密钥测试、IMDb/TMDB 回退与超时后台刷新。
- **多源弹幕引擎**：优化搜索排序（优先匹配当前集数与番剧标题，改善剧场版/特别篇排序并修复旧缓存集数错配），放宽慢速源超时并提升番剧/剧集解析上限，内置**简繁自动转换**与**屏蔽词编辑器**。
- **字幕、跳过与离线能力**：支持在线字幕搜索、剧集首选音轨/字幕记忆（`SeriesTrackPrefs`）、片头/片尾跳过、Trickplay 进度预览缩略图、离线下载与 **STRM 302 断点续传**（HTTP `Range` 206 + 跨域重定向自动剥离 `Authorization` 头）。
- **日常观影闭环**：追剧日历自动剔除旧电影与已完结旧剧、支持开播提醒；观影统计覆盖累计时长、连续天数、每日趋势、偏好与时段分布；绑定系统 `MediaSession` 媒体控制并支持 `ACTION_VIEW` 打开本地视频。

---

## ⚖️ Media3 + libmpv 双内核

| 能力维度 | Media3 (ExoPlayer) | libmpv |
| :--- | :--- | :--- |
| **定位优势** | 智能双核默认首选：移动端低功耗硬解、极速起播 | 全封装格式兼容、画质增强、蓝光原盘直通与深度定制 |
| **解码扩展** | Jellyfin `media3-ffmpeg-decoder` | 原生 FFmpeg / libmpv 解码管线 |
| **字幕渲染** | `ass-media` 特效字幕（**Canvas / OpenGL 双模式** + 像素上限） | 完整 `libass` 复杂特效渲染 |
| **画质增强** | 系统 HDR / 杜比硬解路径 + DV RPU | **Anime4K GLSL 实时超分**、水平镜像、色调映射 |
| **预读与缓存** | 异步初始化 + 首帧就绪后多段磁盘预读 | 起播轻量预读，首帧就绪后放开持续预读 |
| **切换策略** | 无法播放或持续掉帧自动切至 MPV 续播，支持手动热切 | 支持经 `DualEngineController` 与 `Media3` 无缝热切换 |

<details>
<summary><b>展开查看内置 GLSL 着色器清单（共 11 个）</b></summary>

- `Anime4K_AutoDownscalePre_x2.glsl`
- `Anime4K_AutoDownscalePre_x4.glsl`
- `Anime4K_Clamp_Highlights.glsl`
- `Anime4K_Restore_CNN_M.glsl`
- `Anime4K_Restore_CNN_S.glsl`
- `Anime4K_Restore_CNN_Soft_M.glsl`
- `Anime4K_Restore_CNN_VL.glsl`
- `Anime4K_Upscale_CNN_x2_M.glsl`
- `Anime4K_Upscale_CNN_x2_S.glsl`
- `Anime4K_Upscale_Denoise_CNN_x2_M.glsl`
- `Prism_HFlip.glsl`（水平镜像）

> 着色器保留原始开源文件头与许可声明（参见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)）。

</details>

---

## 🏗️ 架构概览

```mermaid
flowchart LR
    subgraph Sources["媒体与元数据层"]
        S1["Emby / Jellyfin\n(可选飞牛影视)"]
        S2["本地视频 / 蓝光 ISO\n(ACTION_VIEW · UDF)"]
        S3["TMDB · 豆瓣 · MDBList\n在线字幕 · 弹幕源"]
    end

    subgraph Core["核心服务层"]
        C1["ServerVault + ServerSessions\n(Keystore 加密 · 多设备隔离)"]
        C2["RatingProvider\n& 分层静默同步"]
        C3["PrismDownloadManager\n(Range 206 · STRM 302)"]
        C4["追剧日历 · 观影统计\n& 备份迁移"]
    end

    subgraph Engine["双内核播放层"]
        E0["DualEngineController\n(智能路由 · 防误切核热切)"]
        E1["Media3 / ExoPlayer\n(FFmpeg + ass-media 双模式)"]
        E2["libmpv\n(Anime4K + DV RPU)"]
        E3["PlaybackDiskCache\n(极速起播 · 多段磁盘预读)"]
    end

    subgraph UI["表现层"]
        U1["PrismAdaptive 手机/平板\n+ Liquid Glass 折射磨砂"]
        U2["PosterAmbient 动态取色\n+ ContainerTransform 转场"]
        U3["三套原创矢量徽章\n+ 原创矢量评分图标"]
        U4["DanmakuOverlay\n+ DiagnosticsHud"]
    end

    S1 --> C1
    S2 --> E0
    S3 --> C2
    S1 --> C3
    S3 --> C4
    C1 --> E0
    C2 --> UI
    C3 --> E0
    C4 --> UI
    E0 --> E1
    E0 --> E2
    E3 --> E1
    E3 --> E2
    E1 --> UI
    E2 --> UI
```

---

## 📦 下载与安装

- **首次使用**：默认浅色冰雾。未添加服务器时，首页提供四幅离线示例插画，可以直接添加媒体服务器或选择本地视频。示例不包含可播放的影片。
- **版本更新**：启动后通过 GitHub 公共 API 检查最新稳定版，弹窗支持直接展示该版本的更新说明，可选择下次启动提醒、跳过此版、立即更新或使用系统下载管理器后台下载。请求不携带媒体服务器地址、账号、令牌或观看历史。在「设置 → 高级 → 关于棱镜」可手动检查，包括已跳过的版本。国内加速检查和下载仅在用户主动选择时通过第三方 [GH-Proxy](https://gh-proxy.com/docs/github-accelerator) 访问公开版本信息和 APK。下载后请对照 GitHub 官方发布页的 SHA-256，再自行确认安装。
- **正式安装包**：前往 [GitHub Releases](https://github.com/wenjiu20/PrismPlayer/releases) 下载 `PrismPlayer-v*-arm64-v8a.apk`（附 `.sha256` 校验文件）。
- **环境要求**：Android 8.0+（API 26），当前仅提供 `arm64-v8a` 构建。
- **签名提示**：GitHub Actions 发布的安装包采用独立正式签名；若此前安装过本地测试签名包，首次切换需先备份配置后卸载旧包再安装。

---

## 🛠️ 源码构建

环境要求：**JDK 17**、**Android SDK 36**、**Gradle Wrapper**（仓库内置）。

**Windows**
```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug --no-daemon
```

**Linux / macOS**
```bash
sh gradlew testDebugUnitTest lintDebug assembleDebug --no-daemon
```

调试 APK 输出路径：`app/build/outputs/apk/debug/`。

### 可选配置与自动发版
- **标准构建无需私有配置**。如需接入飞牛影视，仅使用有权限分发到客户端的参数 `FEINIU_API_KEY` 与 `FEINIU_SIGN_SECRET`（通过环境变量或本机 `prism-private.properties` 提供）。客户端可被读取，切勿填入服务端机密。
- **Release 签名**：默认构建为无签名 `app-release-unsigned.apk`。本地正式签名通过环境变量提供 `PRISM_STORE_FILE`、`PRISM_STORE_PASSWORD`、`PRISM_KEY_ALIAS`、`PRISM_KEY_PASSWORD`（签名文件请保存在仓库外）。
- **GitHub Actions 自动发版**：已配置 `.github/workflows/release.yml`——推送 `v*` 标签或手动运行 `Release APK` workflow 即可云端自动测试、Lint、编译签名并发布至 Releases；对应版本的 `release-notes/v*.md` 更新说明会自动附加到 GitHub Release 页面并同步展示在 App 内更新弹窗中（参见 [release-notes/README.md](release-notes/README.md)）。

---

## 🔒 安全与隐私

- **凭据加密保护**：服务器列表采用 **Android Keystore（AES/GCM/NoPadding）** 加密存储（`ServerVault`）；其他偏好与历史保存在应用私有目录，建议优先使用 HTTPS。
- **导出与备份**：默认配置导出仅包含白名单偏好设置；完整备份是包含账号授权信息的明文文件，需弹窗显式确认后导出，请妥善保管。
- **贡献指引**：提交 Issue / PR 前请说明复现步骤、设备型号、Android 版本与所用内核，并附上脱敏日志与测试结果；请勿提交凭据、真实服务器地址、私人截图或无权分发的素材。

---

## 🙏 开源致谢

PrismPlayer 站在以下优秀开源项目与社区的肩膀上，特此致谢：

| 项目 | 作用 | 协议 |
| :--- | :--- | :--- |
| [AndroidX Media3](https://github.com/androidx/media) | ExoPlayer 播放引擎与媒体会话基础 | Apache-2.0 |
| [jellyfin-androidx-media](https://github.com/jellyfin/jellyfin-androidx-media) | `media3-ffmpeg-decoder` 音频/软解扩展 | GPL-3.0 |
| [libmpv-android](https://github.com/jarnedemeulemeester/libmpv-android) | Android 平台 `libmpv` 集成封装 | MIT（含原生库 GPL/LGPL） |
| [mpv](https://github.com/mpv-player/mpv) / [FFmpeg](https://github.com/FFmpeg/FFmpeg) / [libass](https://github.com/libass/libass) | 原生解码、色调映射与复杂字幕渲染核心 | GPL / LGPL / ISC |
| [ass-media](https://github.com/peerless2012/ass-media) | Media3 ASS/SSA 特效字幕渲染 | MIT |
| [AndroidLiquidGlass (`backdrop`)](https://github.com/Kyant0/AndroidLiquidGlass) | Jetpack Compose 液态玻璃折射磨砂效果 | Apache-2.0 |
| [Anime4K](https://github.com/bloc97/Anime4K) | 实时动漫超分与画质增强 GLSL 着色器 | MIT / Unlicense |
| [Coil](https://github.com/coil-kt/coil) / [OkHttp](https://github.com/square/okhttp) | 图片缓存加载与网络请求栈 | Apache-2.0 |
| [Jetpack Compose](https://developer.android.com/compose) / [Kotlin Coroutines](https://github.com/Kotlin/kotlinx.coroutines) | 现代声明式 UI 与异步并发框架 | Apache-2.0 |

### 社区鸣谢

- 特别鸣谢 **[@ssabv](https://github.com/ssabv)**（[ssabv/PrismPlayer](https://github.com/ssabv/PrismPlayer)）在「列表边缘回弹」开关、滚动与模糊性能优化、平板选集交互以及 ExoPlayer ASS 字幕 Canvas / OpenGL 渲染切换与像素上限控制（遵循 GPL-3.0）方面提供的思路与代码参考。

完整依赖清单、精确版本与原生库对应源码说明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

> Emby、Jellyfin、Dolby Vision、IMDb、TMDB、豆瓣等名称均归各自权利人所有。本项目为独立开源项目，未取得任何第三方品牌的背书。

---

## 📄 开源许可

```text
SPDX-License-Identifier: GPL-3.0-or-later
```

由于本项目集成并分发了遵循 GPL-3.0 的 `org.jellyfin.media3:media3-ffmpeg-decoder` 等组件，PrismPlayer 原创代码统一依照 **GNU 通用公共许可证第 3 版或任何后续版本（GPL-3.0-or-later）** 发布，不提供任何担保。详见 [LICENSE](LICENSE) 与 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
