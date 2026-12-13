# VM CommandKeyboard (VM CommandKeyboard)

Native Android app (Kotlin, Gradle) — personal command & text snippet library with a custom keyboard
(InputMethodService) that inserts saved commands/text at the cursor in any app. Fully offline.

- Package id: `com.kaushal.commandkeyboard` · versionName `1.0.0` · versionCode `1`
- minSdk 26 (Android 8.0) · targetSdk/compileSdk 34
- AGP 8.5.2 · Kotlin 1.9.24 · Room 2.6.1 (KSP) · Material Components 1.12
- No permissions requested. No INTERNET. `allowBackup=false` + data-extraction rules exclude all data.

## APK बनाना (Build the APK)

### A. फ़ोन से — GitHub Actions (सबसे आसान)
1. github.com पर नया **private** repository बनाएँ।
2. इस ZIP को unzip करें और सारी फ़ाइलें (`.github` फ़ोल्डर समेत) repository में upload करें
   (GitHub app/website → Add file → Upload files)।
3. **Actions** टैब → "Build debug APK" → अपने-आप चलेगा (या "Run workflow" दबाएँ)।
4. पूरा होने पर run खोलें → **Artifacts** → `command-keyboard-debug-apk` डाउनलोड करें (ZIP के अंदर `app-debug.apk`)।

### B. कंप्यूटर पर Android Studio
File → Open → यह फ़ोल्डर → Gradle sync → **Build > Build App Bundle(s) / APK(s) > Build APK(s)**।

### C. Command line
```
./gradlew testDebugUnitTest assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```
(JDK 17 और Android SDK 34 चाहिए; `local.properties` में `sdk.dir=...` या `ANDROID_HOME`।)

## आपको क्या बदलना हो सकता है
- App name: `app/src/main/res/values/strings.xml` और `values-hi/strings.xml` में `app_name`
- Package id: `app/build.gradle.kts` → `applicationId` (और `namespace` चाहें तो)
- Version: `versionCode` (हर update पर +1) और `versionName`
- Icon: `app/src/main/res/drawable/ic_launcher_foreground.xml` / `mipmap-anydpi-v26/`

## Signing
Debug APK अपने फ़ोन के लिए ठीक है। Play Store के लिए बाद में release key बनानी होगी: key फ़ाइल और
password सुरक्षित रखें, ऐप या public repository में कभी न डालें, कभी न खोएँ — हर update उसी key से होगा।

## Install
फ़ाइल मैनेजर/ब्राउज़र को "Install unknown apps" की अनुमति दें → APK खोलें → Install → ऐप में
"कीबोर्ड सेटअप" के 3 steps पूरे करें।

## Project structure
```
data/db          Room entities, DAOs, AppDatabase, explicit migrations (schemas/ exported)
data/repo        LibraryRepository (items, categories, import, backup/restore), SettingsRepository
domain           validation, limits, duplicate detection, multi-line rules, LibraryFilter (shared by app + keyboard)
variables        VariableParser ({{name}}, {{name|default}}, escape, reserved date/time, single pass)
search           SearchRanker (ranking + highlight ranges)
importexport     BackupCodec (JSON + restore validation), TextImport (CSV RFC 4180, TXT blocks, JSON import)
ime              CommandKeyboardService, KeyboardController (pure state), InsertEngine, PrivacyRules
ime/ui           KeyboardUi, KeyRows (internal QWERTY), keyboard list adapter
ui/*             screens: main (home + library), editor, preview, categories, importexport, settings, onboarding, about
settings         AppearanceManager (language + theme)
```

## Tests
`./gradlew testDebugUnitTest` — JVM + Robolectric tests: parser, search (1,000 items), Room CRUD/rollback/
migration 1→2, category deactivation, duplicates + undo, restore validation, CSV/TXT/JSON import,
keyboard controller (no leakage), insert engine (Enter only after success), string resources (Hindi/English
complete, no hard-coded UI text), UI smoke tests. `assembleDebug` also runs `verifyMergedManifest`, which
fails the build if the final merged manifest contains INTERNET/storage permissions or allowBackup=true.

Note: Room schema JSON files are added to the **debug** assets only so the migration test can read them.
