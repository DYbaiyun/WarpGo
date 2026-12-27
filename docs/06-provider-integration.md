# 真实节点服务商接入指南

## 1. 当前边界

WarpGo 自带的是 **Cloudflare WARP** 客户端能力。WARP 的 Auto / WireGuard 端口 / MASQUE 模式决定“怎样到达 Cloudflare”，并不等于“选择某个国家或城市的出口”。因此：

- 内置 WARP 在 Nodes 页作为独立条目展示，不进入国家节点计数，也不伪装为地理节点。
- 第三方 Provider 节点只能来自有授权、有真实服务地址和真实配置的导入/接口；仓库不预置任何节点。
- 现有 App **没有接入某个具体第三方服务商**。当前提供的是：
  - `warpgo.nodes.v1` 文件导入与严格校验；
  - Provider Adapter 接口与注册表；
  - 节点目录/地区/城市合并、搜索、筛选、收藏、备用关系；
  - Android Keystore 加密保存节点敏感配置；
  - 顺序切换、互斥锁、备用节点回退骨架；
  - 真实状态/延迟更新入口（Adapter 返回什么，UI 才显示什么）。

## 2. 接入真实服务商需要准备什么

至少需要以下任一种真实能力（具体字段按服务商 API 适配）：

1. **目录 API**：节点 id、名称、ISO 国家码、一级行政区、城市、协议、endpoint、是否启用。
2. **配置 API**：在用户授权下取得该节点的临时/短期连接配置（WireGuard 对端公钥、地址、DNS、PSK 等，或 OpenVPN/IPSec/自有协议配置）。
3. **状态 API**：节点可用/不可用、维护状态；不允许把“目录里有这个节点”当成“当前可用”。
4. **延迟/健康检查**：真实测量或服务商提供的真实延迟，必须注明测量时间与来源。
5. **连接/切换契约**：如何建立、断开、确认隧道已经承载流量；是否支持同时多个会话/节点。
6. **认证**：用户级 token / OAuth / 设备证书；不得把服务商长期密钥写进前端或仓库。

没有这些要素时，App 只显示“未验证 / 未测试”，不会编造在线状态或延迟。

## 3. Adapter 接口

文件：`app/src/main/java/com/iknalos/warpgo/vpn/NodeProvider.kt`

```kotlin
interface NodeProviderAdapter {
    val id: String
    val displayName: String
    val supportsGeographicNodes: Boolean
    val canConnect: Boolean

    suspend fun fetchCatalog(): List<VpnNode>
    suspend fun fetchConfig(nodeId: String): NodeConfig?
    suspend fun queryStatus(nodeIds: List<String>): Map<String, NodeHealthInfo>
    suspend fun measureLatency(nodeId: String): Long?
    suspend fun connect(context: Context, node: VpnNode): ProviderResult
    suspend fun disconnect(context: Context): ProviderResult
    suspend fun switchNode(context: Context, node: VpnNode): ProviderResult
}
```

约束：

- `supportsGeographicNodes=false` 的 Adapter（如内置 WARP）不参与国家节点。
- `canConnect=false` 时，节点详情中的切换按钮禁用并说明原因。
- `queryStatus` 对没有真实结果的节点返回 `UNKNOWN`，不要返回“可用”。
- `connect/switchNode/disconnect` 必须在**真实连接已建立/已断开**后才返回 `ok=true`；Adapters 对返回结果负责。
- `measureLatency` 没有真实结果时返回 `null`。
- `ProviderResult.message` 只用于诊断，UI 会与本地化前缀一起展示。

## 4. 接入步骤

1. 在 `vpn/` 新增 `YourProviderAdapter`，实现上述接口。API 调用使用 HTTPS，超时、分页、重试、缓存按服务商限制实现。
2. 把 `canConnect` 设为 `true`，并在 `connect()` 中创建真实隧道；如果连接基于自己的 `VpnService`，请明确它和 `WarpVpnService` 的互斥与权限流程。不要修改现有 WARP core。
3. 在 `ProviderRegistry.load()` 中按登录状态/用户配置注册该 Adapter，或在 Provider 管理页动态创建。每个 Provider id 只对应一个 Adapter。
4. 节点目录通过 Adapter 的 `fetchCatalog()` 加到 `NodeRepository`；或者让现有文件导入成为服务商“导出”流程的落地缓冲。
5. 在真实服务商环境中运行 `HealthChecker`，把 `queryStatus`/`measureLatency` 的真实结果缓存在内存中。当前 `HealthChecker` 只在 `canConnect=true` 时调用 Provider。
6. 用 `NodeSwitchController.switcher.switchTo(...)` 执行切换。当前 `NodeSwitcher` 的成功由 Adapter 返回；`MainActivity.requestNodeSwitch()` 已接入确认弹窗、VPN 权限和结果提示。
7. 在 UI 层为 Provider 提供开关/账号绑定页面（目前 Page 2 只有文件导入和适配器不可用说明）。账号 token 必须进入 Android Keystore 支持的安全存储，不应复用 `CredentialVault` 之外的不加密存储。

