# HyperOS Workbench (LSPosed Module)

OriginOS 7-style **Workbench** multi-app container recreated for **HyperOS 4 (Android 17)** using LSPosed + VirtualDisplay task hosting.

## Features
- **Dual Switchable Layouts**:
  - **Top Strip**: Horizontal live app thumbnails + `+` add-app button.
  - **Left Sidebar**: Vertical app icon rail + `+` add-app button.
- **Window Handle (`•••`) Menu**:
  - `Switch to full screen`
  - `Switch layout` (smoothly transitions between Top Strip & Left Sidebar)
  - `Replace app`
  - `Close app`
- **Per-App Slot Controls**: Tap to switch, drag to reorder, long-press to `Pin app` / `Close app`.
- **System-Wide Access**:
  - Quick Settings Tile (`Workbench`) in HyperOS Control Center.
  - Unified `"Hyper Workbench"` task card in Recents (child virtual-display tasks are hidden via `system_server` hooks).

## LSPosed Scope
Enable in LSPosed Manager for:
- `android` (System Framework)
- `com.android.systemui`
- `com.miui.home`

## Build via GitHub Actions
Push this repository to GitHub; `.github/workflows/build.yml` automatically compiles both `Debug` and `Release (unsigned)` APKs and uploads them as workflow artifacts.
