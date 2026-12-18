# 瞬幕（WallpaperChanger）

<p align="center">
  <img src="app/src/main/ic_launcher-playstore.png" width="112" alt="瞬幕 App Icon" />
</p>

<p align="center">
  一款面向 Android 高刷屏打造的高帧率动态壁纸、交互粒子与 iOS 26 液态玻璃 Dock 引擎应用。
</p>

---

## ✨ 核心特性

### 1. 高帧率动态壁纸引擎（独立 `:wallpaper` 进程）
- **极低静态功耗**：桌面静止且无动画时自动休眠（0fps），锁屏/切出桌面即刻暂停传感器与粒子循环。
- **全链路高帧率支持**：支持 60Hz–240Hz 峰值刷新率探测，Android 12+ 主动申请高刷渲染，动画、粒子与触控反馈丝滑流畅。
- **丰富过渡动效库**：内置 **40 种过渡动效 × 5 种缓动曲线（共 200 种组合）**，支持随机抽取、**顺序轮播**、时长调节（0.1s–10s）、元素缩放，以及三档调试提示（关闭 / 中档操作反馈 / 高档动效编号详情）。

### 2. 沉浸式交互粒子与物理堆叠系统
- **10 种预设场景**：细雪、樱花花瓣、微光尘埃、炽热星火、夜色萤火虫、七彩蝴蝶、锦鲤池塘、梦幻泡泡、暗夜星河、深海微光水母。
- **3 种空间容器模式**：全屏背景、**Dock 外交互**（避开并环绕 Dock 玻璃边框碰撞）、**Dock 内生态容器**（粒子与堆叠完全限制在 Dock 玻璃内部）。
- **独立堆叠材质与动态表现**：
  - 细雪不规则实心积雪脊、花瓣层叠、星火熔岩余烬、多色花海、夜色草丛萤火闪烁、星河星球与漂浮小船、液体焦散光斑与重力倾斜晃动（Slosh）。
  - 下落粒子支持撞击堆叠表面后中心嵌入并缓慢渐隐消融，严格区分**堆叠表面**、**Dock 内壁**与**Dock 外玻璃边框**三种碰撞视觉反馈。
- **多维交互反馈**：支持重力倾斜风向（Dock 内增强灵敏度）、手势散射/吸引/涟漪/拖尾反馈、摇一摇抖落粒子。

### 3. iOS 26 液态玻璃（Liquid Glass）Dock 容器
- **多材质实时折射**：内置 AGSL `RuntimeShader` 液态玻璃实时采样壁纸折射（Android 13+），并提供多种玻璃/曜石/磨砂材质、自定义色调浓度、壁纸自动取色、圆角自由调节（最高支持完美半圆胶囊）与环境光感高光。
- **多预设管理**：支持保存、编辑、删除玻璃预设与粒子预设，并支持为指定相册/文件夹独立绑定专属粒子与玻璃方案。

### 4. 横屏壁纸智能适配与桌面联动
- 支持 **居中铺满**、**完整居中（可选背景高斯模糊及强度调节）**、**随桌面翻页横向滚动**、**自动旋转为竖屏** 4 种横屏策略。
- 支持重力 3D 倾斜视差、壁纸纹理遮罩叠加与亮度压暗调节。

### 5. 图库管理、智能规则与桌面快捷控制
- **图库与收藏**：本地文件夹直读扫描、置顶「我的收藏」、分组管理与原图浏览/第三方打开。
- **自动轮播策略**：文件夹级别与文件夹内图片级别双层策略（顺序循环 / 随机不重复），支持定时轮播、解锁换壁纸、桌面双击换壁纸、情景定时规则。
- **无感桌面快捷方式 & 小部件**：支持一键换图、上一张、相册选择、收藏当前壁纸、暂停/恢复轮播等 `Theme.NoDisplay` / 无闪屏快捷方式，以及桌面悬浮窗快速调参面板与 1×1 自定义小部件。
- **配置备份与双版本共存**：支持 JSON 配置导入/导出；`debug` 与 `release` 版本支持双开共存。

---

## 📸 界面与效果截图

| 应用首页 | 粒子悬浮调试 | 液态玻璃 Dock 调试 | 桌面实机效果 |
| :---: | :---: | :---: | :---: |
| ![应用首页](docs/images/screenshot_home.jpg)<br><sub>首页状态、当前壁纸与快捷操作</sub> | ![粒子悬浮调试](docs/images/screenshot_overlay.jpg)<br><sub>桌面实时调节粒子场景、数量与堆叠</sub> | ![Dock悬浮调试](docs/images/screenshot_dock.jpg)<br><sub>实时调节 iOS 26 液态玻璃与位置圆角</sub> | ![桌面效果](docs/images/screenshot_desktop.jpg)<br><sub>液态玻璃 Dock 与交互粒子实机效果</sub> |

| 规则与过渡动效 | 桌面快捷菜单 | 快捷方式与小部件 |
| :---: | :---: | :---: |
| ![规则与动效](docs/images/screenshot_rules.jpg)<br><sub>200 种动效组合、顺序/随机切换与调试提示</sub> | ![桌面快捷菜单](docs/images/screenshot_menu.jpg)<br><sub>桌面悬浮快速切图、预设选择与文件夹切换</sub> | ![快捷方式](docs/images/screenshot_shortcuts.jpg)<br><sub>无闪屏桌面快捷方式与 1×1 小部件</sub> |

---

## 🛠 技术栈

- **语言与 UI**：Kotlin、Jetpack Compose（Material 3）
- **渲染与特效**：原生 `WallpaperService`、GPU `Canvas`、AGSL `RuntimeShader`、CPU StackBlur
- **存储与异步**：Room Database、Kotlin Coroutines & Flow、WorkManager、Coil

---

## 🚀 构建与运行

1. 使用 **Android Studio**（建议 Ladybug 及以上）打开项目根目录。
2. 确保本地已配置 Android SDK（`compileSdk = 37` / `minSdk = 26`）。
3. 命令行编译 Debug 包并运行单元测试：
   ```bash
   ./gradlew assembleDebug testDebugUnitTest
   ```
4. 安装到设备后，在系统壁纸选择器中将「**瞬幕**」设为动态壁纸，并按引导授予存储权限（及可选的悬浮窗权限以启用桌面快捷调参面板）。

---

## ☕ 打赏支持

如果这个项目对你有帮助，欢迎请作者喝杯咖啡，感谢支持！

<p align="center">
  <table>
    <tr>
      <td align="center">
        <img src="docs/images/donate_alipay.png" width="220" alt="支付宝打赏" /><br/>
        <b>支付宝</b>
      </td>
      <td align="center">
        <img src="docs/images/donate_wechat.png" width="220" alt="微信赞赏" /><br/>
        <b>微信支付</b>
      </td>
    </tr>
  </table>
</p>