> 注意：`NodeSwitcher` 目前的 `isRunning` 默认回调仍读取 `WarpManager.stats()`（内置 WARP），因为尚无第三方 live Adapter。接入自有 `VpnService` 时，应改为注入 Provider 的真实运行状态，避免误判“当前有连接/没有连接”。

## 5. `warpgo.nodes.v1` 导入文件

完整模板见 [examples/provider-catalog.template.json](examples/provider-catalog.template.json)（仅说明字段，所有域名/ID/密钥均为占位符，不是真实服务器，也不会被打包进 App）。

```json
{
  "schema": "warpgo.nodes.v1",
  "provider": { "id": "your-provider", "name": "Your Provider" },
  "nodes": [
    {
      "id": "node-id",
      "name": "Node display name",
      "countryCode": "JP",
      "regionCode": "JP-13",
      "regionName": "Tokyo",
      "city": "Tokyo",
      "protocol": "wireguard",
      "endpoint": "vpn.provider.example:51820",
      "backupNodeIds": ["node-backup-id"],
      "config": { "privateKey": "…", "peerPublicKey": "…", "addressV4": "10.0.0.2/32" },
      "authToken": "…"
    }
  ]
}
```

校验与行为：

- 上限 20,000 节点；provider id 仅 `[a-z0-9-]`，且不能使用保留的 `cloudflare-warp`。
- 国家代码必须在 GeoNames 国家表中；`regionCode` 接受 `US-CA` 或 `CA` 形式，统一成一级行政区代码。
- endpoint 必须是 `host:port` 或 `[IPv6]:port`，端口 1–65535。
- `config`/`authToken` 从元数据剥离后用 Keystore 加密；元数据文件只保留公开字段。
- 文件里的 `status`/`latencyMs` 字段会被忽略；只有真实 Adapter 的 `queryStatus`/`measureLatency` 能产生状态和延迟。
- 同一 Provider id 再次导入会替换其节点；不同 Provider 按 id 共存。
- 备用关系可随文件导入（仅接受同 Provider 内且存在的节点），也可在节点详情的“管理备用节点”中手工选择。
- 导入后节点起初为“未验证 / 未测试”；`canConnect=false` 的导入 Provider 切换不可用。当前仓库导入后即属于这种诚实状态。

## 6. 故障切换语义

`NodeSwitcher` 的行为：

1. `Mutex.tryLock()`：已有切换进行中时立即返回失败，不并发。
2. 当前节点就是目标且隧道在运行 → `alreadyConnected`，不重复连接。
3. 当前在运行：
   - 同一个 Provider 可调用 Adapter 的 `switchNode`；
   - 否则先执行真实断开，再连接新 Provider。
4. 主节点失败且 `AppPrefs.autoFailover` 开启：按 `NodeRepository.backupsFor(primary)` 依次尝试备用节点，记录每次 attempt。
5. 全部失败：返回失败和真实断开标记 `disconnected`，不保留虚假的“已连接”UI 状态。
6. 成功后记录当前节点；节点列表会用真实 NodeSwitcher 状态显示当前节点。

当前 UI 里，第三方导入节点显示 `Unverified`；其切换按钮禁用，并明确提示“该提供程序未连接到实时适配器”。开启“自动故障切换”后，只有在真实 Adapter 返回 `canConnect=true` 后才会有可切换目标。这个限制会持续到接入真实 Provider API 为止。

## 7. 仍需外部条件

- 具体服务商的公开/授权 API 地址与账号；
- 真实服务的目录、状态、配置和延迟数据；
- 针对该服务商协议的隧道实现（尤其 WireGuard 自定义对端需要扩展现有 Go core 之外的新 Provider 路径；当前 WARP core 固定 Cloudflare 对端，不能拿它冒充任意 WireGuard 服务商）；
- 在真机上的切换/断线/回退端到端验证；
- 服务商条款、审计和凭据轮换流程。
