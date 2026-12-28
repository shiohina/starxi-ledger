# 星汐账本（Meow Ledger）

一款纯离线、二次元陪伴风的 Android 自动记账 App。
包名：`com.starxi.meowledger` · 当前版本：`1.1.0`（versionCode 2） · 技术栈：Kotlin + Jetpack Compose + Room · 最低系统：Android 8.0（minSdk 26），targetSdk 35。

默认看板娘是「汐」，默认称呼你为「主人」，内置二次元陪伴语气、账本通知、离线语音播报与角色原声语音包。

## 核心特性

### 1. 零联网、纯本地隐私
- **Manifest 层面硬性断网**：`AndroidManifest.xml` 使用 `tools:node="remove"` 显式移除 `android.permission.INTERNET` 与 `android.permission.ACCESS_NETWORK_STATE`，即使第三方依赖声明了联网权限，合并后的 APK 也不含任何联网权限（v1.1 新增的常驻前台守护同样零联网）。
- 所有账单流水、自定义分类规则、捕获日志全部存放在本机 **Room（SQLite）** 数据库中，没有任何云端同步或统计上报。
- 自定义壁纸、自定义头像、自定义角色语音包都拷贝到应用私有存储目录（`filesDir/custom_assets` 下）使用，由 `LocalAssetStorage` 管理，不外传。
- 备份完全由你主动发起：导出为 **JSON 全量备份**（含流水、自定义规则、完整皮肤配置）或 **带 UTF-8 BOM 的 CSV 表格**（Excel 直接双击打开不乱码），导入 JSON 即可恢复。

### 2. 微信 / 支付宝「通知 + 无障碍」双引擎
- **主引擎：通知监听（NotificationListenerService）**
  - 只处理微信（`com.tencent.mm`）与支付宝（`com.eg.android.AlipayGphone`）的支付类通知。
  - `PaymentParser` 提取付款金额、收支方向、商户名，自动过滤立减金/优惠券营销推送、普通聊天消息，以及余额宝/零钱通/提现等「内部资金划转」（避免把同一笔钱记两遍）。
- **补充引擎：无障碍服务（AccessibilityService）**
  - 在 `accessibility_service_config.xml` 中限定只监听微信与支付宝的包名，不读取其它 App 的界面。
  - 捕获支付完成页（含「支付成功 / 付款成功」锚点）的金额与商户，补齐未弹通知或通知被清掉的场景。
- **防重复入账（`DuplicateGuard`）**：双引擎同时触发时，按「渠道 + 收支 + 金额」在默认 15 秒窗口内去重；所有自动捕获都会写入 `capture_logs` 表，未命中或已忽略的条目可在捕获日志里回看原因。
- **记录来源（`RecordSource`）**：仅保留 `AUTO_NOTIFICATION`（通知自动）、`AUTO_ACCESSIBILITY`（支付页自动）、`MANUAL`（手动录入）、`IMPORTED`（备份导入）四种。

### 3. 方案 B：静默入账 + 一键撤销（默认）
- 默认模式为 `AutoEntryMode.SILENT_NOTIFY`（方案 B）：识别到支付后**直接静默写入账本**，同时弹一条轻量本机通知告诉你「记了一笔」。
- 通知上带有**改分类 / 撤销**按钮（由 `LedgerActionReceiver` 接收处理），误记时点一下即可撤掉，不打断当前操作。
- 也保留方案 A `AutoEntryMode.FLOATING_CONFIRM`（浮窗 5 秒确认，`FloatingConfirmOverlay`），可在设置中切换。
- 自动过滤 0 元金额、营销推送与内部划转均可开关；月度预算默认 2000 元，本月支出达到预算 85% 时触发预算预警。

### 4. 六套皮肤预设与外观自由调校
- **六套内置配色预设（`SkinPreset`）**：
  - 星辰淡紫（`starlight_xi`，汐专属）
  - 樱花手账（`sakura_cream`，奶油粉）
  - 星海薄荷（`star_mint`，清透蓝）
  - 夜空霓虹（`cyber_night`，暗夜紫）
  - 奶油芝士（`cream_cheese`，暖日系）
  - 绯红巫女（`shrine_crimson`，和风红）
