# WarpGo 2.0 — 实现说明

## 1. 保留与迁移映射

| v1.0.6 能力 | v2.0 落点 | 处理方式 |
|---|---|---|
| WARP 账户注册/使用 | `WarpManager.kt` | 原文件保留；`warp_reg` 键不变；构建期内置账户由被忽略的 `secrets.env` 注入 |
| Go 隧道、fd 所有权、MTU/DNS/路由 | `core/warpcore/*`、`WarpVpnService.kt` | 未改动；AAR 直接使用 v1.0.6 APK 中同一套 `libgojni.so` 与 Go 绑定类 |
| 六种真实 WARP 路由 | `Mode.kt` | 保留 4500/2408/500、MASQUE H3/H2，另保留附件 APK 的 WG 1701 |
| Auto：顺序探真实数据 | `TunnelController.startAuto` + `WarpManager.probe` | 先用网络记忆模式，再 WG4500/WG2408/WG500/MASQUE H3/MASQUE H2/WG1701；首条 `ok` 才连接 |
| Test every option | `TunnelController.startAllTests` | 在 IO 线程串行执行全部六项，结果快照更新到 Network 页面 |
| Reset WARP account | Network / Settings | 先确认；连接中拒绝重置，避免破坏活动隧道 |
| 日志 | Network / Settings | 保留引擎日志只读、复制 |
| 应用内更新 | Settings → Updates | 保留 `Updater` 下载、SHA-256 校验、FileProvider 安装；更新状态缓存并限频 |
| 快捷方式 on/off | `ShortcutHelper.kt`、`OnVpnActivity.kt`、`OffVpnActivity.kt` | 保留；on 仍走 MASQUE H3，off 断开 |
| 旧单页 UI | 四页 Fragment 宿主 | UI 重写，业务动作抽到 `TunnelController` |

`TunnelController` 用单飞 `AtomicBoolean` 串行化 Auto/全量探测；探针与连接启动不在主线程执行；UI 只读不可变快照。`refresh()` 用 `rx > 0` 区分“已连接”和“握手/隧道已起但无回程”，与原版一致。

## 2. Liquid Glass 视觉系统

- `LiquidBackgroundView`：浅色/深色各自的渐变与环境光径向光斑，静态绘制，不增加每帧渲染成本。
- `GlassDrawable`：圆角裁剪、上下渐变半透明填充、顶部高光带、细渐变描边；`RoundRect Outline` 与 elevation 负责系统阴影。
- `GlassCardView`、`GlassButton`、`GlassEditText`、`glassRow`、`pillLabel`、`sectionTitle`：全软件统一组件。
- `ConnectionOrbView`：Canvas 绘制的玻璃状态球，连接中/测试中显示**不定进度**的脉冲弧，不伪造百分比；状态只来自控制器快照。
- `DynamicIslandView`：应用内悬浮胶囊，默认 48dp 高；点击展开为节点/位置/流量详情；宽度、高度、详情透明度用减速动画；不使用系统悬浮窗。
- `BottomNavView`：四目的地悬浮玻璃导航；选中项有独立玻璃底座、图标缩放、色彩与字重变化；RTL 自动反向。
- 所有按钮具备圆角、渐变、描边、按下 0.97 缩放与禁用透明度；触控目标至少 44dp。
- 所有页面处理 edge-to-edge insets：状态栏、手势条、IME。键盘弹出时底栏隐藏、内容缩进。

## 3. 页面

1. **Home**：品牌、状态球、真实连接状态/详情、主连接按钮、VPN 权限提示、节点目录快捷入口、真实路由信息卡。连接/断开、Auto/指定模式由 `MainActivity` 统一请求 VPN 权限。
2. **Global nodes**：搜索（国家/地区/城市/节点）、六种筛选、真实延迟排序、真实 GeoNames 三层树（懒展开）、内置 WARP 独立条目（不混入国家节点）、Provider 导入、收藏、节点详情、备用节点管理。
3. **Network & diagnostics**：Auto + 六条真实路由、Test every option、Reset WARP account、真实诊断值、探测结果、引擎日志。
4. **Settings**：浅色/深色/跟随系统、18 语言、自动故障切换、收藏入口、节点 Provider/导入、WARP 重置、日志、更新、快捷方式说明、关于。

## 4. 节点与数据

- `GeoCatalog` 启动时解析 `geo_catalog.json`（252 国家/地区、2,798 一级行政区、34,313 城市），数据源为 GeoNames。国家显示名用 Android ICU 按当前 App 语言显示，找不到时回退 GeoNames 英文名；旗帜由 ISO 代码转区域指示符生成。
- `NodeRepository` 只存导入的 Provider 节点元数据；国家/地区/城市树从地理目录与导入节点合并，允许 Provider 使用 GeoNames 未收录的 Region/City 名称。
- `NodeCatalogParser` 严格校验 `warpgo.nodes.v1`：schema、Provider id、节点 id 唯一性、ISO 国家、`host:port`/IPv6 格式、字段长度、上限 20,000 节点。文件的 `status`/`latencyMs` 不被采信。
- `CredentialVault` 将 `config`/`authToken` 与元数据分离，使用 AndroidKeyStore 中不可导出的 AES-256-GCM 密钥加密后写入应用私有偏好；导入文件、UI、日志均不输出敏感配置。
- `NodeRepository` 的搜索/筛选为纯内存列表；默认只渲染已展开层，导入 8,000 节点时不会一次性生成 8,000 行。
- `NodeSwitcher` 使用 `Mutex.tryLock()` 防重入；成功仅由 Adapter 的 `ProviderResult.ok` 确认；失败回退逐备用节点记录；失败后返回真实断开状态。

## 5. 国际化与主题

- 18 种语言：zh-CN、zh-TW、en、ja、ko、fr、de、es、pt、ru、ar、hi、id、tr、it、nl、th、vi。
- 英文源表 `i18n/en.json`，每语言完整 256 键；资源文件由同一表生成。`LocalizationCompletenessTest` 与 `scripts/verify_project.py` 校验键集合、非空和格式占位符。
- 使用 AppCompat per-app locales；`AppCompatDelegate.setApplicationLocales` 触发 Activity 重建，无需杀进程；低级 API 的持久化由 `AppLocalesMetadataHolderService` + `autoStoreLocales=true` 提供；API 33+ 同时提供 `locales_config.xml`。
- RTL 由 Android 布局方向 + `Start/End` padding、相对布局与 auto-mirrored 箭头处理；`ar` 截图通过 Robolectric RTL qualifier 验证。
- 主题通过 `AppCompatDelegate.setDefaultNightMode` 实现并持久化；系统明暗切换由 AppCompat 跟随。浅色/深色各有独立颜色令牌、玻璃填充和阴影，不做颜色反转。

## 6. 安全与凭据

- 不新增敏感权限；Manifest 仍只有 INTERNET、ACCESS_NETWORK_STATE、REQUEST_INSTALL_PACKAGES。
- Node Provider 凭据不写日志、不进节点元数据 JSON、不进 UI。
- 版本库不含 WARP 内置账户值；本构建通过被忽略的 `secrets.env` 注入，与基线 APK 一致。
- 构建产物签名：本地 v2 发布密钥存放于 `WarpGo-release/signing/`（仓库外）；`signing-cert.sha256` 只保存公开 SHA-256。
