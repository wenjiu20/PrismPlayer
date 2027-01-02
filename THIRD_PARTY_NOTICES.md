# 第三方组件与开源许可说明

本文件依据 `gradle/libs.versions.toml` 与上游开源仓库整理，列出 PrismPlayer 的直接依赖、工具链与着色器资产。上游许可证声明不能替代发布二进制时对传递依赖及原生动态库（`.so`）构建选项的独立核查。

## 直接依赖与工具链

| 组件 | 版本 | 许可协议 | 上游仓库 / 许可链接 |
| :--- | :--- | :--- | :--- |
| `androidx.core:core-ktx` | `1.17.0` | Apache-2.0 | [androidx/androidx](https://github.com/androidx/androidx) |
| `androidx.lifecycle:lifecycle-runtime-ktx` | `2.10.0` | Apache-2.0 | [androidx/androidx](https://github.com/androidx/androidx) |
| `androidx.lifecycle:lifecycle-runtime-compose` | `2.10.0` | Apache-2.0 | [androidx/androidx](https://github.com/androidx/androidx) |
| `androidx.activity:activity-compose` | `1.12.4` | Apache-2.0 | [androidx/androidx](https://github.com/androidx/androidx) |
| `androidx.appcompat:appcompat` | `1.7.1` | Apache-2.0 | [androidx/androidx](https://github.com/androidx/androidx) |
| `androidx.compose:compose-bom`（及 UI / Material3 / Icons） | `2026.02.00` | Apache-2.0 | [androidx/androidx](https://github.com/androidx/androidx) |
| `androidx.media3:media3-exoplayer` / `hls` / `dash` / `datasource-okhttp` / `common` / `ui` / `effect` | `1.9.5` | Apache-2.0 | [androidx/media](https://github.com/androidx/media) |
| `io.github.kyant0:backdrop` | `1.0.6` | Apache-2.0 | [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) |
| `dev.jdtech.mpv:libmpv` | `1.0.0` | MIT（含原生库 GPL/LGPL 组件） | [jarnedemeulemeester/libmpv-android](https://github.com/jarnedemeulemeester/libmpv-android) |
| `io.github.peerless2012:ass-media` | `0.5.1` | MIT | [peerless2012/ass-media](https://github.com/peerless2012/ass-media) |
| `org.jellyfin.media3:media3-ffmpeg-decoder` | `1.9.0+1` | **GPL-3.0** | [jellyfin/jellyfin-androidx-media](https://github.com/jellyfin/jellyfin-androidx-media) |
| `com.squareup.okhttp3:okhttp` | `4.12.0` | Apache-2.0 | [square/okhttp](https://github.com/square/okhttp) |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android` | `1.10.2` | Apache-2.0 | [Kotlin/kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) |
| `io.coil-kt:coil-compose` / `coil-svg` | `2.7.0` | Apache-2.0 | [coil-kt/coil](https://github.com/coil-kt/coil) |
| `junit:junit`（仅单元测试） | `4.13.2` | EPL-1.0 | [junit-team/junit4](https://github.com/junit-team/junit4) |

构建工具链：`Android Gradle Plugin 9.0.1`（Apache-2.0）、`Kotlin / Compose Compiler Plugin 2.3.10`（Apache-2.0）、[Gradle Wrapper](https://github.com/gradle/gradle)（Apache-2.0）。

## 着色器资产

- **[Anime4K](https://github.com/bloc97/Anime4K)**（位于 `app/src/main/assets/shaders/`）：保留全部原始文件头与许可声明，其中 CNN 与 Clamp 着色器含 MIT 声明，`AutoDownscalePre` 着色器含 Unlicense 声明。
- `Prism_HFlip.glsl`：本项目原创水平镜像着色器，随主项目遵循 GPL-3.0-or-later。

## GPL-3.0 对应源码与原生库（`.so`）说明

因本项目集成并分发了遵循 **GPL-3.0** 的 `org.jellyfin.media3:media3-ffmpeg-decoder`，且打包了 `libmpv` / `FFmpeg` / `libass` 原生库，PrismPlayer 原创代码统一采用 **`GPL-3.0-or-later`** 许可发布（详见 [LICENSE](LICENSE)）。

各原生组件的对应上游源码与许可声明如下：

- **Jellyfin Media3 FFmpeg Decoder**：[jellyfin/jellyfin-androidx-media](https://github.com/jellyfin/jellyfin-androidx-media)（`1.9.0+1`，[GPL-3.0](https://www.gnu.org/licenses/gpl-3.0.txt)）
- **libmpv-android 封装层**：[jarnedemeulemeester/libmpv-android](https://github.com/jarnedemeulemeester/libmpv-android)（`1.0.0`，[MIT](https://github.com/jarnedemeulemeester/libmpv-android/blob/main/LICENSE)）
- **mpv 播放器核心**：[mpv-player/mpv](https://github.com/mpv-player/mpv)（[Copyright / GPLv2+ & LGPLv2.1+](https://github.com/mpv-player/mpv/blob/master/Copyright)）
- **FFmpeg**：[FFmpeg/FFmpeg](https://github.com/FFmpeg/FFmpeg)（[Legal / LGPL / GPL](https://ffmpeg.org/legal.html)）
- **libass**：[libass/libass](https://github.com/libass/libass)（[ISC](https://github.com/libass/libass/blob/master/COPYING)）
- **ass-media**：[peerless2012/ass-media](https://github.com/peerless2012/ass-media)（`0.5.1`，MIT）

> 如未来公开发布包含自定义重编 `.so` 的发行包，须同步提供对应的构建脚本、准确源码版本/提交及完整对应源码（Corresponding Source）以满足 GPL/LGPL 再分发义务。

## 社区参考与适配

- ExoPlayer ASS 字幕 **Canvas / OpenGL** 渲染模式切换与屏幕物理像素上限控制参考适配自 [ssabv/PrismPlayer](https://github.com/ssabv/PrismPlayer)（GPL-3.0）。
- `v0.15.125` 参考适配自 [ssabv/PrismPlayer](https://github.com/ssabv/PrismPlayer)（GPL-3.0）：根组件防重组与下载页 IO 低频采样、季号规范化标签、首页继续观看点按行为开关、详情页剧集/分集简介切换，以及平板模式三态自动检测与窗口自适应网格。

## 品牌与免责声明

- 开源版源码与 CI 构建包采用 100% 原创矢量评分图标与「流光色阶 / 无界字标 / 线性图徽」三套原创内置徽章（Compose `Canvas` / 纯排版绘制），不包含第三方品牌商标图。
- Emby、Jellyfin、Dolby Vision、IMDb、TMDB、豆瓣、Rotten Tomatoes、Metacritic 等名称或图标归各自权利人所有；本项目为独立开源项目，未取得任何上述第三方的背书或授权关联。
