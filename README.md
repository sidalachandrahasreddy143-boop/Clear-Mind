# ClearMind

**From concern to clarity.**

ClearMind is a native Android application (Kotlin + Jetpack Compose + Material 3) designed in a **Creamy White & Strawberry** visual system with a blended neural brain background illustration, powered by **Firebase AI Logic**, **Google Sign-In**, **Firebase Firestore**, and **Google Gemini**.

> **Hackathon Rule Reminder:** Before submitting or demonstrating this project at an in-person hackathon, **check the organizer’s rules** regarding prebuilt templates, SDKs, and external cloud services (such as Firebase AI Logic, Firebase Auth/Firestore, and Google Gemini).

---

## Implemented Capabilities (Native Android)

- **Creamy White & Strawberry UI/UX:** Luminous creamy white surfaces (`#FFFBF7` / `#FFFFFF`), vibrant strawberry primary gradients (`#B31D3E` -> `#D92E53` -> `#FF5C7C`), blended neural brain background illustration (`StrawberryCreamBackdrop`), Playfair Display + Plus Jakarta Sans typography, custom brain + spark adaptive launcher icon, and responsive `NavigationBar` (phones) / `NavigationRail` (tablets & desktops).
- **Google Sign-In & User-Isolated Cloud Persistence:** Authenticates via Jetpack `CredentialManager` (`GetGoogleIdOption` / `GetSignInWithGoogleOption`) and persists clarity breakdowns and chat threads under `users/{userId}/analyses` and `users/{userId}/chat_messages` in **Firebase Firestore**, enforced by zero-trust security rules (`firestore.rules`).
- **Clarity, Score & Decide, Docs & Transcribe (`Clarity` tab):**
  - **Find Clarity:** Multimodal input combining text (`4,000` chars), photos (Photo Picker or Camera), recorded voice notes, or audio files (`M4A`, `MP3`, `WAV`, `OGG`, `AAC`).
  - **Sort, Score & Decide:** Structured `0–100` calibrated rubric evaluation, verdict banner, and criteria breakdown.
  - **Analyze Docs & Files:** Supports `.pdf` (native inline data), `.docx`, `.xlsx`, `.pptx` (OpenXML text extraction), `.txt`, `.csv`, and `.md` up to `15 MB`.
  - **Transcribe Audio:** Speech-to-text summary, spoken facts, action steps, and unclear segments.
  - **Google Search Grounding Toggle:** Attaches live web citations (`GroundingMetadata`).
- **Multi-Turn Gemini Chat (`Chat` tab):** Selectable reasoning tiers (**Fast** `gemini-3.5-flash-lite`, **Balanced** `gemini-4-hydrogen`, **Deep Think** `gemini-4-argon`) with **Google Search** and **Google Maps** grounding toggles and clickable citation chips, synced to Firestore.
- **Image Studio (`Studio` tab):** Text-to-image generation and photo-to-image editing powered by `gemini-nano-banana-2.1` (`1:1`, `16:9`, `9:16`), with direct error surfacing and one-tap handoff to Clarity.
- **Live Voice & Interpreter (`Live` tab):** Real-time bidirectional audio conversations and live speech-to-speech translation powered by `Firebase.ai.liveModel("gemini-4-live")` and `LiveSession.startAudioConversation(...)` with live speaker/model transcript captions.
- **Native Selectable Text & Honest Demo:** Clarity results use `SelectionContainer` (no Copy button). Includes an explicitly labeled **Sample Demo** card that never impersonates live AI or masks failures.

---

## Platform Scope Note (Android vs. Web/Node-Only Capabilities)

This repository is a native Android Gradle/Kotlin/Compose project with no Node.js server or WebGL canvas. Features that belong strictly to Web/Node runtimes or unprovisioned external services (interactive Three.js/Playable Worlds `genie-4`, `deep-research-preview-04-2026` Interactions API, `lyria-3` music streaming, `gemini-omni-1.2-flash` video generation, Cloud SQL PostgreSQL, and embedded Google Maps SDK tiles) are intentionally omitted rather than simulated with mock UI.

---

## Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                      # Calls configureAppCheck(this, intent) & gates UI behind Firebase Auth
├── ai/
│   ├── AppCheckInitializer.kt           # Debug (.commit()) & release reCAPTCHA App Check setup
│   ├── BridgeAiRepository.kt            # Firebase AI Logic: Clarity/Decide/Docs, Chat+Search/Maps, Studio, Live
│   └── BridgeResponseParser.kt          # Strict JSON validation, Decision parsing, HTML error guard
├── auth/
│   └── GoogleAuthHelper.kt              # Credential Manager Google Sign-In & Sign-Out
├── config/
│   └── BridgeConfig.kt                  # Centralized prompts, modes, models, limits, demo sample
├── data/
│   ├── BridgeFirestoreModels.kt         # SavedAnalysisRecord & SavedChatMessage models
│   ├── BridgeFirestoreRepository.kt     # Named-DB Firestore repository + InMemory test double
│   └── FirestoreErrorHandler.kt         # Structured Firestore permission/operation diagnostics
├── media/
│   ├── AttachmentValidator.kt           # Photo, Audio, PDF & Office OpenXML validation/extraction
│   └── VoiceRecorderManager.kt          # MediaRecorder lifecycle, hardware check, cleanup
├── model/
│   └── BridgeModels.kt                  # Immutable domain models & sealed UI states
└── ui/
    ├── AuthScreen.kt                    # Creamy White & Strawberry Google Sign-In experience
    ├── BridgeScreen.kt                  # Adaptive NavigationBar / NavigationRail & 4 feature tabs
    ├── BridgeViewModel.kt               # StateFlow orchestration, Firestore sync & Live Voice lifecycle
    ├── components/                      # Header/Backdrop, InputCard, ResultCard, History, Chat, Studio, Live, Settings
    └── theme/                           # Color.kt, Type.kt, Theme.kt (Creamy White & Strawberry M3)
```

---

## Commands

- **Run Android Unit & Robolectric Tests:**
  ```bash
  ./gradlew :app:testDebugUnitTest
  ```
- **Build Debug APK:**
  ```bash
  ./gradlew assembleDebug
  ```
- **Run Firestore Security Rules Tests (with Firebase Emulator running on port 8085):**
  ```bash
  FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
  ```
- **Production Release Build:**
  ```bash
  ./gradlew assembleRelease
  ```
