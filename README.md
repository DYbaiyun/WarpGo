# WarpGo

[English](README.md) · [简体中文](README.zh-CN.md)

WarpGo is an Android client for Cloudflare WARP. It combines a native Kotlin Android UI with a Go tunnel core (built with gomobile). It supports Cloudflare's WireGuard and MASQUE HTTPS paths, including Auto probing and diagnostics.

> **Unofficial client.** WarpGo is not affiliated with, endorsed by, or sponsored by Cloudflare, Inc. Cloudflare, Cloudflare WARP and 1.1.1.1 are trademarks of Cloudflare, Inc. Use of those services is governed by Cloudflare's own terms.

Releases are published on [GitHub Releases](https://github.com/DYbaiyun/WarpGo/releases).

## What is in 0.1.0

- One-tap WARP connection with the original Go core: WireGuard on ports 4500/2408/500/1701, MASQUE HTTPS (HTTP/3 and HTTP/2), and Auto mode with real data probes.
- Four native pages: Home, Global nodes, Network & diagnostics, Settings.
- A Liquid Glass UI with light, dark, and follow-system themes, plus an in-app expandable Dynamic Island that follows real tunnel state.
- 18 localizations with per-app language switching and RTL support.
- A real GeoNames geography catalog (252 countries, 2,798 first-level regions, 34,313 cities, CC BY 4.0) with search, filters, favorites, lazy expansion, backups, and node details.
- A provider-ready node architecture: NodeProviderAdapter, encrypted credential vault, repository, switching mutex, health checks, and backup-node relationships.
- The existing WARP account, Auto, Test every option, reset, logging, shortcuts, and signed in-app update flows.

### What the node catalog does not claim

WARP itself chooses its Cloudflare egress automatically. This project does not bundle third-party VPN servers and does not pretend that a list of countries or cities is a list of working servers.

- The Global nodes page starts with **0 verified third-party nodes**.
- Imported catalog entries remain **Unverified / Untested** until a real provider verifies them.
- A live provider adapter (service URL, authentication, protocol, status, latency) is not included. Node switching for third-party servers stays disabled until one is integrated.
- WarpGo does **not** implement VMess, VLESS, Trojan, Shadowsocks, or a v2ray/Xray engine. A v2rayNG node export is not a WarpGo tunnel profile.
- Country and city names are geography, not a promise that a server exists there.

## Architecture

```
app/src/main/java/com/iknalos/warpgo/
├─ MainActivity.kt              # four-page host, insets, navigation, VPN permission, update check
├─ WarpManager.kt               # WARP account, probes, tunnel control
├─ WarpVpnService.kt            # Android VpnService and Go fd hand-off
├─ core/TunnelController.kt     # UI snapshot and serialised Auto/test operations
├─ ui/                          # Liquid Glass components, navigation, island, four screens
├─ vpn/                         # geography, repository, provider adapters, vault, switcher
├─ Mode.kt                      # WARP routes
└─ update/Updater.kt            # SHA-256 checked in-app updates
app/src/main/assets/geo/geo_catalog.json   # GeoNames-derived geography (no servers)
core/                            # Go tunnel engine, built into app/libs/warpcore.aar
```

More technical notes: [project audit](docs/01-project-audit.md) · [node architecture](docs/02-node-architecture.md) · [implementation](docs/03-implementation.md) · [tests](docs/04-test-report.md) · [acceptance](docs/05-acceptance.md) · [provider integration](docs/06-provider-integration.md).

## Requirements and build

Requirements: JDK 17, Android SDK platform 35 with build-tools 35, Gradle 8.9 (wrapper included), Go 1.26.3, Android NDK 27.2.12479018, and gomobile.

The tunnel AAR is built from source by CI and kept out of Git:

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

Build the release APK with a private keystore (the alias used by this project is `warpgo`):

```bash
export SIGNING_KEYSTORE=/absolute/path/to/warpgo-release.p12
export SIGNING_PASSWORD='...'
./gradlew assembleRelease
```

A local build without `SIGNING_KEYSTORE` falls back to the Android debug signature. Such an APK is for development only.

WARP account values are optional. If `WARP_PRIVATE_KEY`, `WARP_ADDRESS_V6`, and `WARP_MASQUE_CONFIG` are present, they are compiled into BuildConfig and become extractable from the APK. Public builds leave those variables unset and let the app register its own WARP account at runtime. Never commit them.

On arm64 Linux hosts, Google's Maven AAPT2 is x86_64. Pass a native wrapper, for example `-Pandroid.aapt2FromMavenOverride=/opt/termux-aapt/bin/aapt2`.

Useful checks:

```bash
python3 scripts/verify_project.py          # locales, geography, no bundled provider nodes
./gradlew testDebugUnitTest                 # JVM + Robolectric tests
```

## Tests and known limits

- 35 JVM/Robolectric tests cover locale completeness, parsing, the 8,000-node import path, switching behavior, import/search interaction, language/theme preferences, and native Android view renders.
- `go test ./...` covers the preserved Go core.
- The emulator test in `app/src/androidTest/.../TunnelTest.kt` verifies real WARP traffic. It is compiled by the project and needs a device or emulator with a functioning VPN path.
- The live, third-party provider integration described above has not been shipped.
- The real device VPN path has not been executed in this development container; see [docs/04-test-report.md](docs/04-test-report.md).

## Releases and signing

GitHub Actions builds and signs releases when a tag matching `v*` is pushed. The workflow:

1. runs Go vet/tests and builds the AAR with gomobile;
2. runs the JVM/Robolectric suite;
3. builds a release APK using `SIGNING_KEYSTORE_B64` and `SIGNING_PASSWORD` from GitHub Actions secrets;
4. verifies the signing certificate against `signing-cert.sha256`;
5. uploads `WarpGo-<version>.apk`, `WarpGo-<version>.apk.sha256`, `WarpGo-<version>-source.tar.gz`, `WarpGo-<version>-source.tar.gz.sha256`, and `latest.json` to the GitHub Release. The source archive is generated from the tracked files at the release tag.

The signing private key and its password must remain outside the repository. To create one:

```bash
keytool -genkeypair -v \
  -storetype PKCS12 \
  -keystore warpgo-release.p12 \
  -alias warpgo \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000
```

Encode it for the GitHub secret:

```bash
base64 -w0 warpgo-release.p12 > warpgo-release.p12.b64
# Then set SIGNING_KEYSTORE_B64 to the contents of warpgo-release.p12.b64
# and SIGNING_PASSWORD to the keystore password.
```

The version comes from `version.properties`; a release tag must match its `versionName`. The in-app updater downloads `latest.json` from the latest GitHub release, checks the APK SHA-256, and requires the update to be signed by the same key. Earlier WarpGo builds signed by another key need to be uninstalled before installing 0.1.0; Android does not update across signing keys.

## License

WarpGo is released under the [MIT License](LICENSE). Third-party components and data retain their own licenses; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). The geography data includes [GeoNames](https://www.geonames.org/) material under CC BY 4.0; attribution is also shown in the app's About page.

The WARP Go core and the original Android client were developed in [iknalos/WarpGo](https://github.com/iknalos/WarpGo). This repository is a later unofficial release, independently maintained, and is not affiliated with Cloudflare.
