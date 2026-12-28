# 星汐账本（Meow Ledger）

一款纯离线、二次元陪伴风的 Android 自动记账 App。
包名：`com.starxi.meowledger` · 技术栈：Kotlin + Jetpack Compose + Room · 最低系统：Android 8.0（minSdk 26），targetSdk 35。

默认看板娘是「汐」，默认称呼你为「主人」，内置二次元陪伴语气、账本通知、语音播报与记账互动。

## 核心特性

### 1. 零联网、纯本地隐私
- **Manifest 层面硬性断网**：`AndroidManifest.xml` 使用 `tools:node="remove"` 显式移除 `android.permission.INTERNET` 与 `android.permission.ACCESS_NETWORK_STATE`，即使第三方依赖声明了联网权限，合并后的 APK 也不含任何联网权限。
- 所有账单流水、自定义分类规则、捕获日志全部存放在本机 **Room（SQLite）** 数据库中，没有任何云端同步或统计上报。
- 自定义壁纸、自定义头像、自定义语音包都拷贝到应用私有存储目录（`filesDir` 下）使用，由 `LocalAssetStorage` 管理，不外传、不读取相册公网内容。
- 备份完全由你主动发起：导出为 **JSON 全量备份**（含流水、自定义规则、皮肤配置）或 **带 UTF-8 BOM 的 CSV 表格**（Excel 直接双击打开不乱码），导入 JSON 即可无损恢复。

### 2. 微信 / 支付宝「通知 + 无障碍」双引擎
- **主引擎：通知监听（NotificationListenerService）**
  - 只处理微信（`com.tencent.mm`）与支付宝（`com.eg.android.AlipayGphone`）的支付类通知。
  - `PaymentParser` 提取付款金额、收支方向、商户名，自动过滤立减金/优惠券营销推送、普通聊天消息，以及余额宝/零钱通/提现等「内部资金划转」（避免把同一笔钱记两遍）。
- **补充引擎：无障碍服务（AccessibilityService）**
  - 在 `accessibility_service_config.xml` 中限定只监听微信与支付宝的包名，不读取其它 App 的界面。
  - 捕获支付完成页（含「支付成功 / 付款成功」锚点）的金额与商户，补齐未弹通知或通知被清掉的场景。
- **防重复入账（`DuplicateGuard`）**：双引擎同时触发时，按「渠道 + 收支 + 金额」在默认 15 秒窗口内去重；所有自动捕获都会写入 `capture_logs` 表，未命中或已忽略的条目可在捕获日志里回看原因。

### 3. 方案 B：静默入账 + 一键撤销（默认）
- 默认模式为 `AutoEntryMode.SILENT_NOTIFY`（方案 B）：识别到支付后**直接静默写入账本**，同时弹一条轻量本机通知告诉你「记了一笔」。
- 通知上带有**撤销 / 删除**按钮（由 `LedgerActionReceiver` 接收处理），误记时点一下即可撤掉，不打断你当前操作。
- 也保留方案 A `AutoEntryMode.FLOATING_CONFIRM`（浮窗 5 秒确认，`FloatingConfirmOverlay`），喜欢先看一眼再入账可自行在设置中切换。
- 自动过滤 0 元金额、营销推送与内部划转均可在设置里开关，月度预算（默认 2000 元）超支前给出提醒。

### 4. 自定义皮肤、壁纸与头像
- **四套内置配色预设（`SkinPreset`）**：
  - 星辰淡紫（星汐专属：奶白夜紫 + 桃粉/琥珀金异色点缀）
  - 樱花奶油（暖米白纸感 + 樱花粉轻手账）
  - 星海薄荷（冰蓝清透 + 珊瑚橘与翡翠绿）
  - 夜空霓虹（深空星辉 + 霓虹紫青高对比）
- **自由调色**：开启 `useCustomColors` 后可分别指定主色、支出色、收入色、浅色背景色、深色背景色五个 Hex 色值。
- **自定义背景与看板娘**：支持从本机相册导入壁纸（可调透明度 `wallpaperAlpha`）和自定义看板娘头像；可修改看板娘名字（默认「汐」）和对你的称呼（默认「主人」）。
- **明暗模式**：支持跟随系统 / 强制浅色 / 强制深色（`ThemeMode`），二次元陪伴模式（`animeCompanionMode`）可开关。

### 5. 离线 TTS、自定义语音包与语音速记
- **本机离线 TTS（`VoiceFeedbackManager`）**：直接调用手机系统自带的中文语音合成（`Locale.CHINA`），全程离线，不联网、不录音上传；支持调节音调（pitch）和语速（speed），支持试听。
- **自定义语音包（优先级：预算提醒音 > 收入音 > 支出音 > TTS）**：可以为支出、收入、超预算分别指定本机音频文件（例如自己录的或汐的语音片段），入账时用 `MediaPlayer` 播放，没设置音频且开启 TTS 时才走文字播报。
- **语音速记（`VoiceExpenseParser`）**：支持纯中文口语与阿拉伯数字混合记账——
  - 阿拉伯数字：`瑞幸咖啡 28.5`、`微信支付 19.9元`、`花了 1,234.56 元`
  - 中文口语数字：`午饭花了二十八块五`、`打车两百三`、`咖啡十九块九`、`八千五百元`、`冰棍三块五毛`
  - 自动识别收入（收到/工资/发薪/红包/退款/兼职/报销/进账等）与支出（默认）、渠道（微信/支付宝，未提及则记为手动记账）并归类，提取简洁商户/消费名。

