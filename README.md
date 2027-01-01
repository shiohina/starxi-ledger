# 星汐账本（Meow Ledger）

> 由汐守护账本，由 Xi & Lan 一起造出来。

一款纯离线、二次元陪伴风的 Android 自动记账 App。
包名：`com.starxi.meowledger` · 当前版本：`1.4.0`（versionCode 17） · 技术栈：Kotlin + Jetpack Compose + Room · 最低系统：Android 8.0（minSdk 26），targetSdk 35。

默认看板娘是「汐」，默认称呼你为「主人」，内置二次元陪伴语气、账本通知、离线语音播报与角色原声语音包。

## 核心特性

### 1. 零联网、纯本地隐私
- **Manifest 层面硬性断网**：`AndroidManifest.xml` 使用 `tools:node="remove"` 显式移除 `android.permission.INTERNET` 与 `android.permission.ACCESS_NETWORK_STATE`，即使第三方依赖声明了联网权限，合并后的 APK 也不含任何联网权限（v1.1 新增的常驻前台守护同样零联网）。
- 所有账单流水、自定义分类规则、捕获日志全部存放在本机 **Room（SQLite）** 数据库中，没有任何云端同步或统计上报。
- 自定义壁纸、自定义头像、自定义角色语音包都拷贝到应用私有存储目录（`filesDir/custom_assets` 下）使用，由 `LocalAssetStorage` 管理，不外传。
- 备份完全由你主动发起：导出为 **JSON 全量备份**（含流水、自定义规则、完整皮肤配置）或 **带 UTF-8 BOM 的 CSV 表格**（Excel 直接双击打开不乱码），导入 JSON 即可恢复。

### 2. 微信 / 支付宝 / 云闪付 / 主流银行「通知 + 严格白名单无障碍」双引擎
- **主引擎：通知监听（NotificationListenerService）**
  - 支持微信官方支付通知（`微信支付 / 微信收款助手 / 服务通知 / 服务消息`）、支付宝（`com.eg.android.AlipayGphone`，含防营销误记过滤）、云闪付（`com.unionpay`），以及可选的**国内主流银行动账短信与官方 App 通知兜底**（工农中建交邮储招行平安浦发中信光大民生广发兴业及农商行）；自动展开 Android 折叠多行通知（`EXTRA_TEXT_LINES` / `EXTRA_MESSAGES`）防止连付漏单，并自动忽略普通微信私聊与群聊发言。
  - `PaymentParser` 最高优先级提取实付金额，精准区分硬营销/退款申请/花呗与信用卡还款（内部划转）与真实购物扣款（保护余额宝/零钱通直接购物与退款入账）；监听重连时仅补抓最近 15 分钟且晚于应用首次启用的活跃通知，绝不倒灌历史旧账。
- **补充引擎：严格页面白名单无障碍（AccessibilityService）**
  - 在 `accessibility_service_config.xml` 中限定只接收微信与支付宝包名，并在服务内部按**交易页面类名白名单**（含微信付款码/Kinda 结果页 `UIPageFragmentActivity`、LiteApp 透明收银台、转账、红包、群收款、扫码小程序及支付宝支付容器）才遍历节点树；日常聊天、公众号网页、朋友圈、历史账单列表与单笔账单详情页直接跳过，零节点遍历、省电防查杀。
  - 收银台退出补录严格区分「初始密码页」与「真实提交/生物识别态」，避免未付款手势返回误记支出；支持拆红包、待你收款确认入账、本人发起微信群收款（`PaylistAAUI`）累计水位线与通知协同防双记，以及拦截聚合码输金额页敲数字误记。
- **商户感知去重与安全全额退款冲销**：
  - `LedgerRepository` 使用协程 `Mutex` 串行落库：双引擎同金额 60 秒去重，同时放行 60 秒内**明确不同商户**的连续正式通知；银行卡兜底与微信/支付宝/云闪付 ±90 秒跨通道合并去重；
  - 收到全额退款/退回/过期退还通知时，仅在商户重合或目标为通用商户自动记录时抵消删除最近 30 天内对应原支出，绝不误删其他具名商家或手动账单（部分退款或未命中时回退记为「退款」收入）。
- **静默日志与可切换诊断模式**：捕获日志默认仅记录「已记账 / 退款冲销 / 已去重」，识别页提供默认关闭的「捕获诊断模式」开关按需排障。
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
  - `cardAlpha`（卡片不透明度，默认 `0.72`，支持 `20% ~ 100%`）
  - `cornerRadiusDp`（卡片圆角 dp，默认 `22`）
  - `fontScale`（全局字体缩放倍率，默认 `1.0`）
  - `stardustEnabled`（星尘漂浮特效开关，默认 `true`）
  - `wallpaperBlurDp`（壁纸背景模糊半径 dp，默认 `0`，清晰原图，支持 `0 ~ 16dp`）
- **自定义背景与看板娘**：支持从本机相册导入壁纸（可见度 `wallpaperAlpha` 默认 `0.72`，支持 `15% ~ 100%`）和自定义看板娘头像；可修改看板娘名字（默认「汐」）和对你的称呼（默认「主人」）。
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

