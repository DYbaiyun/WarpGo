# 阶段 2 — 全球节点系统架构

## 1. 能力边界

- **内置 WARP**：由 `WarpManager`/`WarpVpnService`/Go core 提供，只能选择连接协议与端口（Auto、WireGuard 4500/2408/500/1701、MASQUE H3/H2）。它没有“国家/城市节点”API。UI 中单独列为“Cloudflare WARP · built-in”，不进入国家节点计数。
- **第三方节点**：必须由有真实服务地址、授权与配置来源的 Provider 提供。当前项目不包含这样的服务，因此不生成任何虚构服务器、IP、端口、密钥、延迟或在线状态。

## 2. 模块边界

| 模块 | 职责 | 位置 |
|---|---|---|
| VPN Core | 保留 Go 隧道、VpnService fd、账户与模式 | `core/`、`WarpVpnService.kt` |
| Provider Adapter | 目录获取、配置获取、状态查询、延迟测试、连接/断开、切换 | `vpn/NodeProvider.kt` |
| Node Repository | 导入、缓存、搜索索引、收藏、备用关系 | `vpn/NodeRepository.kt` |
| Node Switcher | 单飞锁、真实切换、失败回退与结果 | `vpn/NodeSwitcher.kt` |
| Health Checker | 调用 Provider 的真实健康检查，不生成数值 | `vpn/HealthChecker.kt` |
| Geo Catalog | 真实国家/一级行政区/城市目录（GeoNames） | `assets/geo/geo_catalog.json` |
| Credential Vault | Android Keystore AES-GCM 加密节点敏感配置 | `vpn/CredentialVault.kt` |

## 3. Provider 接口（对实现的最小契约）

```kotlin
interface NodeProviderAdapter {
    val id: String
    val displayName: String
    val supportsGeoNodes: Boolean
    suspend fun fetchCatalog(): List<VpnNode>
    suspend fun fetchConfig(nodeId: String): NodeConfig?
    suspend fun queryStatus(nodeIds: List<String>): Map<String, NodeHealth>
    suspend fun measureLatency(nodeId: String): Long?
    suspend fun connect(context: Context, node: VpnNode): ProviderResult
    suspend fun disconnect(context: Context): ProviderResult
    suspend fun switchNode(context: Context, node: VpnNode): ProviderResult
}
```

- `CloudflareWarpProviderAdapter` 只登记“内置 WARP”这个非地理 Provider，`canConnect=false` 且不进入国家节点树；内置 WARP 仍由首页/网络页直接走 `TunnelController`。它不伪造地理出口。
- `ImportedCatalogProviderAdapter` 读取用户通过 SAF 导入的 `warpgo.nodes.v1` 目录，支持列表/收藏/备用关系；没有实际服务商的情况下 `canConnect=false`，节点详情禁用切换并显示“Provider 未接入”，不显示成功。
- 接入真实服务商时，新增一个独立 Adapter 即可；不得改动 WARP 核心和既有 `Mode` 列表。

## 4. 节点文件格式（warpgo.nodes.v1）

```json
{
  "schema": "warpgo.nodes.v1",
  "provider": {"id": "provider-slug", "name": "Provider display name"},
  "nodes": [{
    "id": "unique-within-provider",
    "name": "Tokyo-01",
    "countryCode": "JP",
    "regionCode": "JP-13",
    "city": "Tokyo",
    "protocol": "wireguard",
    "endpoint": "vpn.example.com:51820",
    "backupNodeIds": ["tokyo-02"],
    "config": {"privateKey": "…", "peerPublicKey": "…", "addressV4": "10.0.0.2/32"}
  }]
}
```

- 导入时严格校验 schema、provider id、节点 id、ISO 国家代码、endpoint 主机与端口。
- `config`/`authToken` 等敏感字段从元数据中剥离，使用 Android Keystore AES-GCM 加密存于私有文件。
- 文件的 `status`、`latencyMs` 字段不采信为已验证数据；状态必须由实际 Adapter 健康检查给出，没有结果时显示“未验证/未测试”。
- 备用关系可以由节点目录的 `backupNodeIds` 指定，也可在节点详情中手工维护。

## 5. 地理目录来源

- 国家：GeoNames `countryInfo.txt`（ISO-3166 双字母码）。
- 地区：GeoNames `admin1CodesASCII.txt`（一级行政区）。
- 城市：GeoNames `cities15000.zip`（人口 15,000 以上的城镇）。
- 许可证：GeoNames CC BY 4.0；App 内“关于”页面保留归属与说明。
- 这些是真实地理数据，不是可用 VPN 服务器。没有真实节点时，国家仍可展开看到真实地区/城市，但节点数为 0，界面明确显示“未连接 Provider”。

## 6. 切换状态机与并发

`NodeSwitcher` 用 `Mutex` 保证同一时间只有一个切换任务。流程：

1. 校验节点存在、Provider 支持实际连接；
2. 若已是当前节点且隧道正常，直接返回 alreadyConnected；
3. 若当前有连接，先请求断开并等待真实停止；失败则保留原状态并返回错误；
4. 调用 Provider 的 `switchNode` / 连接实现；
5. 等待真实隧道统计（running 且数据回流）后才把节点标为 connected；
6. 失败时按用户设置依次尝试备用节点；记录每一步结果；全部失败时显示真实断开/失败状态；
7. 整个流程可取消、不可重入，UI 只读取状态，不自行伪造成功。

## 7. 需要真实服务商才能完成的部分

- 8000+ 真实节点的目录同步、鉴权、签名、限流、缓存；
- 节点状态/延迟接口；
- 第三方协议连接配置与切换；
- 真实自动故障切换的端到端验证。

在未提供授权 Provider API 的前提下，交付范围是：真实地理目录、完整节点数据结构/导入/搜索/筛选/收藏/备用管理、Provider Adapter 接口与并发安全切换骨架，以及内置 WARP 的全部原功能。任何“全球节点已全部可用”的说法都不成立，最终报告会明确列出该限制。
