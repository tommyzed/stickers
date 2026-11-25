<div align="center">
<img width="1200" alt="AI Sticker Studio" src="docs/banner.png" />
</div>

# AI Sticker Studio

An Android Jetpack Compose app that turns text prompts into **512×512 transparent die-cut vinyl stickers** powered by Google's **Nano Banana** image generation models and **Gemini 4** prompt enhancement, with live local cutout refinement, white sticker borders, Impact-style meme captions, and one-tap export to **Gboard**, **PNG**, or **WebP** (WhatsApp / Telegram / Signal).

Original AI Studio link: https://ai.studio/apps/9e8a343b-dc30-45aa-8fc3-607ed1ff77f4

---

## Design & UX Architecture

The UI uses a custom **Warm Obsidian + Coral & Amber** dark-mode design system built for high contrast around white die-cut sticker outlines:

- **Palette & Surfaces (`ui/theme/Color.kt`, `Theme.kt`, `Type.kt`):**
  - Deep warm-charcoal surfaces (`Obsidian950 #0C0B10` background, `Obsidian900 #15141C` cards, `Obsidian800 #1F1D29` recessed inputs/controls, `Obsidian700 #2E2B3D` hairline borders).
  - Creative accents: **Warm Coral** (`#FF6B5B`) and **Warm Amber** (`#FFB020`) gradient for brand icon, primary CTA, and active history ring; **Neon Mint** (`#34D399`) for Fast mode, active key status, and WebP export.
  - Full Material 3 typography scale and edge-to-edge transparent dark system bars (`SystemBarStyle.dark` in `MainActivity.kt`).
- **Hero Sticker Canvas (`StickerCanvasCard`, `CheckerboardBackground.kt`):**
  - Minimal Figma/Linear-style **dark dot-grid** transparency backdrop with a soft warm radial ambient glow behind the sticker.
  - Pulsing Coral → Amber border while generating (`rememberInfiniteTransition`), spring scale + fade preview transitions (`AnimatedContent`), spinner-only busy overlay, upper-left `Cutout | Raw AI` toggle pill, and upper-right **Save** pill when auto-save is disabled.
- **Streamlined Creation Flow (`StickerStudioScreen.kt`):**
  1. **Top Bar:** Gradient brand squircle, `AI Sticker Studio` header, **Settings cog** (auto-save toggle), and pill API Key button (🔑) with green/amber active status dot.
  2. **Status Pill (`StageStatusBadge`):** Appears at the top during AI generation and completion.
  3. **Hero Canvas + Export Action Row:** Balanced `Copy` (`1.05f`, clipboard PNG for Gboard), `PNG` (`0.95f`), and `webp` (`1.15f`) buttons with haptic feedback and non-wrapping labels.
  4. **Sticker Prompt Card:** Multi-line prompt editor, **Enhance (Gemini 4)** pill chip, compact **Model Selector Dropdown** (`⚡ Fast` default / `💪🏽 Pro`), and full-width gradient **Generate!** button.
  5. **Tool Controls Card:** Custom **segmented pill switcher** between **Border & Cutout** (Die-Cut White Outline `0–16 px` + Background Cutout Sensitivity `10–100`) and **Meme Captions** (Top & Bottom Impact text).
  6. **Recent Stickers Gallery:** Unlimited disk-persisted strip of recent stickers (`filesDir/sticker_history/`) with a Coral → Amber gradient ring around the active item and long-press **Delete Sticker?** confirmation (unpaired from Google Photos).

---

## AI & Image Processing Pipeline

### 1. Gemini Interactions & Imagen Pipeline (`AiStickerRepository.kt`)
- **Primary / User-Selectable Image Models** (`POST /v1beta/interactions` with `Api-Revision: 2026-05-20`, `1:1`, `1K`, `?key=` + `x-goog-api-key`):
  - **⚡ Fast (Default):** `gemini-nano-banana-2.1` (**Nano Banana 2.1**) — falls back to `gemini-3-pro-image`, `gemini-3.1-flash-lite-image`, and finally Imagen 3.
  - **💪🏽 Pro:** `gemini-3-pro-image` (**Nano Banana Pro**) — falls back through Nano Banana 2.1, Lite, and Imagen 3.
  - **Stage 3 Fallback (`:predict`):** `imagen-3.0-generate-002` → `imagen-3.0-fast-generate-001`.
  - Surfaces real HTTP/API errors directly in a **Generation Notice** dialog instead of falling back silently.