## 本机构建与测试

### 环境要求
- JDK **17**（与 `sourceCompatibility` / `jvmTarget = 17` 对齐）
- Android SDK **35**（`compileSdk = 35`）与对应 Build-Tools
- 首次构建需要联网下载 Gradle 依赖（**仅构建阶段联网，打出来的 App 本身完全离线**）

### 步骤（Windows PowerShell 示例）
1. 克隆或解压工程到本地目录（如 `C:\Users\Lucia\Desktop\gemini\meow-ledger`）。
2. 在工程根目录创建 `local.properties`（已被 `.gitignore` 忽略），写入你的 SDK 路径：
   ```properties
   sdk.dir=C:\\Users\\Lucia\\AppData\\Local\\Android\\Sdk
   ```
   如果工程里没有 `gradlew` / `gradlew.bat` 包装脚本，先用本机已安装的 Gradle 执行一次 `gradle wrapper` 生成，或直接用 Android Studio（Ladybug 及以上版本）打开工程同步。
3. 运行单元测试（JUnit 4 本地单测，不需要连接手机）：
   ```powershell
   .\gradlew.bat testDebugUnitTest
   ```
4. 编译 Debug APK（release 构建目前默认复用 debug 签名便于本机直装）：
   ```powershell
   .\gradlew.bat assembleDebug
   # 产物位于 app\build\outputs\apk\debug\app-debug.apk
   ```
5. 连接手机（开启 USB 调试）直接安装：
   ```powershell
   .\gradlew.bat installDebug
   ```

## 国产机保活与权限设置说明

纯离线 App 不会通过推送通道唤醒，自动记账依赖系统让通知监听/无障碍服务在后台活着。**国产 ROM（MIUI/澎湃 OS、HarmonyOS/EMUI、ColorOS、OriginOS、MagicOS）对后台限制较激进，装好后请按下面清单一次性配好：**

1. **开启通知使用权（必开，方案 B 核心）**
   - 路径：系统设置 → 通知与控制中心（或「应用和通知」）→ **通知使用权 / 特殊应用权限 → 通知访问权限** → 勾选「星汐账本」。
   - 部分系统在该页面若搜不到 App，可在星汐账本设置页点「去开启通知监听」直接跳转。
2. **开启通知发送权限（Android 13+）**
   - 设置 → 应用 → 星汐账本 → 通知管理 → 允许通知（否则自动入账了你也看不到撤销通知）。
3. **自启动与后台运行**
   - 小米 / 红米（MIUI、澎湃 OS）：应用信息 → 自启动 → **开启**；省电策略 → **无限制**；在最近任务卡片下拉给星汐账本**加锁**。
   - 华为 / 荣耀（HarmonyOS、EMUI、MagicOS）：设置 → 电池 → 更多电池设置 → **休眠时始终保持网络连接**（本机不需要网络，但保持后台活跃相关项要允许）；应用启动管理 → 星汐账本 → 关闭「自动管理」，手动开启**允许自启动、允许关联启动、允许后台活动**。
   - OPPO / 一加 / realme（ColorOS）：应用信息 → 耗电管理 → **允许后台运行**（或「完全允许后台行为」）；开启自启动；最近任务加锁。
   - vivo / iQOO（OriginOS / Funtouch）：设置 → 电池 → 后台耗电管理 → 星汐账本 → **允许后台高耗电**；i 管家 → 应用管理 → 权限管理 → 自启动 → 允许。
4. **忽略电池优化**
   - App 内权限页可一键发起系统弹窗（声明了 `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`），请选「允许」。
5. **无障碍保活（开启方案 B 辅助引擎时）**
   - 小米/红米、ColorOS 等系统在重启或长时间不打开 App 后可能「自动关闭无障碍服务」。如果发现支付成功页不再入账，到「设置 → 无障碍 → 已下载的应用 → 星汐账本」重新打开一次开关，并打开 App 首页检查服务在线状态。
   - 无障碍服务仅声明读取微信与支付宝界面（`packageNames` 白名单），不要给「星汐账本」额外授予root 或 ADB 模拟点击权限。
6. **浮窗权限（仅切换到方案 A 时需要）**
   - 若使用「5 秒浮窗确认」模式，请在系统设置中允许星汐账本「显示在其他应用上层」（`SYSTEM_ALERT_WINDOW`）。默认方案 B 不需要此权限。
7. **MIUI 特殊提示**
   - 如果通知监听开启后仍偶发收不到微信回调，可尝试在「通知使用权」里先取消勾选再重新勾选，或重启一次手机（Android 系统会重新绑定监听服务）。

## 数据安全与备份建议
- 换手机前，在「设置 → 数据备份」导出 **JSON 备份文件**，通过 QQ/微信文件助手、数据线或 U 盘传到新手机导入。
- 导出时如果包含皮肤中的壁纸/头像路径，注意 JSON 记录的是**本机文件路径**；跨设备恢复时若新手机路径不同，重新在皮肤页选一次壁纸和头像即可，账单与规则不受影响。
- 签名文件（`*.keystore`、`*.jks`）与 `local.properties` 已在 `.gitignore` 中排除，请不要提交到公开仓库。
