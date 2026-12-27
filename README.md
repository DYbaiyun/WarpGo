# WarpGo 2.0

WarpGo is an Android client for **Cloudflare WARP**, now upgraded to a four-page Liquid Glass app with a real geographic catalog and a provider-ready node architecture. The original WARP tunnel core is preserved: WireGuard (4500 / 2408 / 500 / 1701), MASQUE HTTP/3, MASQUE HTTP/2, Auto with real data probes, route tests, account reset, logs, and in-app updates.

> **What is real in this release**
>
> - WARP connects through the original Go core (`core/`, `libgojni.so`).
> - Countries, first-level regions and cities come from GeoNames (252 / 2,798 / 34,313; CC BY 4.0).
> - **No third-party VPN servers are bundled or invented.** The node page starts at 0 verified nodes until a real provider catalog is imported.
> - Real provider node switching requires a live `NodeProviderAdapter` (service URL, auth, protocol). The interface, repository, encrypted credential vault, switcher, backup relationships and failover path are implemented and tested; the live provider is the remaining integration boundary. See [docs/06-provider-integration.md](docs/06-provider-integration.md).
> - Country/city names are geography, not a promise that a server exists there.

## What changed in 2.0

| Area | Delivered |
|---|---|
| Navigation | Home, Global nodes, Network & diagnostics, Settings |
| Visual system | Liquid Glass cards/buttons, soft ambient backdrop, floating glass bottom nav, in-app expandable Dynamic Island, light/dark material systems |
| Nodes | Real GeoNames tree (country → region → city), lazy expansion, virtual RecyclerView, search over country/region/city/node, filters, sorting by real latency, favorites, backup links, import, node detail sheet |
| Providers | `NodeProviderAdapter`, `ProviderRegistry`, `NodeRepository`, `CredentialVault` (Android Keystore AES-GCM), `NodeSwitcher` (mutex, no duplicate switch), `HealthChecker` |
| Internationalization | 18 languages, all 256 UI strings translated, per-app language switching with AppCompat auto-storage, RTL |
| Theme | Light / Dark / Follow system, persisted, system changes observed via AppCompat |
| Preserved | WARP accounts, all six WARP routes, Auto probing, Test every option, reset, logs, in-app update, v1.0.6 shortcuts, WG 1701 present in the shipped APK |
| App identity | New launcher artwork from the supplied third image, adaptive + legacy icons |
| Version | 2.0.0 (2000000), minSdk 24, target/compileSdk 35 |

## Architecture

```
app/src/main/java/com/iknalos/warpgo/
├─ MainActivity.kt              # four-page host, insets, nav, VPN permission, update check
├─ WarpManager.kt               # preserved WARP account/probe/tunnel control
├─ WarpVpnService.kt            # preserved VpnService / Go fd contract
├─ core/TunnelController.kt     # UI-facing snapshot + serialised Auto/test operations
├─ ui/                          # Liquid Glass system, nav, island, Home/Nodes/Network/Settings
├─ vpn/                         # geo catalog, repository, adapters, vault, switcher, health
├─ Mode.kt                      # six real WARP routes (incl. the APK's 1701)
└─ update/Updater.kt            # original signed-update download/install flow
app/src/main/assets/geo/geo_catalog.json   # GeoNames-derived geography (no servers)
core/                            # untouched Go tunnel engine
```

More detail: [project audit](docs/01-project-audit.md) · [node architecture](docs/02-node-architecture.md) · [implementation notes](docs/03-implementation.md) · [test report](docs/04-test-report.md) · [acceptance matrix](docs/05-acceptance.md) · [provider integration](docs/06-provider-integration.md).

## Build

Requirements: JDK 17, Android SDK platform 35 and build-tools 35, Gradle 8.9 (wrapper included). Rebuilding the Go core additionally needs Go 1.26+ and Android NDK 27.2; the app can be built with the `warpcore.aar` produced by CI or extracted from the v1.0.6 APK.

```bash
# Put the Go core AAR at app/libs/warpcore.aar
export WARP_PRIVATE_KEY='...'        # optional pre-registered WARP accounts
export WARP_ADDRESS_V6='...'
export WARP_MASQUE_CONFIG='...'
export SIGNING_KEYSTORE=/path/to/warpgo-v2.p12
export SIGNING_PASSWORD='...'
./gradlew assembleRelease
```

Local WARP account values belong in an untracked `secrets.env`. Never commit them.

The project's CI (`.github/workflows/build.yml`) builds the AAR, runs the instrumented tunnel tests on an emulator, verifies the signing certificate and publishes 2.0.x. The expected public certificate is `signing-cert.sha256`; the private key for this local build lives outside the repository at `../WarpGo-release/signing/` in this workspace.

On **arm64 Linux hosts**, Google's Maven AAPT2 is x86_64. Set a native AAPT2 override, for example `-Pandroid.aapt2FromMavenOverride=/opt/termux-aapt/bin/aapt2` (a wrapper that points at the Termux AAPT2); on x86_64 this is unnecessary.

```bash
python3 scripts/verify_project.py          # locale completeness, geo counts, no bundled nodes
./gradlew testDebugUnitTest                 # JVM + Robolectric native-graphics suite
```

## Tests and limitations

See [docs/04-test-report.md](docs/04-test-report.md) for exact counts and the boundary between verified and unverified behavior. In short:

- 35 JVM/Robolectric tests pass, including an 8,000-node import test, AppCompat language/theme checks and native Android layout renders across light/dark, RTL, CJK and an imported-node search.
- The base WARP Go tests (`go test ./...`) pass during core build.
- A real device / emulator VPN traffic run is wired in `app/src/androidTest/.../TunnelTest.kt` and CI, but was not executed in this container. The real network path still needs that final device gate.
- No live third-party provider API was supplied, so real third-party switching/failover and live-node status/latency remain integration work. The UI clearly labels such nodes "Unverified" / "Untested" and disables unsupported switching.

## Credits and licenses

- WarpGo tunnel core and v1.0.6 baseline: [iknalos/WarpGo](https://github.com/iknalos/WarpGo) (MIT).
- WireGuard: wireguard-go; MASQUE: usque.
- Geographic data: [GeoNames](https://www.geonames.org/), CC BY 4.0. The app includes attribution in About.
- Launcher artwork: supplied with the task.
