# WarpGo

[English](README.md) · [简体中文](README.zh-CN.md)

WarpGo 是一个 Android 平台的 Cloudflare WARP 客户端。界面使用原生 Kotlin，隧道核心使用 Go（通过 gomobile 构建）。支持 Cloudflare 的 WireGuard 和 MASQUE HTTPS 路线，包含 Auto 探测与网络诊断。

> **非官方客户端。** WarpGo 与 Cloudflare, Inc. 没有关联，也未获得其认可或赞助。Cloudflare、Cloudflare WARP 和 1.1.1.1 是 Cloudflare, Inc. 的商标。使用这些服务的具体规则以 Cloudflare 的条款为准。

发布包见 [GitHub Releases](https://github.com/DYbaiyun/WarpGo/releases)。

## 0.1.0 版本包含的内容

- 一键连接 WARP，保留原始 Go 核心：WireGuard 4500/2408/500/1701、MASQUE HTTPS（HTTP/3 与 HTTP/2），以及使用真实数据探测的 Auto 模式。
- 四个原生页面：首页、全球节点、网络与诊断、设置。
- Liquid Glass 界面，支持浅色、深色、跟随系统三种主题；应用内的灵动岛会跟随真实隧道状态。
- 18 种语言，支持应用内切换语言和 RTL。
- 真实 GeoNames 地理目录（252 个国家、2,798 个一级行政区、34,313 个城市，CC BY 4.0），支持搜索、筛选、收藏、懒展开、备用关系和节点详情。
- 面向真实服务商的节点架构：NodeProviderAdapter、凭据加密存储、节点仓库、切换互斥、健康检查和备用节点关系。
- 保留原有 WARP 账户、Auto、Test every option、重置、日志、快捷方式和签名校验的应用内更新流程。

### 节点目录不宣称的内容

WARP 由 Cloudflare 自动选择边缘出口。本项目不内置任何第三方 VPN 服务器，也不会把国家或城市列表伪装成可用节点。

- 全球节点页初始状态是 **0 个已验证的第三方节点**。
- 导入的节点会显示为 **Unverified / Untested**，直到真实服务商验证。
- 项目没有接入实时服务商 API（包括服务地址、认证、协议、在线状态和延迟）。在接入 live adapter 之前，第三方节点切换保持禁用。
- WarpGo **不**实现 VMess、VLESS、Trojan、Shadowsocks 或 v2ray/Xray 引擎。v2rayNG 的节点导出不是 WarpGo 的隧道配置。
- 国家/城市名称只代表地理信息，不代表该地区一定有服务器。

## 架构

```
app/src/main/java/com/iknalos/warpgo/
├─ MainActivity.kt              # 四页宿主、Insets、导航、VPN 权限、更新检查
├─ WarpManager.kt               # WARP 账户、探测、隧道控制
├─ WarpVpnService.kt            # Android VpnService 与 Go fd 交接
├─ core/TunnelController.kt     # UI 快照与串行 Auto/测试操作
├─ ui/                          # Liquid Glass 组件、导航、灵动岛、四个页面
├─ vpn/                         # 地理目录、节点仓库、Provider 适配器、凭据库、切换器
├─ Mode.kt                      # WARP 路由
└─ update/Updater.kt            # SHA-256 校验的应用内更新
app/src/main/assets/geo/geo_catalog.json   # GeoNames 派生地理目录（不含服务器）
core/                            # Go 隧道核心，构建为 app/libs/warpcore.aar
```

更多技术文档：[项目审查](docs/01-project-audit.md) · [节点架构](docs/02-node-architecture.md) · [实现说明](docs/03-implementation.md) · [测试](docs/04-test-report.md) · [验收](docs/05-acceptance.md) · [Provider 接入](docs/06-provider-integration.md)。

## 环境要求与构建

需要 JDK 17、Android SDK platform 35 和 build-tools 35、Gradle 8.9（已包含 wrapper）、Go 1.26.3、Android NDK 27.2.12479018 和 gomobile。

隧道 AAR 由 CI 从源码构建，不提交到 Git：

```bash
cd core
go install golang.org/x/mobile/cmd/gomobile golang.org/x/mobile/cmd/gobind
gomobile init

export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.2.12479018"
gomobile bind \
  -target=android/arm64,android/amd64 \
  -androidapi 24 \
  -javapkg com.iknalos.warpgo \
  -ldflags="-s -w" \
  -o ../app/libs/warpcore.aar ./warpcore
cd ..

./gradlew testDebugUnitTest
./gradlew assembleRelease
```

使用私有 keystore 构建发布包（项目使用的 alias 是 `warpgo`）：

```bash
export SIGNING_KEYSTORE=/absolute/path/to/warpgo-release.p12
export SIGNING_PASSWORD='...'
./gradlew assembleRelease
```

未设置 `SIGNING_KEYSTORE` 的本地构建会退回 Android 调试签名，只能用于开发。

WARP 账户配置是可选环境变量。如果设置了 `WARP_PRIVATE_KEY`、`WARP_ADDRESS_V6`、`WARP_MASQUE_CONFIG`，这些值会被编译进 BuildConfig，并可从 APK 中被提取。公开构建不设置这些变量，应用会在首次连接时自行注册 WARP 账户。不要把这些值提交到 Git。

在 arm64 Linux 主机上，Google Maven 的 AAPT2 是 x86_64 架构。需要使用本机的 wrapper，例如 `-Pandroid.aapt2FromMavenOverride=/opt/termux-aapt/bin/aapt2`。

常用检查：

```bash
python3 scripts/verify_project.py          # 语言、地理目录、无内置 Provider 节点
./gradlew testDebugUnitTest                 # JVM + Robolectric 测试
```

## 测试与已知限制

- 35 个 JVM/Robolectric 测试覆盖语言完整性、节点解析、8,000 节点导入、切换行为、搜索/懒展开交互、语言/主题偏好以及原生 Android 视图渲染。
- `go test ./...` 覆盖保留的 Go 核心。
- `app/src/androidTest/.../TunnelTest.kt` 中的模拟器测试会验证真实 WARP 流量；项目会编译它，但需要具备可用 VPN 路径的设备或模拟器运行。
- 第三方实时 Provider 集成尚未交付。
- 真实设备上的 VPN 路径未在这个开发容器中执行，详见 [docs/04-test-report.md](docs/04-test-report.md)。

## 发布与签名

推送匹配 `v*` 的标签时，GitHub Actions 会构建并签名发布包。工作流会：

1. 运行 Go vet/tests，并用 gomobile 构建 AAR；
2. 运行 JVM/Robolectric 测试；
3. 使用 GitHub Actions Secrets 中的 `SIGNING_KEYSTORE_B64` 和 `SIGNING_PASSWORD` 构建签名 APK；
4. 将签名证书与 `signing-cert.sha256` 对比；
5. 把 `WarpGo-<version>.apk`、`WarpGo-<version>.apk.sha256`、`WarpGo-<version>-source.tar.gz`、`WarpGo-<version>-source.tar.gz.sha256` 和 `latest.json` 上传到 GitHub Release。源码归档由发布标签对应的 Git 跟踪文件生成。

签名私钥和密码必须保存在仓库之外。创建密钥：

```bash
keytool -genkeypair -v \
  -storetype PKCS12 \
  -keystore warpgo-release.p12 \
  -alias warpgo \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000
```

Base64 编码后填入 GitHub Secrets：

```bash
base64 -w0 warpgo-release.p12 > warpgo-release.p12.b64
# 把 warpgo-release.p12.b64 的内容填入 SIGNING_KEYSTORE_B64
# 把 keystore 密码填入 SIGNING_PASSWORD
```

版本号统一存放在 `version.properties`，发布标签必须与其 `versionName` 一致。应用内更新从最新 GitHub Release 的 `latest.json` 读取信息，下载后校验 APK 的 SHA-256，并要求更新包使用同一签名密钥。用其他密钥签名的旧 WarpGo 构建需要先卸载，才能安装 0.1.0；Android 不会跨签名密钥更新。

## 许可证

WarpGo 以 [MIT License](LICENSE) 发布。第三方组件和数据保留各自许可证，详见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。地理数据包含来自 [GeoNames](https://www.geonames.org/) 的 CC BY 4.0 内容，应用内“关于”页面也保留了署名。

WARP Go 核心和最初的 Android 客户端来自 [iknalos/WarpGo](https://github.com/iknalos/WarpGo)。本仓库是后续的非官方发布版本，独立维护，与 Cloudflare 没有关联。
