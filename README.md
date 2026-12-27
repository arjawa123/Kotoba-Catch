# Kotoba Catch

**Capture Japanese words from your screen, look them up instantly, and save them to study.**

Kotoba Catch is an Android app for learning Japanese while you read or watch. A floating button lets you grab text from any app, recognizes the Japanese on-device, shows dictionary meanings, and sends the words you want to memorize to a review queue or straight to [AnkiDroid](https://github.com/ankidroid/Anki-Android).

---

## Table of contents

- [Features](#features)
- [Screenshots](#screenshots)
- [How it works](#how-it-works)
- [Requirements](#requirements)
- [Getting started](#getting-started)
- [Setting up the dictionary](#setting-up-the-dictionary)
- [Connecting Anki](#connecting-anki)
- [Languages](#languages)
- [Permissions and privacy](#permissions-and-privacy)
- [Tech stack](#tech-stack)
- [Project structure](#project-structure)
- [Roadmap](#roadmap)
- [Credits and license](#credits-and-license)

---

## Features

- **Three capture modes**
  - **Manual:** tap the floating button to capture the current screen.
  - **Live:** start or pause continuous scanning and tap an underlined word to see its meaning. Scanning does not run automatically.
  - **Video:** scan subtitles while a video plays, then tap a word to look it up.
- **Share and clipboard input:** share text or an image to Kotoba Catch from any app, or analyze the text currently on your clipboard.
- **On-device OCR** with Google ML Kit, including furigana and vertical text layout.
- **Dictionary search** by kanji, kana, romaji, or meaning, with prefix matching and recent search history. Meanings can be shown in Indonesian or English, and both dictionaries can be installed at the same time.
- **Review queue:** collect words, edit meanings, filter by source, and export the list to CSV.
- **AnkiDroid integration:** send words as flashcards, with duplicate detection so the same word is not added twice.
- **Text-to-speech** for word readings when a Japanese voice is installed.
- **Themes:** light, dark, or follow the system. The design uses a paper-and-ink look with red seal accents.
- **Bilingual interface:** English and Indonesian, switchable in onboarding and settings, or auto-detected from the device language.

## Screenshots

<!-- Replace the file names below with your own screenshots. -->

| Dictionary | Review queue | Capture |
| :---: | :---: | :---: |
| ![Dictionary](docs/screenshots/search.jpg) | ![Queue](docs/screenshots/queue.jpg) | ![Capture](docs/screenshots/capture.jpg) |

| Word popup | Settings | About |
| :---: | :---: | :---: |
| ![Word popup](docs/screenshots/pop-up.jpg) | ![Settings](docs/screenshots/settings.jpg) | ![About](docs/screenshots/about.jpg) |

## How it works

1. **Capture.** A floating button or the Share sheet provides an image or text. The app captures the screen with Android's MediaProjection API, or receives the text directly.
2. **Recognize.** ML Kit reads Japanese text from the image, keeping furigana and line layout where possible.
3. **Segment.** The text is split into words with a longest-match segmenter, then normalized with a deinflector so conjugated forms like *tabeta* resolve to *taberu*.
4. **Look up.** Words are matched against the local dictionary database. Meanings are searched with an FTS4 full-text index.
5. **Save.** Pick the meanings you want, add the word to the queue, and send it to AnkiDroid when you are ready.

## Requirements

- Android 8.0 (API 26) or newer
- Android Studio or [CodeAssist](https://github.com/tyronscott/CodeAssist) to build from source (any recent Android toolchain works)
- A **JMdict** dictionary in Indonesian or English (download it in the app or from Releases, see [Setting up the dictionary](#setting-up-the-dictionary))
- Optional: [AnkiDroid](https://play.google.com/store/apps/details?id=com.ichi2.anki) for flashcard export
- Optional: a Japanese text-to-speech voice for pronunciation

## Getting started

### Install a build

Download the latest APK from the [Releases](../../releases) page, or build it yourself.

### Build from source

```bash
git clone https://github.com/<your-username>/kotoba-catch.git
cd kotoba-catch
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`. Install it with:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### First run

The onboarding walks you through four steps:

1. Choose your language and theme.
2. Download a dictionary (Indonesian, English, or both).
3. Connect AnkiDroid (optional, can be skipped).
4. Learn the three capture modes.

After onboarding, open the **Capture** tab, grant the overlay and notification permissions, and start a session. Tap the floating button over any app to capture.

## Setting up the dictionary

Kotoba Catch supports two JMdict dictionaries: one with **Indonesian** meanings and one with **English** meanings. You can install both. Only the active language is shown and searched, and you can switch at any time in onboarding or **Settings → Dictionary**.

There are two ways to install a dictionary.

**1. Download in the app (recommended).** In onboarding or **Settings → Dictionary**, tap **Download** for the language you want. The app downloads the file from the [v0.1.0 release](https://github.com/arjawa123/Kotoba-Catch/releases/download/v0.1.0/), extracts it, and imports it. Importing one language does not remove the other.

**2. Manually.** Download `jmdict_id.zip` (Indonesian) or `jmdict_english.zip` (English) from the [Releases](../../releases) page and extract it. Copy the folder to your phone, then use **Pick folder** in **Settings → Dictionary**. The importer finds the `term_bank_*.json` files anywhere inside the folder, so both zip layouts work.

The dictionary is stored in a local SQLite database. Import again from the same screen if you update the data.

## Connecting Anki

1. Install AnkiDroid.
2. Add the Kotoba Catch deck template, using one of these options:
   - Download [Kotoba.Catch.apkg](https://github.com/arjawa123/Kotoba-Catch/releases/download/v0.1.0/Kotoba.Catch.apkg) and open it with AnkiDroid.
   - Or search for **Kotoba Catch** in AnkiDroid's shared decks and download it.
3. In **Settings → Anki**, grant access and select the deck and note type.
4. Map the fields: kanji, reading, meaning, example sentence, and source.
5. Send words from the Queue or the word popup. Words already sent are skipped.

## Languages

The interface is available in:

- **English**
- **Indonesian**

Choose **Auto** (default), **English**, or **Indonesian** in onboarding or in **Settings → Language**. Auto follows the device language.

Dictionary meanings can be shown in either language: **Indonesian** (JMdict Indonesian) or **English** (JMdict English). Choose the meaning language in onboarding or **Settings → Dictionary**. Searching by meaning uses the active language too, so an English word like *go* only finds results when the English dictionary is active.

## Permissions and privacy

| Permission | Why it is needed |
| --- | --- |
| Display over other apps | To show the floating capture button and the word popup |
| Screen capture (MediaProjection) | To read text from the screen. Android asks for consent each session. |
| Notifications | To show the status of the running capture service |
| AnkiDroid read/write | To send flashcards to AnkiDroid |

- Text recognition runs **on your device** with Google ML Kit.
- Screenshots are processed in memory and are **not saved** to storage by the app.
- Captured text and your queue stay in the app's local database. Nothing is uploaded.
- Content that Android marks as protected (DRM / `FLAG_SECURE`) cannot be captured, and the app shows a message instead.

## Tech stack

- **Language:** Kotlin
- **UI:** Jetpack Compose with Material 3, plus Android Views for overlays
- **OCR:** Google ML Kit Text Recognition (Japanese)
- **Concurrency:** Kotlin Coroutines
- **Storage:** SQLite via `SQLiteOpenHelper` with an FTS4 index
- **Flashcards:** AnkiDroid ContentProvider API (no extra library)
- **Min SDK:** 26 · **Target SDK:** 35

## Project structure

```
app/src/main/java/id/kotobacatch/
├── capture/         # Floating button, capture service, live and video scanners
├── data/            # Database, dictionary import and search, queue, Anki repository
├── i18n/            # Language switching (Lang, tr())
├── share/           # Share sheet and clipboard entry point
├── speech/          # Text-to-speech
└── ui/              # Compose screens (Dictionary, Capture, Queue, Settings, About)
    ├── result/      # Word popup and capture result screens
    └── theme/       # Palette, typography, and shared components
```

## Roadmap

- [ ] Image preprocessing for low-contrast screens
- [ ] Guides for OEM battery and overlay settings
- [ ] Export log for troubleshooting
- [ ] Optional sync

## Credits and license

- Dictionary data: **JMdict**, © Electronic Dictionary Research and Development Group (EDRDG), used under the [Creative Commons Attribution-ShareAlike 4.0](https://creativecommons.org/licenses/by-sa/4.0/) license. The dictionary files attached to releases are redistributed under the same license. Keep this attribution with any copy you share.
- Text recognition: [Google ML Kit](https://developers.google.com/ml-kit).
- Flashcards: [AnkiDroid](https://github.com/ankidroid/Anki-Android).

This project is licensed under the **<!-- choose a license, e.g. MIT, Apache-2.0, or GPL-3.0 -->**. See [LICENSE](LICENSE).