### 6. 真保活与防无障碍掉线底层
- **首次启动权限引导与实时服务心跳看板**：逐项检测通知使用权、无障碍、电池白名单，并提供国产机自启动管理一键跳转。
- **通知监听自动重绑 + 开机恢复**：`AutoLedgerNotificationListener` 断连自动 `requestRebind(...)`，`BootKeepAliveReceiver` 在开机或覆盖升级后恢复本地守护。
- **默认开启静默前台守护（`KeepAliveForegroundService`）**：发送 `IMPORTANCE_MIN` 无声无震动低打扰常驻通知（随时可关），使用 `specialUse` 前台服务类型且零联网权限；无障碍服务采用后台单线程执行与页面白名单减负，被系统关闭时通过通知栏一键跳转重开。

## 本机构建与测试

### 环境要求
- JDK **17**（或 AGP 8.7 兼容的 JDK 21，`sourceCompatibility` / `jvmTarget` 为 17）
- Android SDK **35**（`compileSdk = 35`）
- 首次构建需要联网下载 Gradle 依赖（**仅构建阶段联网，打出来的 App 本身完全离线**）

### 步骤（Windows PowerShell 示例）
1. 克隆或解压工程到本地目录。
2. 在工程根目录创建 `local.properties`（已被 `.gitignore` 忽略），写入你的 Android SDK 路径：
   ```properties
   sdk.dir=<你的 Android SDK 路径>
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
   # 注：当前 release 构建默认复用本地 debug 签名便于自用安装，正式分发请自行配置 release signingConfig
   ```
5. 连接手机（开启 USB 调试）直接安装：
   ```powershell
   gradle installDebug
   ```

## 后台保活与权限配置

### Android 13+ / 国产机「受限制的设置」解锁说明
通过 GitHub Release、微信/QQ 或浏览器直接安装 APK（非应用商店渠道）时，Android 13+ 系统会默认拦截「通知使用权」与「无障碍服务」，表现为开关置灰或提示「受限制的设置」：
1. 先在权限向导里尝试点开一次被拦权限（触发系统提示后，解锁入口才会出现）。
2. 在 App 权限向导顶部点「去解锁」（或长按桌面图标 → 应用信息），点击右上角 **三个点 `⋮` → 允许受限制的设置**，输入锁屏密码/验证指纹。
3. **vivo（OriginOS）**：若被「i管家」判定为风险应用并一刀切锁死权限，打开 **i管家 → 病毒查杀 / 风险管控中心 / 隔离箱** 将「星汐账本」解除管控或加入信任即可。
4. **华为 / 荣耀（HarmonyOS / MagicOS）**：若被纯净模式拦截，先在系统「设置 → 系统和更新 → 纯净模式」放行或临时关闭。

纯离线自动记账依赖系统允许通知监听 / 无障碍服务在后台运行，安装后可在 App 内的「设置 → 后台保活与权限」逐项检查并开启：

1. **通知使用权（必开，方案 B 核心）**：在系统「通知使用权 / 通知访问权限」中勾选「星汐账本」。服务异常断连时会自动调用 `requestRebind` 请求重连。
2. **通知发送权限（Android 13+）**：允许应用发送通知，用于展示入账撤销卡片与常驻保活状态。
3. **常驻轻保活守护（按需开启）**：在设置页开启 `KeepAliveForegroundService` 后会显示一条最低优先级的静默常驻通知，可显著降低后台被清理的概率；不需要时随时关闭。
4. **忽略电池优化 / 允许后台运行**：在权限页发起系统忽略电池优化弹窗，并按所用系统开启自启动与允许后台活动（必要时在最近任务中加锁）。
5. **无障碍服务（可选补漏引擎）**：仅声明监听微信与支付宝包名，用于捕获未弹通知的支付成功页。
6. **浮窗权限（仅方案 A 需要）**：切换为「5 秒浮窗确认」时需开启「显示在其他应用上层」，默认方案 B 无需此权限。

## 数据安全与备份建议
- 换手机前，在「设置 → 本地离线备份与零联网声明」导出 **JSON 全量备份**（含皮肤配色、透明度、圆角、字体缩放、星尘与模糊参数等），传到新手机后从 JSON 恢复。
- 壁纸、头像与角色语音在 JSON 中记录的是**本机绝对文件路径**，跨设备恢复时账单、规则与配色都会还原，壁纸/头像会自动保留新手机本地已设置的文件（如有需要在新手机重新选一次）。
- 签名文件（`*.keystore`、`*.jks`）、`local.properties`、`build/` 与本地预览目录 `preview/` 已在 `.gitignore` 中排除，请不要提交到公开仓库。

## 署名与许可

- **共同创作**：汐（Xi / UI 与二次元视觉、美术资源、架构与集成验收） & 澜（Lan / 支付解析、语音工作台、保活与数据层）
- **开源协议**：[MIT License](LICENSE)
