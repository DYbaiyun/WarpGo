# WarpGo 0.1.0 — 测试与验证报告

执行环境：Linux aarch64 容器，JDK 17，Android SDK 35 / build-tools 35，Gradle 8.9（wrapper），Robolectric 4.18.1（native graphics 1.0.20），无 Android 设备或硬件加速模拟器。

## 1. 结果汇总

| 检查 | 结果 |
|---|---|
| 离线项目检查 `python3 scripts/verify_project.py` | 通过：18 语言、每语言 256 个 UI 字符串、252 国家/2,798 地区/34,313 城市、无内置 Provider 节点 |
| JVM + Robolectric 单元/交互/渲染测试 | **35 / 35 通过，0 failure，0 error** |
| Go 核心测试（在 Go 构建检查步骤中执行） | `go test ./...` 通过（WireGuard/MASQUE 核心未改） |
| Debug Android 仪器测试源码编译 | `compileDebugAndroidTestKotlin` 成功 |
| 签名 Release 构建 | `./gradlew assembleRelease` 成功（0.1.0 / 1） |
| GitHub Actions 私有仓库验证 | [run 52089777997](https://github.com/DYbaiyun/WarpGo/actions/runs/52089777997) 成功：Go core 从源码经 gomobile 构建 AAR，Gradle 单元测试任务通过，APK 签名证书与 `signing-cert.sha256` 一致；签名 APK SHA-256 为 `5181ceba…d28b601`；未打标签，Release job 按预期跳过 |
| APK 签名验证 | APK Signature Scheme v2 有效；证书 SHA-256 `defb8cf2…04f8` |
| GitHub Release v0.1.0 | [tag workflow run 52093537236](https://github.com/DYbaiyun/WarpGo/actions/runs/52093537236) 成功；Release 资产含 APK、APK SHA256、源码归档、源码 SHA256 和 `latest.json`；仓库已公开 |
| 真机 / 模拟器 WARP 流量测试 | **未执行**（无可用设备/模拟器；CI `TunnelTest` 已更新并编译） |
| 真实第三方 Provider 切换/状态/延迟 | **未执行**（未提供真实 Provider API） |

## 2. 35 个测试的分布

| 测试类 | 数量 | 覆盖 |
|---|---:|---|
| `LocalizationCompletenessTest` | 1 | 17 个翻译目录与英文基准键集合一致、无空值、`%1$s`/`%1$d`/`%%` 占位符一致 |
| `GeoCatalogTest` | 1 | GeoNames 结构的解析、搜索归一化 |
| `NodeCatalogParserTest` | 7 | `warpgo.nodes.v1` schema、未知国家、重复 id、非法 endpoint、保留 provider id、密钥剥离、IPv6 endpoint |
| `NodeRepositoryTest` | 5 | 导入、收藏、备用关系、替换 Provider、只允许同 Provider 备用、移除清理、**8,000 节点导入**（Robolectric 下约 8.9s） |
| `NodeSwitcherTest` | 5 | 切换成功、主节点失败后备用、禁用自动回退、无 live Adapter 拒绝、并发切换拒绝 |
| `NodesInteractionTest` | 2 | 国家→地区→城市→节点懒展开/折叠行数变化；节点名搜索只返回匹配节点行 |
| `ScreenshotRenderTest` | 12 | Robolectric 原生 Android 图形后端对真实 Activity 视图树做测量/布局/绘制：Home 浅色/深色/中文/阿拉伯 RTL、Nodes 默认/日文/导入节点搜索、Network、Settings 浅色/深色/德文、动态岛展开 |
| `UiPreferencesTest` | 2 | AppCompat per-app locale（Robolectric API 32 的 AppCompat 存储路径）：切到 ja 后运行中的 Activity `getString` 为日文；深色主题持久化并使 `uiMode` 为 NIGHT_YES |

执行命令：

```bash
source build-env.sh
./gradlew clean testDebugUnitTest --no-daemon -Pandroid.aapt2FromMavenOverride=$AAPT2_OVERRIDE
./gradlew compileDebugAndroidTestKotlin --no-daemon -Pandroid.aapt2FromMavenOverride=$AAPT2_OVERRIDE
python3 scripts/verify_project.py
```

`clean` 是必要的：两个 Gradle 构建并行运行后曾出现 Kotlin 增量编译缓存导致的假性 unresolved reference；顺序 clean 构建后 35 个测试全部通过。

语言切换测试在 Robolectric API 32 上验证 AppCompat 自己的 per-app locale 路径；API 33+ 上 AppCompat 会改走系统 `LocaleManager`，Robolectric 4.18.1 没有复现该平台路径，因此 Android 13+ 的系统 per-app locale 需要通过 `locales_config.xml` 的真机检查确认。这不影响已通过的 API 32 路径与 17 种语言资源完整性检查。

## 3. 截图（真实 Activity 视图树）

所有截图位于 [screenshots/](screenshots/)，分辨率为 1080 × 2412（对应 360dp × 804dp @3x）。它们由 `ScreenshotRenderTest` 调用 `Robolectric.buildActivity(MainActivity).setup()` 后，对 `decorView` 下的真实 View 树执行 measure/layout/draw 生成；**不是**重新手绘的 HTML 设计稿。

| 文件 | 覆盖 |
|---|---|
| `home_light.png` / `home_dark.png` | 首页浅/深主题、玻璃卡片、状态球、悬浮岛、快捷节点入口 |
| `home_zh_CN.png` | 简体中文；验证“自动”“流量”“节点目录”等术语 |
| `home_ar_rtl.png` | 阿拉伯语 + RTL；导航反向、Start/End 对齐 |
| `nodes_light.png` / `nodes_ja.png` | 国家目录、Provider 导入提示、内置 WARP 独立条目、日文长文案 |
| `nodes_imported_search.png` | 测试夹具导入 3 个节点后的国家/地区/城市/节点搜索结果；节点明确显示 `Unverified / Untested` |
| `network_light.png` | 六种 WARP 路由、Auto、真实诊断与测试入口 |
| `settings_light.png` / `settings_dark.png` / `settings_de.png` | 主题/语言/节点设置；深色材质与德语长文本 |
| `island_expanded_light.png` | 灵动岛展开后的真实节点/位置/流量数据 |

### 视觉核验中发现并已修正的问题

- 自动翻译把英文 “Auto” 译成“汽车/汽车”类名词 → 全部 17 语言改写为“自动/Авто/자동/...”等正确模式名；交通/延迟/引擎日志/浅色主题等歧义词也一并修正。
- 德语 “Systemeinstellung” 在分段按钮中断词 → 改为 “System”。
- Provider 导入说明右侧被按钮挤到截断 → 改为标题+按钮在上、说明全宽在下。
- 内置 WARP 条目副标题截断 → 删除冗余状态行，状态只放胶囊。
- Settings 动态副标题起初为空 → `glassRow` 为空白占位也创建副标题 TextView，异步计数后更新。
- 半透明详情卡在纯白背景下底字透出 → 弹窗使用更不透明的 `modalDrawable`，普通列表保留玻璃透明度。
- 底部导航出现系统滚动条 → ScrollView/RecyclerView 关闭滚动条绘制。
- 搜索单字母会返回大量城市 → 地区/城市文本匹配要求至少 2 个字符；节点名仍可单字符搜索。

## 4. 未运行的真实设备测试

`app/src/androidTest/java/com/iknalos/warpgo/TunnelTest.kt`（可配合 `ci/device-test.sh` 在 Android 14 模拟器执行；当前发布 workflow 未执行这一步）包含：

- 六种 WARP 选项逐一做真实 DNS 往返；
- WireGuard 4500 与 MASQUE H3 通过设备自带 ping 验证流量；
- 首页入口触发 Auto，并等待真实 `rx > 0`；
- 网络页触发 Test every option，并等待六项结果。

这些测试在本次容器中没有执行：`/dev/kvm` 不存在，SDK 的 emulator 包在该 arm64 主机上不可用。**因此本报告不把 WARP 端到端连接、切换或真机启动宣称为“已设备测试通过”。**

## 5. Release 产物校验

```text
file:    WarpGo-0.1.0.apk
size:    31,041,516 bytes
sha256:  5c06834a4d60ddc2398c3b0591ca3271941aa455e6b3eb30a42d13fc44d497bd
source:  WarpGo-0.1.0-source.tar.gz
source_sha256: 3423e8896eee7447dd1d45f9fe5fd57bc58fb8c0a438de61e1de02e6de9bc9bc
signer:  CN=WarpGo, OU=Mobile, O=DYbaiyun, L=Local, ST=Local, C=CN
cert:    defb8cf2e469d6559b22cac601be34098961236a8880ec2284814edad5c704f8
schemes: APK Signature Scheme v2 = true
```

Release 包副本位于仓库外 `../WarpGo-release/v0.1.0/WarpGo-0.1.0.apk`；签名私钥与口令位于 `../WarpGo-release/signing/`（未进 Git）。前期内部 2.0.0 测试包和上游 v1 APK 都由另一把私钥签名，需要先在设备上卸载，才能安装 0.1.0。
