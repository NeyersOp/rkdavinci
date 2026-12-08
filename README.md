# RKeidt — Professional Android Video Editor

RKeidt is a native Android nonlinear video editor built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Android Media3 (ExoPlayer & Transformer)**, **Room**, **DataStore**, and **Firebase (Auth, Firestore, AI Logic)**.

---

## Architecture Overview

- **UI Layer (`ui/`)**: 100% Jetpack Compose with adaptive Portrait (9:16 mobile) and Landscape (16:9 desktop-style NLE) workspaces, live UI scaling (`70%–140%`), finger-draggable split-pane dividers, **6 Workspace Layout Presets + Save/Load Custom Layout**, and a **15-panel CapCut/DaVinci-style Free Resizable Floating Window System** (drag, double-tap maximize, 4-edge & 4-corner resize, snap, tile, dock).
- **State Layer (`viewmodel/`)**: MVVM (`HomeViewModel`, `EditorViewModel`, `SettingsViewModel`) using `StateFlow` and `collectAsStateWithLifecycle`, with full Undo/Redo history and debounced auto-save.
- **Media & Color Engine (`media/`)**:
  - `MediaImportEngine`: Zero-permission Android Photo Picker & SAF import, thumbnail extraction, PCM waveform & beat-onset detection, scene-cut histogram analysis, `.cube` 3D LUT file persistence & parsing, and proxy/stock MP4 synthesis.
  - `ColorProcessingEngine` + `CubeLutEngine` + `RKeidtColorGlEffect`: Unified GPU OpenGL ES shader (`BaseGlShaderProgram` for both live ExoPlayer playback & Media3 Transformer export) and pixel-exact CPU evaluator (`gradeBitmap` for still/paused preview & live scopes) supporting Primary/Log/6-Zone HDR wheels, Primary Bars, 9 interactive spline curves, HSL Qualifier with Eyedropper & Matte Preview, 6 Power Window shapes with tracking keyframes, 12-type Color Node DAG, and real 3D `.cube` trilinear LUTs.
  - `ColorAndScopeEngine`: Keyframe interpolation (Linear, Ease-In/Out, Cubic Bezier), Fusion DAG evaluator & cycle validator, and live RGB Parade / Luma Waveform / Histogram / Vectorscope computation from graded pixels.
  - `RealExportEngine`: Real hardware-accelerated Media3 `Transformer` export pipeline applying `RKeidtColorGlEffect` directly to exported frames (MP4/MOV, H.264/H.265, 480p–4K, 24–60fps, speed, crop, volume, progress/cancel).
- **Persistence & Network (`data/`)**:
  - **Offline-first Room Database** (`ProjectDatabase`) + DataStore preferences (`SettingsRepository`).
  - **NetworkMonitor** (`ConnectivityManager.NetworkCallback`) with Force Offline Studio Mode and an offline sync action queue.
  - **Firebase Auth (Google Sign-In via Credential Manager)**, **Firestore Cloud Project Backups**, and **Firebase AI Logic** (Gemini Flash & Gemini Image Generation).

---

## Build, Test & Release Instructions

Run all commands from the project root using `gradle`:

```bash
# 1. Build Debug APK
gradle :app:assembleDebug

# 2. Run Unit & Robolectric Tests
gradle :app:testDebugUnitTest

# 3. Build Release APK
gradle :app:assembleRelease
```

---

## Guest Mode, Authentication & Online/Offline Behavior

- **Continue as Guest**: Users can tap **"Continue as Guest"** on the login screen (Portrait & Landscape responsive) to enter RKeidt immediately without a Google account, email, or password.
- **Persistent Guest Session**: A unique `guest_<id>` session is persisted in DataStore so app restarts resume Guest mode directly without flashing the login screen. All guest projects and media stay saved locally in Room (`ProjectDatabase`) and app storage, and are never silently deleted.
- **Full Local Editing for Guests**: Creating/editing projects, importing local videos/photos/audio, multitrack timeline editing, markers, In/Out ranges, grouping, effects, transitions, keyframes, Audio Mixer DSP, Fusion node compositing, Color grading & `.cube` LUT import/export, Floating PiP windows, and Media3 Transformer export work 100% locally and offline.
- **Guest Cloud AI & Cloud Backups**:
  - Cloud Gemini AI tools (via Firebase AI Logic + App Check, zero hardcoded API keys) are available online for Guests with client-side daily usage quotas (5 runs/day) and burst cooldown protection; on-device tools (Scene Cuts, Beat Sync, Voice EQ, Denoise, TTS WAV) are unlimited offline.
  - Firestore Cloud Projects & Pro badge cloud sync require a verified Google account (enforced by Firestore zero-trust security rules).
