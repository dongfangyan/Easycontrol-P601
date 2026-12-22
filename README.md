# Easycontrol-P601（易控 • P601 适配版）

> 安卓端控制安卓端的远程投屏工具，基于 Scrcpy 协议与 [yutils/Easycontrol](https://github.com/yutils/Easycontrol) `v1.6.3` 深度适配优化。

本项目基于 [yutils/Easycontrol](https://github.com/yutils/Easycontrol)（原作者 [mingzhixian/Easycontrol](https://github.com/mingzhixian/Easycontrol)），针对 **三星 Galaxy Note 10.1 2014（SM-P601，刷机 Android 10 32 位，1600×2560 竖屏）** 连接安卓手机（如小米 10）大屏刷题/控屏场景做了专项优化。

**永久免费 · 开源 · 含 32 位 `armeabi-v7a` 支持**

**[点击前往 Releases 下载最新安装包（v1.6.3-P601-v10）](https://github.com/dongfangyan/Easycontrol-P601/releases/latest)**（提供 **4 架构通用包** 与 **P601 专用 32 位 `armeabi-v7a` 精简包（约 5.9 MB）**）

> 沿用上游 `yujing` 签名，可直接覆盖安装并保留原有设备配置。若部分手机提示风险文件，可自行更换包名重新编译。

---

## 支持的最低安卓版本

| 角色 / 功能 | 最低版本要求 | 说明 |
| :--- | :--- | :--- |
| **控制端（安装本 App 的设备，如平板）** | **Android 6.0（API 23）** | 兼容 32 位（`armeabi-v7a`）与 64 位（`arm64-v8a`）；`Android 10` 平板可完整使用无线配对与控屏 |
| **被控端（基础投屏与触控）** | **Android 5.0（API 21）** | 兼容到高版本 Android（上游实测兼容至 Android 17） |
| **被控端（单应用投屏 / 虚拟屏）** | **Android 11（API 30）** | 低于 Android 11 不支持虚拟屏，将自动回退为整屏镜像 |
| **被控端（无线调试配对码）** | **Android 11（API 30）** | Android 11 以下需先通过 USB/电脑执行 `adb tcpip 5555` |
| **被控端（音频同步传输）** | **Android 12（API 31）** | Android 12 以下仅传输画面，声音仍从被控端发出 |

---

## 本分支（P601 适配版）新增优化

### 1. 无线调试配对 + 自动扫描端口 + 热点网关与 IP 同步（v4 / v5）
- 基于 `libadb-android:3.1.1` + `conscrypt-android:2.5.3` + `sun-security-android:1.1` 实现 SPAKE2 + TLSv1.3 无线配对，兼容 32 位 `armeabi-v7a` 与 64 位设备。
- 主界面右上角（设置按钮左侧）新增 **Wi-Fi 配对按钮**：
  - **自动扫描端口（mDNS）**：利用 Android `NsdManager` 自动发现局域网内开启无线调试的手机，一键回填 `IP` 与 5 位动态连接/配对端口。
  - **一键填热点网关 IP**：无线配对弹窗与设备配置页均提供「填热点网关 IP」按钮，手机开热点时 1 秒自动识别网关 IP（如 `192.168.43.1`）。
  - **一键同步设备 IP**：开启 `5555` 成功后，自动检测列表中其他网络设备的 IP，支持一键同步更新（家里 Wi-Fi ↔ 公司热点切换更省心）。
  - **10 年持久化证书**：首次配对成功后，以后手机重启只需填「IP + 连接端口」（配对码留空）即可秒开 `5555`。

### 2. 「单应用投屏」可视化选 App + 桌面一键直达快捷方式（v5）
- **可视化选择应用**：设备配置页「单应用投屏」旁新增 **「选择应用」** 按钮，通过 ADB 自动拉取被控手机第三方应用列表并支持中英文搜索（内置粉笔、B站、微信读书、小红书、知乎、学习通等常用应用中文名映射），点击即可填入包名。
- **桌面一键直达**：长按设备卡片新增 **「添加到桌面快捷方式」**，可在平板桌面生成专属图标（如“粉笔刷题”），点一下直接连接并进入全屏。

### 3. 全屏悬浮球、小窗/迷你条控制与工具栏实时切换画面（v1 / v5）
- **修复全屏悬浮球“隐身”**：`button_float` 改为半透明深色圆形底座 + 细白描边（竖屏左下角 / 横屏右上角，支持上下拖动），白底 App 清晰可见。
- **全屏工具栏一键切「满屏铺满 / 等比居中」**：无需断开重连，工具栏内点击即可实时切换。
- **小窗顶部常驻快捷条**：深色胶囊条常驻 **拖动条（轻点展开更多）** + **白色一键全屏** + **红色 `×` 一键关闭**。
- **迷你悬浮条新增关闭按钮**：支持一键恢复小窗、恢复全屏或直接关闭控制屏。

### 4. P601 16:10 竖屏满屏无黑边适配（v2）
- `fillFull`（全屏拉伸填充）默认改为开启（可在全屏工具栏或「通用设置 → 显示行为」中随时切换）。
- 比例差阈值由 `0.15f` 放宽至 `0.25f`，兼容 19.5:9 手机（如小米 10 `880×1920`，比例 `0.458`）投屏至 P601 16:10 竖屏（`0.625`，开启底部导航栏时约 `0.649`）。

### 5. 单应用虚拟屏启动、DPI 隔离与精简包构建（v1 / v3 / v5）
- 服务端创建虚拟屏时直接应用目标宽高与 DPI（`vdWidth` / `vdHeight` / `vdDpi`），并优先 `am start --display` 直接在虚拟屏冷启动应用（修复同屏重复 `move-stack` 报错回退问题）。
- 单应用虚拟屏模式下改 DPI 仅作用于虚拟屏，不再执行全局 `wm density` 修改手机主屏。
- 自定义宽高/DPI 创建虚拟屏异常时自动回退默认虚拟屏，`startApp` 包名自动 `.trim()` 并使用 `Pattern.quote()`。
- **单应用虚拟屏默认锁定竖屏（v9）**：创建虚拟屏时调用 `WindowManager.freezeRotation(displayId, 0)` 防止被手机横屏带着旋转（可在「通用设置 → 显示行为 → 虚拟屏锁定竖屏」开关，且仍支持工具栏旋转按钮手动切换）。
- **断开时默认关闭虚拟屏应用（v10）**：断开单应用投屏时不再执行 `am display move-stack` 将应用移回手机主屏，直接释放虚拟屏并销毁对应任务，不影响手机当前界面（可在「通用设置 → 显示行为 → 断开时关闭虚拟屏应用」切换回保活模式）。
- 支持通过 `-Pabi=armeabi-v7a` 单独产出 P601 专用 32 位精简 APK（约 5.2 MB）。

---

## 快速上手（以小米手机 → 三星 P601 刷题为例）

### 第 1 步：被控端手机开启调试权限
1. 开启「开发者选项」→ 打开 **USB 调试**、**无线调试**。
2. 小米/HyperOS 设备务必额外打开 **USB 调试（安全设置）**（否则平板只能看画面、无法触控；需插 SIM 卡并登录小米账号）。

### 第 2 步：在 P601 内配对并开启 `5555`
1. 两台设备连接同一个 Wi-Fi（或**手机开个人热点给平板连**；若公司 Wi-Fi 无法弹认证页，推荐此方式，此时 IP 填平板 Wi-Fi 详情中的**网关 IP**，如 `192.168.43.1`）。
2. 打开本应用 → 点击右上角 **Wi-Fi 配对按钮**，填入手机「无线调试」弹窗与主页面对应的 `IP`、`配对端口`、`6 位配对码`、`连接端口`，点击 **「配对并开启」**。
3. 手机若弹出「允许调试」，勾选 **「一律允许」** 并确认。

### 第 3 步：添加设备配置
- **地址**：被控手机局域网 IP（或热点网关 IP）
- **ADB 端口**：`5555`
- **服务端口**：`25166`
- **单应用投屏**：留空为整屏镜像；填入包名（如粉笔 `com.fenbi.android.servant`）即可独立在平板大屏运行该应用，不影响手机继续做其他事
- **连接时操作**：推荐开启 **「默认全屏启动」**；刷题时可按需开启 **「连接时关闭背光」** 省电
- **参数**：刷题建议 **最大大小 `1920`**、**最大帧率 `30`**、**最大码率 `4`**

### 跨外网远程控制提示
- 本工具默认走局域网/热点/OTG 直连，不经过任何云端中转服务器。
- 如需跨外网远程控制，建议在两端安装 **Tailscale** 或 **ZeroTier** 进行加密异地组网，并将设备地址改为对方的虚拟局域网 IP。
- **⚠️ 安全提醒**：切勿在路由器上将 `5555` 端口直接映射到公网。

---

## 上游项目（yutils/Easycontrol）原有特性

### 真机截图
| ![Img1](pic/screenshot/1.jpg) | ![Img2](pic/screenshot/2.jpg) | ![Img3](pic/screenshot/3.jpg) | ![Img4](pic/screenshot/4.jpg) |
| -- | -- | -- | -- |
| ![Img5](pic/screenshot/5.jpg) | ![Img6](pic/screenshot/6.jpg) | ![Img7](pic/screenshot/7.jpg) | ![Img8](pic/screenshot/8.jpg) |

### 主要功能与改进
- 移除捐赠 / 激活逻辑，永久免费使用
- 兼容被控端至高版本 Android，Scrcpy 协议同步至 v4.x（低延迟编码、非侵入式防息屏）
- 支持音频传输、远程截图、远程音量调节（可配置断开静音）、虚拟鼠标、设备状态面板
- 支持文件互传（发送 / 浏览目录接收）、设备在线状态探测
- 支持多设备连接、有线 USB 连接、剪切板同步、物理键盘共享
- 支持自定义视频参数与自定义 DPI，小窗/全屏切换与横竖屏自适应
- 现代化卡片式 UI 与深色模式，适配 Android 14 / 15+ 系统 API 变更

---

## 构建说明

本项目使用 Android Studio + Gradle（Java 17）构建，需要 `android-35` SDK 平台：

```bash
# Windows
.\easycontrol\gradlew.bat assembleRelease -p easycontrol

# Linux / macOS
./easycontrol/gradlew assembleRelease -p easycontrol
```

编译产物：`easycontrol/app/build/outputs/apk/release/Yikong_Yuji_v<版本号>_release.apk`

> 注意：如在本机首次构建，请在 `easycontrol/local.properties` 中配置自己的 `sdk.dir`（勿将个人本地路径提交至仓库）。

---

## 相关项目与致谢

- **上游维护版**：[yutils/Easycontrol](https://github.com/yutils/Easycontrol)
- **原项目**：[mingzhixian/Easycontrol](https://github.com/mingzhixian/Easycontrol)
- **无线配对库**：[MuntashirAkon/libadb-android](https://github.com/MuntashirAkon/libadb-android) / [Conscrypt](https://github.com/google/conscrypt)
- **Scrcpy**：[Genymobile/scrcpy](https://github.com/Genymobile/scrcpy)
- **ADB 协议文档**：[cstyan/adbDocumentation](https://github.com/cstyan/adbDocumentation)

## 开源协议

遵循原项目开源协议，保留原作者版权声明。

## 反馈

- 本分支相关问题：[dongfangyan/Easycontrol-P601/issues](https://github.com/dongfangyan/Easycontrol-P601/issues)
- 上游通用问题：[yutils/Easycontrol/issues](https://github.com/yutils/Easycontrol/issues)
