# WarpGo 1.0.6 — 现有项目审查报告

审查对象：附件 `base.apk`（SHA-256 `77a0fb8a…ddf1`，29,998,417 bytes，versionCode 6 / versionName 1.0.6）与公开源码仓库 `iknalos/WarpGo` 的 `v1.0.6` 标签。两者字节并非同一构建，但主业务流程一致；附件 APK 额外包含应用快捷方式与 WireGuard 1701 入口，升级时一并保留。

## 1. 技术栈

| 层 | 技术 | 版本/说明 |
|---|---|---|
| App | Android 原生，Kotlin + XML Since Views | AGP 8.7.2，Kotlin 1.9.24，Gradle 8.9 |
| SDK | compileSdk / targetSdk 35，minSdk 24 | Java 17 |
| 依赖 | AppCompat 1.7.0、Material 1.12.0、Lifecycle 2.8.3、Coroutines 1.8.1 | 未引入 Compose |
| 隧道核心 | Go + gomobile (`warpcore.aar`) | WireGuard via wireguard-go；MASQUE via usque |
| 原生库 | `libgojni.so` | arm64-v8a、x86_64 |
| 更新 | 抓取 GitHub Release 的 `latest.json` → 校验 SHA-256 → 系统安装器 | FileProvider authority `${applicationId}.updates` |

## 2. 现有功能清单与代码位置

| 功能 | 真实实现 | 位置 |
|---|---|---|
| 品牌与首页 | `activity_main.xml` 单页 | `app/src/main/res/layout/activity_main.xml` |
| Cloudflare WARP / 隧道 | `VpnService.Builder` 建接口，把 fd 交给 Go core | `WarpVpnService.kt` |
| 连接 / 断开 | `WarpManager.connect` / `disconnect`；状态每秒轮询，只有 `rx > 0` 才显示 Connected | `WarpManager.kt`、`MainActivity.kt::refreshState` |
| 无限限制模式 | 源码与 APK 均无对应实现；用户已说明忽略 | — |
| Auto 自动测试 | 顺序探测 6 种 WARP 路由，首个 DNS 往返成功的模式才连接 | `MainActivity.kt::runTests`、`Mode.autoOrder` |
| WireGuard 4500 / 2408 / 500 / 1701 | 同一 WireGuard 引擎，仅目标 UDP 端口不同；1701 为附件 APK 增量 | `Mode.kt`、`WarpVpnService.kt` |
| MASQUE HTTP/3、HTTP/2 | 两个独立 usque 配置；HTTP/2 使用 TCP 443 | `Mode.kt`、`WarpVpnService.kt`、`core/warpcore/tunnel.go` |
| Test every option | 顺序执行全部 6 项，结果写入列表 | `MainActivity.kt::runTests(connect=false)` |
| Reset WARP account | 清空 `warp_reg` SharedPreferences；下次自动注册/使用内置账户 | `WarpManager.resetRegistration` |
| 账户与配置 | WireGuard 与 MASQUE 账户 JSON 存入私有 `warp_reg`；构建期可注入预注册账户 | `WarpManager.kt`、`BuildConfig` |
| 网络记忆 | 以网络类型+DNS+搜索域生成 key，记住上次可用模式 | `WarpManager.networkKey/remember` |
| 应用内更新 | `latest.json` + SHA-256 + FileProvider | `update/Updater.kt` |
| 日志 | Go 环形日志，App 内只读查看/复制 | `core/warpcore/logs.go`、`MainActivity.showLog` |
| 快捷方式（仅 APK） | 桌面固定 `on vpn` / `off vpn` 快捷方式；`OnVpnActivity` 固定走 MASQUE H3 | `ShortcutHelper.kt`、`OnVpnActivity.kt`、`OffVpnActivity.kt` |

## 3. 项目结构（基线）

```
WarpGo/
├─ app/src/main/java/com/iknalos/warpgo/
│  ├─ MainActivity.kt        # 单页 UI、Auto 测试编排、更新
│  ├─ Mode.kt                # 6 种真实 WARP 路由
│  ├─ WarpManager.kt         # 账户、探测、网络记忆、状态
│  ├─ WarpVpnService.kt      # VpnService fd 所有权
│  ├─ update/Updater.kt      # 更新下载与验证
│  └─ res/layout/activity_main.xml
├─ core/warpcore/            # Go: account/probe/tunnel/tundev/logs
└─ app/libs/warpcore.aar     # CI 产物，源码仓库中不在 Git 内
```

## 4. 核心约束与风险

1. **WARP 不等于地理节点**：WARP 自动选择 Cloudflare 边缘，无法通过现有 API 指定某个国家/城市固定出口。升级必须将内置 WARP 与第三方节点目录分开，不能把 WARP 模式、Cloudflare 数据中心 IP 或国家列表伪装成地理节点。
2. **Go 核心不可改写行为**：fd 交给 Go 后由核心关闭；WireGuard 固定 Cloudflare 对端公钥和入口，MASQUE 使用注册时下发的 endpoint。任何第三方节点连接都必须经独立 Provider Adapter，不修改现有 WARP 路由、DNS、MTU、权限或密钥管理。
3. **“已连接”判定**：UI 不能仅凭 handshake 显示成功。现有实现以 `rx > 0` 判定，node 切换流程也必须等待真实流量或明确失败。
4. **凭据**：基线 APK 内置预注册 WARP 账户（WireGuard 私钥、MASQUE 配置）。这些值不得进入版本库、日志、UI 或报告；本地构建使用被 `.gitignore` 排除的 `secrets.env` 注入。第三方节点密钥应入 Android Keystore 加密存储。
5. **单页编排**：原 `MainActivity` 同时承担页面、探测与更新。升级时应把连接编排移入控制器，保留所有旧入口和并发保护，避免动画阻塞网络线程。
6. **屏幕与状态栏**：新 UI 采用 edge-to-edge 与悬浮导航；需要处理 insets、RTL、键盘与底部安全区。
7. **签名**：附件 APK 的发布私钥不在仓库中。0.1.0 发布版使用新的签名密钥；在原设备上需先卸载 v1 才能安装。内置 WARP 账户可随构建保留，但系统级 SharedPreferences 不保证跨签名迁移。

## 5. 阶段 1 结论

基线为可构建的原生 Android 工程。升级采用 Kotlin + 原生 View 继续开发，不迁移框架；保留 `core/`、`WarpVpnService`、`WarpManager` 的 WARP 路径。新增四页导航、Liquid Glass 视觉层、18 语言、3 主题、地理目录与 Node Provider 抽象。旧功能全部有迁移落点，未发现必须删除或模拟的旧能力。