- **自由调色**：开启 `useCustomColors` 后可分别指定主色、支出色、收入色、浅色背景色、深色背景色五个 Hex 色值。
- **界面质感与动效参数（`CustomSkinConfig`）**：
  - `cardAlpha`（卡片不透明度，默认 `0.88`）
  - `cornerRadiusDp`（卡片圆角 dp，默认 `22`）
  - `fontScale`（全局字体缩放倍率，默认 `1.0`）
  - `stardustEnabled`（星尘漂浮特效开关，默认 `true`）
  - `wallpaperBlurDp`（壁纸背景模糊半径 dp，默认 `4`）
- **自定义背景与看板娘**：支持从本机相册导入壁纸（可调透明度 `wallpaperAlpha`）和自定义看板娘头像；可修改看板娘名字（默认「汐」）和对你的称呼（默认「主人」）。
- **明暗模式**：支持跟随系统 / 强制浅色 / 强制深色（`ThemeMode`），二次元陪伴模式（`animeCompanionMode`）可开关。

### 5. 语音工作台：离线 TTS、角色原声语音包与台词模板（已移除语音输入/语音速记）
- v1.1 起**彻底移除语音识别/语音速记功能**（不再有 `VoiceExpenseParser` 和 `RecordSource.VOICE`），语音仅用于**入账后的播报反馈**。
- **离线本机 TTS（`VoiceFeedbackManager`）**：直接调用手机系统自带的中文语音合成（`Locale.CHINA`），全程离线、不联网、不录音上传。
  - 支持枚举本机可用的离线中文音色 `VoiceOption(name, label)` 并通过 `voiceName` 选择（留空为系统默认中文音色）。
  - 支持独立播报音量 `volume`（通过 `TextToSpeech.Engine.KEY_PARAM_VOLUME` 设置）、音调 `ttsPitch`、语速 `ttsSpeed` 与试听（`previewTts` 不受免打扰限制）。
- **触发场景与夜间免打扰（`VoiceConfig` / `VoiceTemplateEngine`）**：
  - `triggerAuto`（自动记账播报）、`triggerManual`（手动记账播报）、`onlyExpense`（仅支出播报，开启后收入不播报）、`triggerBudgetAlert`（预算 ≥85% 预警播报）。
  - `quietHoursEnabled` + `quietStartHour` / `quietEndHour`：夜间免打扰静音时段，默认 `23:00 – 08:00`（正确处理跨午夜区间）。
  - 注意：`shouldAnnounce` 只负责「是否允许发声」的判断，**不要求 `ttsEnabled` 为 true**——因为没开 TTS 时自定义角色语音包照样要播。
- **二次元台词模板（`VoiceTemplateEngine`）**：
  - 三套预设风格：`catgirl`（元气猫娘）、`tsundere`（傲娇管家）、`minimal`（极简播报），另支持 `custom` 自定义模板。
  - 支持占位符：`{看板娘}`、`{称呼}`、`{渠道}`、`{金额}`、`{分类}`、`{商户}`。
- **多语音包角色原声（优先级：预算预警 > 收入/支出 > TTS）**：
  - `budgetAlertAudioPaths` / `incomeAudioPaths` / `expenseAudioPaths` 均为列表，可从本机导入多条 `.mp3` / `.wav` 音频。
  - 触发播报时按场景优先级挑对应语音池，在池内**随机轮播**有效音频，并按 `voice.volume` 播放；若预算预警池文件失效会回退到收入/支出池，都没有且开启 `ttsEnabled` 才走 TTS。

### 6. 真保活底层
- **通知监听自动重绑**：`AutoLedgerNotificationListener` 覆盖 `onListenerDisconnected()`，掉线时自动调用 `requestRebind(...)` 请求系统重新绑定。
- **可选常驻前台守护（`KeepAliveForegroundService`，默认关闭 `keepAliveForegroundEnabled = false`）**：
  - 开启后发一条 `IMPORTANCE_MIN` 无声音、无震动的低打扰常驻通知：「星汐账本正在后台守护自动记账」，点击直达 `MainActivity`。
  - 返回 `START_STICKY`，由系统尽量拉起；App 进程重建（如打开主界面）且开关为开启状态时自动恢复守护。
  - 使用 `specialUse` 前台服务类型，声明 `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE` 权限及 `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`（值为 `local_auto_ledger_keep_alive`），不引入任何联网权限。

## 本机构建与测试

### 环境要求
- JDK **17**（或 AGP 8.7 兼容的 JDK 21，`sourceCompatibility` / `jvmTarget` 为 17）
- Android SDK **35**（`compileSdk = 35`）
- 首次构建需要联网下载 Gradle 依赖（**仅构建阶段联网，打出来的 App 本身完全离线**）

