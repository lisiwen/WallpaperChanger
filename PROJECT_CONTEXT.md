# 瞬幕 (WallpaperChanger) — 项目上下文与开发交接文档

## 1. 项目概览
- **应用名称**：瞬幕 (`WallpaperChanger`)
- **包名**：`com.example.wallpaperchanger`
- **工作目录**：`d:\Personal\Android\WallpaperChanger`
- **技术栈**：Kotlin + Kotlin DSL + Jetpack Compose (Material 3) + Room + Coil + 原生 `WallpaperService` / `AppWidgetProvider`
- **目标环境**：Android 17 (API 37) + 小米澎湃 OS（支持 60/120Hz 刷新率、`MANAGE_EXTERNAL_STORAGE` 全盘文件直读、`:wallpaper` 独立进程保活）
- **当前状态**：`.\gradlew.bat assembleDebug testDebugUnitTest` 已编译测试通过，Debug APK 已安装验证。

---

## 2. 核心架构与文件索引

### 2.1 动态壁纸引擎（独立进程 `:wallpaper`）
- `app/src/main/AndroidManifest.xml`：配置 `:wallpaper` 独立进程、`enableOnBackInvokedCallback="true"`、存储/悬浮窗/闹钟等权限与组件注册。
- `app/src/main/java/com/example/wallpaperchanger/engine/InstantWallpaperService.kt`
  - 静止 0fps 休眠；触发换图时唤醒按屏幕原生刷新率渲染，支持动画打断立即落位。
  - 监听 `ACTION_USER_PRESENT`、`ACTION_SCREEN_OFF`、`ACTION_SCREEN_ON` 及 `onVisibilityChanged`，解锁/锁屏/回桌面自动重置重力视差与高光原点。
- `app/src/main/java/com/example/wallpaperchanger/engine/WallpaperRenderer.kt`
  - GPU Canvas 绘制，支持 3D 倾斜/旋转视差、重力高光径向渐变、PecoClock 材质遮罩叠加与暗色遮罩。
- 同包辅助类：`WallpaperFxEngine.kt`（40×5 共 200 种过渡动效与缓动曲线、元素缩放）、`WallpaperControlBus.kt`、`WallpaperRepository.kt`。

### 2.2 4×2 时钟天气待办小部件（主力方案）
- `app/src/main/java/com/example/wallpaperchanger/widget/ClockWeatherWidgetProvider.kt`
  - 使用系统原生实时 `TextClock`（8 套字体视图按需切换），`HH:mm` 与 `:ss` 同字体同色且居中对齐，毫秒级准时。
  - 支持独立壁纸文件夹多选轮播，换图时复用桌面动效参数（`selectedFxIdsCsv` / `selectedEaseIdsCsv` / `transitionDurationMs` / `fxElementScalePercent`）并采用半分辨率过渡帧减少 Binder IPC 卡顿。
  - 支持 6 个透明热区独立绑定动作（弹窗菜单 / 原地切换面板 / 换图 / 原图等）。
  - 提供 `buildDateText(cfg)` 与 `buildWeatherText(cfg, wx)` 供小部件与配置页预览复用。
- `app/src/main/java/com/example/wallpaperchanger/widget/ClockWidgetConfigStore.kt`
  - `ClockFontStyle`：8 种字体（系统现代 / 极简细体 / 视觉重磅 / 数码等宽 / 典雅衬线 / 紧凑窄体 / 手写随性 / 艺术花体）。
  - `ClockLayoutMode`：3 种排版（居中经典 / 左右分栏 / 紧凑双行）。
  - `ClockPeriodMode`：不显示 / AM·PM / 上午·下午 / `ZH_DETAIL`（凌晨/清晨/上午/中午/下午/傍晚/晚上/深夜）。
  - `ClockPlateMaterial`：10 种底板材质（含毛玻璃、液态玻璃、壁纸融合、曜石、极光等）。
  - 支持时间字号（24–72sp）、信息文字字体与字号（10–18sp）、独立 `timeColorHex` 与 `infoColorHex`、秒数省电、热区配置。
- `app/src/main/java/com/example/wallpaperchanger/widget/ClockWidgetRenderer.kt`：底板材质与壁纸过渡帧渲染。
- 布局文件：
  - `app/src/main/res/layout/widget_clock_weather.xml`（居中经典）
  - `app/src/main/res/layout/widget_clock_split.xml`（左右分栏）
  - `app/src/main/res/layout/widget_clock_compact.xml`（紧凑双行）

### 2.3 1×1 小部件、4×2 隐形控图与桌面弹窗
- `app/src/main/java/com/example/wallpaperchanger/widget/InvisibleDeckWidgetProvider.kt`：4×2 透明四象限桌面控图组件。
- `app/src/main/java/com/example/wallpaperchanger/widget/WallpaperSingleWidgetProvider.kt`：1×1 自定义图标/隐形占位小部件。
- `app/src/main/java/com/example/wallpaperchanger/shortcut/ShortcutOverlayService.kt`：悬浮窗直出弹窗服务（已适配 `OnBackInvokedCallback` 侧滑返回）。
- `app/src/main/java/com/example/wallpaperchanger/shortcut/ShortcutPickerDialogActivity.kt`：无悬浮窗权限时的透明 Dialog 兜底弹窗（已适配 `BackHandler` 侧滑返回）。
- `app/src/main/java/com/example/wallpaperchanger/shortcut/ShortcutPickerContent.kt`：弹窗内容集合，含 `ClockWidgetQuickMenuCard` 与内嵌 `ClockTextAndTimePopupCard`（桌面直接调排版/字体/字号/颜色/秒数/时段）。
- `app/src/main/java/com/example/wallpaperchanger/todo/TodoPopupActivity.kt`：桌面点击待办后的快捷操作弹窗。

### 2.4 主界面与配置页面
- `app/src/main/java/com/example/wallpaperchanger/MainActivity.kt`：顶部 4 Tab（首页 / 图库 / 规则 / 快捷方式与小部件）与 `HorizontalPager`。
- `app/src/main/java/com/example/wallpaperchanger/ui/screens/settings/AutomationSettingsScreen.kt`：动效组合、重力视差、材质遮罩与轮播规则设置（滑块均采用拖动改本地态、松手提交）。
- `app/src/main/java/com/example/wallpaperchanger/ui/screens/shortcuts/ShortcutCreatorScreen.kt`：快捷方式与小部件配置中心，切换至「时钟组件 4×2」时顶部吸顶展示实时 4×2 预览框 `ClockWidgetLivePreviewCard`，并内置自定义 HSV 调色盘。

---

## 3. 新开对话快速引导
在新对话中可直接说明：
> 「请先阅读项目根目录下的 `PROJECT_CONTEXT.md` 了解当前项目结构与已实现功能，然后我们继续开发：……」