- **Upgrade / Link Account in Settings**: Tap **Sign in / Link Account (Google)** in Settings (or Profile / Cloud Projects dialogs) to link a Google account in-place. All existing local Room projects and DataStore settings are preserved intact and non-destructively backed up to Firestore Cloud Projects. Linking cancellations or errors never delete or overwrite guest data.
- **Optional Firebase Console Setup (Anonymous Auth / Email-Password)**:
  - On the current AI Studio Firebase backend, **Google Sign-In (Credential Manager)**, **Firestore**, **App Check**, and **Firebase AI Logic** are provisioned; **Firebase Anonymous Auth** and **Email/Password Auth** are not provisioned.
  - If you later deploy RKeidt against your own Firebase project and want Firebase Anonymous Auth, Email/Password login, or server-side per-guest AI quotas:
    1. Open **Firebase Console -> Authentication -> Sign-in method** and enable **Anonymous** and/or **Email/Password**.
    2. For server-side AI rate limiting, route guest AI requests through a Firebase Cloud Function checking `context.auth.uid` / App Check tokens with per-UID daily counters.
    3. Update `firestore.rules` if you wish to permit anonymous UIDs to write to `users/{uid}` (note: anonymous UIDs are lost if app data is cleared unless linked via `linkWithCredential`).

---

## Honest Feature Status Matrix

| Feature Area | Status | Implementation Details |
|---|---|---|
| Home Dashboard, Templates, Stock MP4 Gen, Project CRUD | **Working (Offline + Cloud)** | Room local DB + optional Firestore cloud backup & JSON import/export |
| Portrait (9:16) & Landscape (16:9) Adaptive Workspaces | **Working** | Automatic orientation detection + manual Auto/9:16/16:9 switcher |
| Responsive UI Scaling (`70%–140%`), Split-Pane Dividers & Layout Presets | **Working** | Finger-draggable split handles, 6 presets (Compact/Standard Mobile, Pro Landscape, Color Grading, Fusion, Custom), Save/Load/Reset Layout persisted in DataStore |
| Free Resizable Floating Panels (15 Independent Panels) | **Working** | Drag header with edge snap, double-tap maximize/restore, 4-edge & 4-corner resize, minimize, z-order, tile, dock, JSON state persistence |
| CapCut-Style Video Preview | **Working** | Live GPU `RKeidtColorGlEffect` playback + pixel-exact still/paused grading, Split-Screen wipe, Eyedropper color picker, Fit modes, pinch/pan, direct handles |
| Multitrack Timeline & Edit Tools | **Working** | Video/Overlay/Text/Audio/FX tracks, split, trim, ripple, speed, freeze, crop, markers, In/Out range, grouping, A/V link, proxy gen, missing media relink |
| Scalable Effects (55+) & Transitions (34+) Libraries | **Working** | Search, categories, favorites, custom JSON import/export, real-time preview & Media3 export mapping |
| Keyframe Animation & Bezier Graph Editor | **Working** | Linear, Ease-In, Ease-Out, Ease-In-Out, and interactive Cubic Bezier handles |
| Audio Mixer & DSP Workspace | **Working** | Volume, Gain dB, Stereo Pan, 3-Band EQ, Compressor, Limiter, Noise Reduction, Fades, Ducking, A/V Sync Offset, Track Mixer, Waveform |
| Fusion Node-Based VFX Workspace | **Working** | 35+ node types, drag-and-drop DAG wiring, Dual Viewers (V1/V2), Minimap, Rename/Group/Collapse/Comments, Undo/Redo, cycle validation |
| Professional Color Page Engine & Scopes | **Working** | Primary/Log/6-Zone HDR wheels, Primary Bars, 9 interactive Curves, HSL Qualifier (Eyedropper, +Add/-Sub, Matte Preview/Refine), 6 Power Windows + Keyframes, 12-type Color Node DAG, real 3D `.cube` LUTs (Import/Export/Built-in), live Scopes, GPU Preview + Export parity |
| Deliver & Real Video Export | **Working** | Real Media3 `Transformer` H.264/H.265 export with progress, cancel, and MediaStore gallery saving |
| AI Studio (Gemini Cloud + On-Device DSP) | **Working (Online / Offline Split)** | Gemini Auto Captions, Image Gen, Script-to-Video, Subtitle Translation, BG/Object Edit, Auto Reframe (Online via Firebase AI Logic); Scene Cuts, Beat Sync PCM, Voice EQ, Denoise, TTS WAV (Offline) |
| Neural Magic Mask / Planar Optical-Flow Tracking | **External Model Required (Honest Stub)** | Explicitly documented in Fusion Inspector; requires bundling an external ONNX/MediaPipe segmentation model (not simulated) |
