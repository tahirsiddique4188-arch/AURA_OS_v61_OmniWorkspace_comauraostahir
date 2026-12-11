# AURA OS (`com.auraos.tahir`)

Autonomous real-time voice operating system for Android built with **Kotlin + Jetpack Compose**, powered by the **Gemini Live API (`BidiGenerateContent` WebSocket)** and a **Zero-Hardcode Background Swarm Agent**.

## Specifications
- **App Name**: AURA OS
- **Package Name**: `com.auraos.tahir`
- **Minimum SDK**: 24 (Android 7.0)
- **Target & Compile SDK**: 35 (Android 15)
- **Primary Live Voice Model**: `gemini-4-live` (with automatic fallback to `gemini-3.1-flash-live-preview`, `gemini-3.8-live`, and `gemini-2.5-flash-native-audio-preview-12-2025` + live API model discovery)
- **Background Swarm Agent Model**: `gemini-4-hydrogen` (configurable to `gemini-4-neon` or `gemini-3.5-flash-lite`)

## Architecture
1. **Gemini Live Voice Core (`GeminiLiveClient` + `LiveAudioEngine`)**: Direct bidirectional WebSocket streaming 16kHz PCM microphone input (with hardware Acoustic Echo Cancellation) and 24kHz native voice output with barge-in interruption and Google Search grounding.
2. **Background Autonomous Swarm (`SwarmOrchestrator` + `DeviceActionExecutor`)**: Zero hardcoded task scripts. When you speak any command or multi-step task, AURA Live dispatches it asynchronously via `dispatch_swarm_task` while continuing to talk with you. The Swarm runs an autonomous Observe -> Plan -> Act -> Verify loop across any installed app or system setting and reports back verbally when finished.
3. **Full Autonomous Permissions Hub (`SettingsScreen` + `PermissionManager`)**: One-tap setup for Accessibility Service, Display Over Other Apps, All Files Storage, Notification Listener, Modify System Settings, Do Not Disturb, Usage Access, Battery Optimization Exemption, Exact Alarms, Camera, Microphone, Phone, SMS, Contacts, Location, Calendar, and Bluetooth.

## Build Instructions
- Extract this flat-root archive directly into your Android Studio / OS Studio project folder or GitHub repository.
- Run `gradle assembleDebug` (or push to GitHub to trigger `.github/workflows/build.yml`).
- Open AURA OS -> tap the **Settings** icon -> enter your Gemini API key -> tap **Test & Fetch Models** -> **Save Settings** -> enable permissions -> tap the center **AURA Core Orb** to go live.