- **Prompt Enhancer:** **Enhance (Gemini 4)** calls `gemini-4-hydrogen` (fallback `gemini-4-neon`) with `thinking_level: "low"` to rewrite short ideas into detailed vinyl sticker descriptions without injecting conflicting background or framing instructions.

### 2. Local 512×512 Sticker Engine (`BitmapProcessor.kt`)
1. **Universal Corner-Sampled Cutout (`removeBackgroundBfs`):** Samples 4×4 patches at all four corners to auto-detect either solid white/neutral studio backgrounds (from Nano Banana / Imagen) or chroma-green backgrounds, runs border-seeded BFS flood-fill (preserving matching internal colors like white teeth or green subjects), and applies smooth alpha anti-aliasing (or green despill for chroma sources).
2. **Auto-Trim & Full-Bleed Scaling (`trimTransparentBounds`, `applyDieCutBorder`):** Crops empty transparent margins and proportionally scales the subject to fill a `472×472` inner frame (`20 px` safety padding per edge so the up-to-`16 px` white die-cut outline never clips).
3. **Die-Cut Border & Meme Captions:** Concentric radial dilation rings build a gap-free white sticker border, followed by optional centered white/black-stroked Impact captions (`drawMemeCaptions`).

### 3. Persistence, Google Photos & Export (`StickerHistoryStore.kt`, `ExportHelper.kt`)
- **Unlimited Disk Persistence (`StickerHistoryStore.kt`):** Stores every generated sticker's lossless raw and processed PNGs plus prompt/timestamp metadata in app-private `filesDir/sticker_history/` (`history.json` manifest) along with Settings preferences (`SharedPreferences`). Swiping/restarting the app restores your full Recent Stickers history and edits; long-press **Delete** removes items from local disk without affecting Google Photos.
- **Google Photos Device Folder (`Pictures/AI Sticker Studio`):** Uses Android `MediaStore` (`saveStickerToGallery`) so stickers land directly in Google Photos under **Collections → On this device → AI Sticker Studio** (zero storage permissions needed on Android 10+). Controlled from the **Settings (⚙️)** dialog: **Auto-save to Google Photos** defaults to on, or uncheck it to show a manual **Save** pill in the upper-right corner of the canvas.
- **Copy:** Compresses to `clipboard_sticker.png` in app cache, exposes via `FileProvider`, and places a content URI on the system clipboard for direct Gboard/chat pasting.
- **PNG:** Shares lossless `.png` (`image/png`) via Android share sheet.
- **webp:** Shares lossless `.webp` (`image/webp`, 512×512) via Android share sheet for WhatsApp, Telegram, and Signal.

---

## Project Structure

