# nekoclient — Full-Scale Monochrome Android VPN Client

Native Android VPN client written in **Kotlin + Jetpack Compose**, engineered with a strict **Black & White monochrome visual language**, dual live-switchable design systems (**Liquid Glass with AGSL RuntimeShaders** & **Material You / M3 Expressive**), a decoupled **Winter Atmosphere** layer, and multi-core networking (**sing-box** + **Xray-core**).

## Key Features

- **Dual Design Systems (Instant Switch, Zero Restart)**
  - **Liquid Glass (Design B)**: Custom AGSL `RuntimeShader` optical surface refraction, dynamic obsidian-silver caustic backdrop mesh, volumetric 3D glass Connect Orb (Android 13+ / API 33+), floating glass capsule bottom navigation, GPU quality selector (Low / Medium / High), and graceful optical fallback for Android 8–12 (API 26–32).
  - **Material You (Design A)**: Expressive Material 3 monochrome cards, large radii, morphing Connect button, optional Android 12+ Dynamic Color, Dark/Light/System modes.
- **Decoupled New Year / Winter Layer**
  - Touch-passthrough drifting snow overlay (`Off` / `Minimal` / `Normal` / `Heavy`), frost edge highlights, and reactive geometric **Neko Mascot** with seasonal cap — cleanly removable or toggleable in Settings.
- **Multi-Core Engine Architecture**
  - Dedicated adapters for **sing-box** (VLESS+Reality/Vision, VMess, Trojan, Shadowsocks, SOCKS5, Hysteria2, TUIC, WireGuard) and **Xray-core** (VLESS+Reality/Vision, VMess, Trojan, Shadowsocks, SOCKS5, WireGuard).
  - Capability-gated UI: unsupported protocols and DNS modes are automatically filtered based on the selected engine.
  - Real `VpnService` + TUN + `libtun2socks.so` bridge + loop-safe `addDisallowedApplication(packageName)` + live `TrafficStats` monitoring + Room session history + persistent notification + Quick Settings Tile + Home Screen Widget + Boot Auto-Connect.
- **Configurations, Subscriptions & Routing**
  - Import via Clipboard, Subscription URL (with `Subscription-Userinfo` traffic/expiry parsing & WorkManager periodic refresh), File picker, Deep Links (`vless://`, `vmess://`, `trojan://`, `ss://`, `hy2://`, `tuic://`, `wireguard://`, `nekoclient://`), or Manual Editor.
  - Real asynchronous TCP handshake ping & active proxy HTTP 204 latency testing (no synthetic ping).
  - Per-app Split Tunneling (All / Include / Exclude), Global / Rule-Based / Direct / Block modes, DoH / DoT / UDP DNS, IPv4/IPv6, TUN MTU, and custom domain/keyword/IP-CIDR rules.
- **Monitoring, Sanitized Logs & Security**
  - Live Bezier throughput chart, session history, real-time filtered logs, automatic credential masking (`SecretSanitizer`), and Android Keystore AES-256-GCM encryption utility (`SecretStorage`).

## Building via GitHub Actions

Push this repository to GitHub. `.github/workflows/build.yml` automatically:
1. Installs JDK 17, Android SDK 35, and Gradle 8.10.2 (cached).
2. Runs `scripts/fetch-cores.sh` to bundle official `libsingbox.so`, `libxray.so`, and `libtun2socks.so` into `app/src/main/jniLibs/arm64-v8a/`.
3. Executes unit tests (`gradle testDebugUnitTest`).
4. Builds `nekoclient-debug.apk` and `nekoclient-release.apk` and uploads them as GitHub Actions Artifacts.

### Optional Release Signing Secrets
Configure these repository secrets in GitHub Settings → Secrets and variables → Actions:
- `KEYSTORE_BASE64`: Base64-encoded `.jks` / `.keystore` file
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

## Android Platform Notes
- **Kill Switch**: Android restricts non-root apps from blocking non-VPN packets at the kernel level; Settings provides a direct shortcut to Android's native **Always-On VPN & Block connections without VPN** panel (`Settings.ACTION_VPN_SETTINGS`).
- **AGSL Shaders**: Android `RuntimeShader` requires API 33+ (Android 13+). Devices on Android 8.0–12 (API 26–32) automatically receive the layered monochrome optical glass fallback.
