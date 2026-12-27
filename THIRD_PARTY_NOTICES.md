# Third-party notices

WarpGo itself is licensed under the MIT License (see `LICENSE`). The following
components retain their own licenses. The links point to each project's license
text; this notice is a summary, not a replacement for those licenses.

## Go tunnel core

| Component | License | Project |
|---|---|---|
| WireGuard for Go (`golang.zx2c4.com/wireguard`) | MIT | https://git.zx2c4.com/wireguard-go/about/ |
| usque (`github.com/Diniboy1123/usque`) | MIT | https://github.com/Diniboy1123/usque |
| quic-go (`github.com/quic-go/quic-go`) | MIT | https://github.com/quic-go/quic-go |
| gVisor (`gvisor.dev/gvisor`) | Apache-2.0 | https://github.com/google/gvisor |
| Go mobile (`golang.org/x/mobile`) | BSD-3-Clause | https://cs.opensource.google/go/x/mobile |
| Go crypto, net, sys, text and related modules (`golang.org/x/*`) | BSD-3-Clause | https://cs.opensource.google/go/x |
| Other transitive Go modules | per module | Versions are pinned in `core/go.mod` and `core/go.sum` |

## Android application

| Component | License |
|---|---|
| AndroidX Core, AppCompat, Fragment, RecyclerView, Lifecycle and Test | Apache-2.0 |
| Material Components for Android | Apache-2.0 |
| Kotlin and Kotlin Coroutines | Apache-2.0 |
| Robolectric (tests) | MIT |
| Mockito (tests) | MIT |
| JUnit (tests) | EPL-1.0 |
| org.json (tests) | JSON License |

## Data and artwork

- Country, region and city names: [GeoNames](https://www.geonames.org/),
  licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
  Attribution is also shown in the app's About page.
- Launcher artwork: supplied by the project owner for this release.

The Go core and the original Android client were developed in
[iknalos/WarpGo](https://github.com/iknalos/WarpGo). This repository is an
independent unofficial release and is not affiliated with Cloudflare, Inc.
