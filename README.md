<p align="center">
<picture>
<source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/banner-dark.png">
<img src="docs/screenshots/banner.png" alt="喵扑 · Miaopu">
</picture>
</p>

<p align="center">
<b>简洁、专注的 Android 第三方虎扑赛事评分客户端</b><br>
<sub>基于 Kotlin、Jetpack Compose 与 Miuix · 支持 Android 7.0+、赛事订阅与桌面小部件</sub>
</p>

<p align="center">
<a href="https://github.com/KiritoXDone/Miaopu/releases/latest"><img alt="Release" src="https://img.shields.io/github/v/release/KiritoXDone/Miaopu?style=flat-square&color=E60012&label=Release&logo=github&logoColor=white"></a>
<a href="https://github.com/KiritoXDone/Miaopu/actions/workflows/ci.yml"><img alt="CI" src="https://img.shields.io/github/actions/workflow/status/KiritoXDone/Miaopu/ci.yml?branch=main&style=flat-square&color=E60012&label=CI&logo=githubactions&logoColor=white"></a>
<a href="#安装"><img alt="Android 7.0+" src="https://img.shields.io/badge/Android-7.0%2B-E60012?style=flat-square&logo=android&logoColor=white"></a>
<a href="LICENSE"><img alt="License GPL-3.0" src="https://img.shields.io/badge/License-GPL--3.0-E60012?style=flat-square"></a>
</p>

<p align="center">
<a href="https://github.com/KiritoXDone/Miaopu/releases/latest">下载</a> ｜ <a href="changelog.md">更新日志</a> ｜ <a href="https://github.com/KiritoXDone/Miaopu/issues">问题反馈</a> ｜ <a href="#从源码构建">本地构建</a>
</p>

## 赛程与订阅

涵盖英雄联盟、王者荣耀、无畏契约、CS2、绝地求生、篮球、足球等电竞与体育项目。首页汇总已订阅赛事的赛况、比分与评分人数，赛事页提供按项目切换的完整赛程与赛程搜索；订阅管理位于 **我的 → 赛事订阅**，支持分类筛选、搜索与调整订阅顺序。

<p align="center">
<picture>
<source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/schedule-dark.png">
<img src="docs/screenshots/schedule.png" alt="近期赛程汇总、完整赛程与赛事订阅管理">
</picture>
</p>

## 赛事评分与社区讨论

比赛详情支持按局次与队伍查看选手表现，同步展示全场评分、技术统计与对应局次趣评。选手详情提供 5 档评分分布与虎扑热评、最新评论排序，支持多层回复、长按复制完整评论正文、点赞与取消点赞。

浏览赛程、评分与评论无需登录；参与评分、发表评论、回复或点赞时，在 **我的** 中登录虎扑账号即可。

<p align="center">
<picture>
<source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/rating-dark.png">
<img src="docs/screenshots/rating.png" alt="比赛详情与全场评分、技术统计、选手评分分布与热门评论">
</picture>
</p>

## 桌面小部件

内置 **4×2 近期赛程**与 **2×2 单场赛况**两种桌面小部件，自动跟随应用内的赛事订阅并适配系统大字体。可直接从系统小部件列表添加，点击比赛直达详情，点击刷新按钮即时更新赛况。

<p align="center">
<picture>
<source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/widgets-dark.png">
<img src="docs/screenshots/widgets.png" alt="4×2 近期赛程与 2×2 单场赛况桌面小部件">
</picture>
</p>

## 界面与自定义

采用 Miuix 原生组件、导航与 HyperOS 4 风格图标，自适应系统明暗主题；在 **我的** 页面可自由切换底栏样式，支持经典、悬浮、仅图标悬浮、液态玻璃与 OS4 玻璃五种外观。

## 安装

前往 [Releases](https://github.com/KiritoXDone/Miaopu/releases/latest) 下载。项目源码完全开源，正式版由 GitHub Actions 在推送版本标签后从源码公开构建并签名，随包附带 SHA-256 校验文件；应用内可通过 **我的 → 检查更新** 获取最新版本。

| 版本 | 包名 | 系统要求 | 说明 |
| --- | --- | --- | --- |
| **正式版** | `dev.kiritoxd.miaopu` | Android 7.0+ | GitHub Release 分发，附带 `.apk.sha256` 校验文件 |
| **测试版（Debug）** | `dev.kiritoxd.miaopu.debug` | Android 7.0+ | 应用名为「喵扑测试版」，本地构建可与正式版共存 |

## 从源码构建

项目使用 Kotlin、Jetpack Compose 与 Miuix，构建环境需要 **JDK 21**、**Android SDK 37.2** 与 **Build Tools 37.0.0**。Miuix 固定在上游源码子模块提交，无需配置 GitHub Packages 凭据。

```sh
git clone --recurse-submodules https://github.com/KiritoXDone/Miaopu.git
cd Miaopu
./gradlew testDebugUnitTest assembleDebug
```

已有检出可运行 `git submodule update --init --recursive`。调试包输出至 `app/build/outputs/apk/debug/app-debug.apk`。

发布正式版前需同步更新 [app/build.gradle.kts](app/build.gradle.kts) 中的版本号与 [changelog.md](changelog.md) 顶部对应的 `## <版本号>` 段落，可通过 `python3 scripts/release_notes.py <版本号>` 在本地预览提取结果。

## 贡献

- 欢迎提交 [Issue](https://github.com/KiritoXDone/Miaopu/issues) 与 Pull Request；报告问题请附上应用版本、Android 版本、相关赛事与复现步骤。
- **提交截图或日志前，请务必隐去个人账号信息**。
- **较大的功能改动建议先通过 Issue 讨论**，确认方向后再实现。

## 许可与致谢

- Copyright (c) 2026 KiritoXDone。本项目原创代码采用 [GNU General Public License v3.0](LICENSE)（`GPL-3.0-only`）授权；第三方依赖遵循各自许可证。
- 喵扑是独立的第三方项目，与虎扑官方无隶属关系。虎扑赛事数据、用户评论以及截图中的头像、队标等第三方内容不属于本项目授权范围，权利归各自权利人所有。
- 感谢虎扑及其社区用户提供的赛事内容与讨论，感谢 [Miuix](https://github.com/compose-miuix-ui/miuix)、Jetpack Compose、Coil 等开源项目，并感谢 [LINUX DO](https://linux.do/) 社区的交流与分享。

## Star History

<a href="https://www.star-history.com/#KiritoXDone/Miaopu&Date">
<picture>
<source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=KiritoXDone/Miaopu&type=Date&theme=dark&legend=bottom-right">
<img alt="Star History Chart" src="https://api.star-history.com/svg?repos=KiritoXDone/Miaopu&type=Date&legend=bottom-right">
</picture>
</a>