### 步骤（Windows PowerShell 示例）
1. 克隆或解压工程到本地目录。
2. 在工程根目录创建 `local.properties`（已被 `.gitignore` 忽略），写入你的 SDK 路径：
   ```properties
   sdk.dir=D:\android-tools\sdk
   ```
3. 运行本地 JVM 单元测试（JUnit 4，不需要连接手机）：
   ```powershell
   gradle testDebugUnitTest
   ```
   覆盖 `PaymentParserTest`（支付解析/分类/去重）、`VoiceTemplateTest`（台词模板/跨午夜免打扰/触发场景过滤）、`BackupCodecTest`（CSV BOM 与转义/JSON 全字段 round-trip/旧版备份兼容）。
4. 编译与检查：
   ```powershell
   gradle assembleDebug
   gradle assembleRelease lintVitalRelease
   # Debug 产物位于 app\build\outputs\apk\debug\app-debug.apk
   ```
5. 连接手机（开启 USB 调试）直接安装：
   ```powershell
   gradle installDebug
   ```

## 国产机保活与权限设置说明

纯离线 App 不会通过厂商推送通道唤醒，自动记账依赖系统让通知监听/无障碍服务在后台活着。**国产 ROM（MIUI/澎湃 OS、HarmonyOS/EMUI、ColorOS、OriginOS、MagicOS）对后台限制较激进，装好后建议按下面清单配好：**

1. **开启通知使用权（必开，方案 B 核心）**
   - 路径：系统设置 → 通知与控制中心（或「应用和通知」）→ **通知使用权 / 通知访问权限** → 勾选「星汐账本」。
   - App 掉线时会自动 `requestRebind`，但部分 ROM 仍需手动重新勾选一次授权。
2. **开启通知发送权限（Android 13+）**
   - 设置 → 应用 → 星汐账本 → 通知管理 → 允许通知（否则看不到入账撤销通知与前台守护状态）。
3. **按需开启「常驻轻保活守护」**
   - 在设置页打开常驻前台守护开关（`keepAliveForegroundEnabled`），状态栏会出现一条最低优先级的静默常驻通知；不需要时在设置里关掉即可。
4. **自启动与后台运行**
   - 小米 / 红米（MIUI、澎湃 OS）：应用信息 → 自启动 → **开启**；省电策略 → **无限制**；最近任务卡片下拉**加锁**。
   - 华为 / 荣耀（HarmonyOS、EMUI、MagicOS）：应用启动管理 → 星汐账本 → 关闭「自动管理」，手动开启**允许自启动、允许关联启动、允许后台活动**。
   - OPPO / 一加 / realme（ColorOS）：应用信息 → 耗电管理 → **允许后台运行**；开启自启动；最近任务加锁。
   - vivo / iQOO（OriginOS）：设置 → 电池 → 后台耗电管理 → 星汐账本 → **允许后台高耗电**；i 管家 → 自启动 → 允许。
5. **忽略电池优化**
   - 在 App 权限页发起系统弹窗（声明了 `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`），选择「允许」。
6. **无障碍保活（开启辅助引擎时）**
   - 小米/红米、ColorOS 等系统重启后可能自动关闭无障碍服务。发现支付成功页不再入账时，到「设置 → 无障碍 → 已下载的应用 → 星汐账本」重新打开。
   - 无障碍服务仅声明读取微信与支付宝界面（`packageNames` 白名单）。
7. **浮窗权限（仅切换到方案 A 时需要）**
   - 若使用「5 秒浮窗确认」模式，请允许「显示在其他应用上层」（`SYSTEM_ALERT_WINDOW`）。默认方案 B 不需要此权限。

## 数据安全与备份建议
- 换手机前，在「设置 → 本地离线备份与零联网声明」导出 **JSON 全量备份**（含皮肤配色、透明度、圆角、字体缩放、星尘与模糊参数等），传到新手机后从 JSON 恢复。
- 壁纸、头像与角色语音在 JSON 中记录的是**本机绝对文件路径**，跨设备恢复时账单、规则与配色都会还原，壁纸/头像会自动保留新手机本地已设置的文件（如有需要在新手机重新选一次）。
- 签名文件（`*.keystore`、`*.jks`）、`local.properties`、`build/` 与本地预览目录 `preview/` 已在 `.gitignore` 中排除，请不要提交到公开仓库。