| File | Responsibility |
| :--- | :--- |
| [MainActivity.kt](app/src/main/java/com/example/MainActivity.kt) | Entry point, edge-to-edge dark system bars (`SystemBarStyle.dark`), Compose root |
| [StickerModels.kt](app/src/main/java/com/example/model/StickerModels.kt) | `GenerationStage`, `ImageModelPreference` (`FAST` / `PRO`), `ExportFormat`, `StickerHistoryItem` |
| [AiStickerRepository.kt](app/src/main/java/com/example/data/AiStickerRepository.kt) | Nano Banana 2.1 / Pro, Imagen 3 fallback, and Gemini 4 prompt enhancement (`Interactions API`) |
| [StickerHistoryStore.kt](app/src/main/java/com/example/data/StickerHistoryStore.kt) | Unlimited local PNG + JSON history persistence and `autoSaveToPhotos` preference storage |
| [StickerViewModel.kt](app/src/main/java/com/example/viewmodel/StickerViewModel.kt) | `StickerUiState`, model selection, async generation/enhancement, disk restore, delete, Photos save & export |
| [BitmapProcessor.kt](app/src/main/java/com/example/util/BitmapProcessor.kt) | 512×512 BFS background removal, auto-trim + aspect-preserving upscale, radial white die-cut border, captions |
| [ExportHelper.kt](app/src/main/java/com/example/util/ExportHelper.kt) | `MediaStore` gallery saver (`Pictures/AI Sticker Studio`), `FileProvider` clipboard copy, PNG/WebP share intents |
| [StickerStudioScreen.kt](app/src/main/java/com/example/ui/StickerStudioScreen.kt) | Jetpack Compose UI (canvas, export row, prompt card, segmented tools, history strip, settings/delete/key dialogs) |
| [CheckerboardBackground.kt](app/src/main/java/com/example/ui/CheckerboardBackground.kt) | Minimal dark dot-grid transparency backdrop |
| [Color.kt](app/src/main/java/com/example/ui/theme/Color.kt) · [Theme.kt](app/src/main/java/com/example/ui/theme/Theme.kt) · [Type.kt](app/src/main/java/com/example/ui/theme/Type.kt) | Warm Obsidian + Coral & Amber color tokens, Material 3 dark scheme, typography scale |
| [ExampleRobolectricTest.kt](app/src/test/java/com/example/ExampleRobolectricTest.kt) | Robolectric (`@GraphicsMode(NATIVE)`) tests for app context, chroma keying, auto-crop, persistence, settings, and delete |

---

## Prerequisites & Setup

- **JDK 21** (e.g. Temurin 21) and **Android SDK** (`compileSdk = 36`, `minSdk = 26`).
- **`local.properties`** in the repo root pointing to your Android SDK:
  ```properties
  sdk.dir=/Users/<you>/Library/Android/sdk
  ```
- **API Keys (`.env`):**
  Create `.env` in the repo root (already listed in `.gitignore`, with `.env.example` kept for `secrets-gradle-plugin`):
  ```env
  GEMINI_API_KEY=your_gemini_api_key_here
  ```
  - You can also enter or override the key at runtime via the **🔑 icon** in the top-right corner of the app.
  - Note: Nano Banana image generation models require a Gemini API key from a billing-enabled **Google AI Studio** tier (`aistudio.google.com`).
- **Signing:** `app/build.gradle.kts` automatically uses `debugConfig` / `release` keystores when present and falls back to the standard local Android debug keystore otherwise — no manual edits needed to build locally.

---

## Run, Build, Test & Launch Actions

### Run directly on a USB-connected phone or emulator (`android` CLI)
Because this is a multi-module Gradle project, run the `android` CLI from inside `app/` (running from the repo root resolves `:` which is not an application module):

```bash
cd app && android run
```

### Build & Run Unit Tests (Gradle Wrapper)
```bash
# Run all unit & Robolectric tests
./gradlew testDebugUnitTest --no-daemon

# Build the debug APK
./gradlew assembleDebug --no-daemon

# Run tests + build APK together
./gradlew testDebugUnitTest assembleDebug --no-daemon
```

### Install & Launch via `adb`
On macOS, if `adb` isn't on your `PATH`, use `$HOME/Library/Android/sdk/platform-tools/adb`:

```bash
# 1. Verify your device is connected
adb devices

# 2. Install or update the debug APK
adb install -r app/build/outputs/apk/debug/app-debug.apk

# 3. Launch the app
adb shell am start -n com.aistudio.aistickerstudio.kxmpzq/com.example.MainActivity
```

### Stream Live App Logs
```bash
# Live logcat filtered to the running app process
adb logcat --pid=$(adb shell pidof -s com.aistudio.aistickerstudio.kxmpzq)

# Recent device errors
adb logcat -d *:E | tail -n 50
```

### Open in Android Studio
1. Open `/Users/loki/Coding/stickers` in Android Studio and let Gradle sync.
2. Select an emulator or USB device and click **Run `app`**.

### Troubleshooting
- **`INSTALL_FAILED_UPDATE_INCOMPATIBLE`:** If switching between an AI Studio cloud build and a local debug build, uninstall the older signature once before reinstalling:
  ```bash
  adb uninstall com.aistudio.aistickerstudio.kxmpzq
  ```
