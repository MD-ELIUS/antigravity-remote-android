# Antigravity Remote (Android)

[![Platform](https://img.shields.io/badge/Platform-Android%20(API%2026%2B)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Companion CLI](https://img.shields.io/badge/npm-antigravity--remote--cli-CB3837?logo=npm&logoColor=white)](https://www.npmjs.com/package/antigravity-remote-cli)

A **100% native Android companion app** built with **Kotlin, Jetpack Compose, and Material 3** to remotely control **Google Antigravity IDE** and your host PC from anywhere.

> **Zero `WebView`:** Every chat bubble, step-by-step agent progress card, syntax-styled code block, Git diff viewer, live desktop screen mirror, folder browser, and streaming terminal is rendered natively in Jetpack Compose.

---

## Background & Story

**Antigravity Remote** started with a simple developer problem: wanting to kick off long-running coding tasks in **Google Antigravity IDE** on a desktop/laptop, step away from the desk, and still monitor progress, approve or stop runs, inspect Git diffs, and control the host PC from a phone.

1. **First came the CLI Bridge ([`antigravity-remote-cli`](https://github.com/MD-ELIUS/antigravity-remote-cli)):**  
   We built a Node.js daemon & server (`port 4000` Daemon + `port 4001` Main Server) that hooks into Antigravity IDE via Chrome DevTools Protocol (CDP), exposes secure REST/WebSocket/SSE endpoints, and publishes encrypted endpoint updates over **Nostr relays (AES-256-GCM)** alongside **Cloudflare Quick Tunnels**, **Tailscale**, and **LAN**.
2. **Then came the Native Android App (`antigravity-remote-android`):**  
   Mobile browsers struggle with virtual keyboards, SSE/WebSocket reconnects, and desktop-style chat layouts. So we engineered this dedicated native Android client from scratch—complete with encrypted credential storage, CameraX + ML Kit QR pairing, background push notifications with sound, pinch-to-zoom Live Screen mirroring, and a context-aware Daemon terminal.

---

## Companion CLI & Ecosystem Links

This Android app pairs directly with **`antigravity-remote-cli`** running on your Windows, macOS, or Linux PC:

- **Download Latest Android APK:** [Download antigravity-remote-android.apk](https://github.com/MD-ELIUS/antigravity-remote-android/releases/latest/download/antigravity-remote-android.apk)
- **npm Package:** https://www.npmjs.com/package/antigravity-remote-cli
- **CLI GitHub Repository:** https://github.com/MD-ELIUS/antigravity-remote-cli

### Version Compatibility

| `antigravity-remote-android` (APK) | `antigravity-remote-cli` (npm) | Pairing Mode |
| --- | --- | --- |
| `1.0.0` | `1.0.x` – `1.2.1` | Direct Key QR (or `1.3.0+` with `--no-otp`) |
| `1.1.0+` | `1.3.0+` | 2-Step QR + 6-Digit OTP (also supports legacy Direct Key QR) |

---

## Key Features

### 1. Fast, Encrypted Pairing & PC Management
- **Native QR Scanner (`CameraX` + `ML Kit`):** Scan `[QR 1]` or `[QR 2]` (`?pair=1`) from your PC terminal with flashlight toggle support.
- **2-Step 6-Digit OTP Pairing (`v1.1.0`):** When paired with `antigravity-remote-cli v1.3.0+`, scanning prompts an in-app **Enter PC Pairing Code** dialog (with editable Device Name, Resend button, and 6-digit numeric entry) to receive a unique per-device session token (also supports legacy Direct Key QR).
- **Direct Endpoint Fallback + Nostr E2EE Sync:** Immediately connects using `tunnelUrl` / `funnelUrl` / `localUrl` / `tailscaleUrl` when present in the QR payload, and syncs future URL rotations in the background via encrypted Nostr relays.
- **Encrypted Storage (`EncryptedSharedPreferences`):** API keys, pairing secrets, and profiles are stored encrypted on-device.
- **Custom PC Naming:** Rename any paired PC (e.g., *Home PC*, *Office Laptop*) with a lock (`isCustomName`) so tunnel subdomain rotations never overwrite your custom name.
- **Built-in A–Z Setup Guide & Contact Screen:** Access step-by-step setup instructions (with copyable CLI commands) and a dedicated **Contact** page (`mdelius.nfs@gmail.com`) directly from the Home screen.

### 2. Antigravity Desktop-Style IDE Chat
- **Unified Full-Width Composer:** Auto-expanding prompt input with left **Attach (`📎`)**, center **Model, Thinking Level (`High` / `Medium` / `Low`) & API Quota (`5h` / `Weekly`)** picker, and right **Voice Input (`🎤`)** + Antigravity-style **Up-Arrow Send (`↑`) / Red Stop** toggle button.
- **Queued Messages Box:** Queue follow-up prompts while Antigravity is working, with **Edit (`✏️`)**, **Force Execute (`⚡`)**, and **Delete (`🗑️`)** controls plus automatic sequential execution.
- **Real-Time `Accept`, `Reject` & `Stop` Sync:** Live `pendingActions` syncing from the desktop IDE DOM automatically highlights `Accept`/`Reject` when changes await review and switches the send button to a **Red `Stop`** button whenever the agent is executing—whether started from your PC or phone.
- **Manual Chat Refresh & Instant Re-Entry Cache:** Locally caches recent chat messages per PC for instant display on re-entry, plus a dedicated **Refresh** pill right beside the **Alert** toggle.
- **Step-by-Step Agent Reply UI:** Separates user prompts from agent working steps (`Thought for ...`, `Analyzed`, `Edited`, `Ran`, etc.), renders collapsible thinking pills, syntax-styled code blocks with one-tap copy, changed-files badges, and one-tap **Copy Reply** on every assistant card.
- **Persistent Task Completion Alerts:** Toggle **Alert On** (persisted in local storage) to receive high-priority Android push notifications with sound—even when the app is in the background—as soon as Antigravity finishes executing a task, and tap the notification to jump straight back into the app.

### 3. Live Screen Mirror
- **Real-Time IDE Mirror (`GET /api/screenshot`):** View your live desktop Antigravity IDE window right inside the app.
- **Landscape Rotation & Pinch-to-Zoom:** Rotate to landscape without losing screen state, pinch-to-zoom (`1x`–`5x`) and pan smoothly, reset zoom in one tap, forward taps (`POST /api/click`), and scroll remotely (`POST /api/scroll`).

### 4. Dedicated Git Tab & Smart Workspace Sync
- **PC Folder Browser (`GET /api/fs/list` & `POST /api/projects/open`):** Browse Windows drives and host directories with `git` repo badges, switch workspaces from **IDE Chat**, **Git**, or **Terminal**, and automatically restore your last active project folder after PC restarts.
- **Unaccepted IDE Changes Protection:** Prompts with **Save & Switch**, **Don't Save**, or **Cancel** when switching folders only if Antigravity IDE has unaccepted changes (`hasPendingIdeReview`), avoiding unnecessary popups for normal git-tracked edits.
- **Syntax-Highlighted Diff Viewer:** Inspect unified diffs with green `+` lines, red `-` lines, cyan `@@ ... @@` hunk headers, line numbers, and horizontal scrolling.
- **Git Console & Quick Chips:** Run `git status`, `git pull`, `git add .`, `git commit -m ""` (prefill), `git push`, `git diff`, or `git log -n 5 --oneline` in one tap.

### 5. System & Direct Daemon Terminal
- **Real-Time Daemon (`4000`) & Main Server (`4001`) Control:** Live status polling with dynamic **`Stop Server` / `Start Server`** toggle, **`Restart`**, CPU/RAM health bars, and 2-step PC shutdown confirmation.
- **Direct Daemon Terminal:** Streams live `stdout`/`stderr` via SSE (`GET /api/terminal/stream`) and `POST /api/terminal/input` scoped to your active PC folder, with **clickable `http://` / `https://` hyperlinks**, `Ctrl+C` interrupt, command history, and CLI quick chips (including **`ag-remote code`** to view Web pairing OTPs remotely; Android OTPs remain PC-only).
- **CLI Protocol Version Check:** Automatically notifies you if your host PC CLI is older than `protocolVersion 2`.
- **Developer-Grade Dark & Light Themes:** Strict `#0D1117` Dark and `#F8FAFC` Light themes persisted locally and toggled from the top-right app bar, paired with a full-width bottom navigation bar.

---

## Tech Stack & Architecture

- **Language:** Kotlin (`2.0.21`)
- **UI:** Jetpack Compose BOM (`2024.11.00`), Material 3, Material Icons Extended, Navigation Compose
- **Camera & QR:** CameraX (`1.4.0`) + Google ML Kit Barcode Scanning (`17.3.0`)
- **Networking & Serialization:** OkHttp3 (`4.12.0`, REST + WebSocket + SSE) + Kotlinx Serialization JSON (`1.7.3`)
- **Security:** AndroidX Security Crypto (`EncryptedSharedPreferences`)
- **Package Structure (`com.umdahtech.antigravityremote`):**
  - `data/` — `SecureProfileStore`, `ThemePreferenceStore`
  - `domain/` — `PcProfile`, `PairingParser`
  - `network/` — `RemoteApiClient`, `NostrSignalingClient`, `ApiDtos`
  - `ssh/` — `SshManager` (optional fallback)
  - `ui/home/` — `HomeScreen`, `HomeViewModel`, `SetupGuideScreen`, `ContactScreen`
  - `ui/scanner/` — `QrScannerScreen`
  - `ui/dashboard/` — `DashboardScreen`, `DashboardViewModel`, `IdeChatScreen`, `GitScreen`, `SystemControlScreen`, `TerminalScreen`
  - `ui/components/` — `FolderBrowserSheet`, `LiveScreenDialog`, `MarkdownMessageText`, `SshConfigDialog`
  - `ui/notifications/` — `TaskAlertNotifier`
  - `ui/voice/` — `VoiceInputHelper`
  - `ui/theme/` — `Theme`

---

## Getting Started

### 1. Start the PC Companion CLI (`v1.3.0+`)
Install and run [`antigravity-remote-cli`](https://www.npmjs.com/package/antigravity-remote-cli) on your host PC:

```bash
npm install -g antigravity-remote-cli
ag-remote tunnel
```

### 2. Build the Android App
- **Min SDK:** 26 (Android 8.0) | **Target / Compile SDK:** 35 | **JDK:** 17+
- Open this repository in **Android Studio** and sync Gradle, or build from the command line:

```bash
# Debug APK
./gradlew assembleDebug

# Release APK (R8 minified & resource-shrunk)
./gradlew assembleRelease
```

Outputs are generated under `app/build/outputs/apk/`.

---

## Contributing

Contributions are **warmly welcome**! Whether it's fixing a bug, polishing Jetpack Compose animations, improving tablet/foldable layouts, adding new IDE shortcuts, or optimizing APK size, every contribution helps the community.

1. **Fork** this repository.
2. Create a feature branch (`git checkout -b feat/your-feature`).
3. Make your changes cleanly following the existing MVVM structure and Kotlin official code style.
4. Verify your build (`./gradlew assembleDebug`).
5. Open a **Pull Request** with a clear description (and screenshots if UI-related).

Found a bug or have a feature idea? Feel free to open an **Issue**!

---

## FAQ

**How do I pair my phone with my PC?**  
Run `ag-remote tunnel` (or `ag-remote start --tunnel`) on your PC and scan **`[QR 1]`** inside the Android app's QR scanner.

**Does it work over mobile data (outside home Wi-Fi)?**  
Yes. Using Cloudflare Quick Tunnel (`ag-remote tunnel`) or Tailscale Funnel (`ag-remote funnel`), you can control your PC IDE from anywhere, and Nostr E2EE keeps your tunnel URL synced automatically if it rotates.

**Do I need to open router ports?**  
No. Cloudflare Tunnel, Tailscale Funnel, and Tailscale Mesh VPN work without any manual port forwarding.

---

## Contact

For support, feedback, or questions, email **`mdelius.nfs@gmail.com`** (also accessible in-app via the **Contact** button on the Home screen).

---

## License

Open-source under the project's repository license. See [`antigravity-remote-cli`](https://github.com/MD-ELIUS/antigravity-remote-cli) for companion CLI details.
