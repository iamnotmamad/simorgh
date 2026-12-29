<p align="center">
  <img src="Android/src/app/src/main/res/drawable/ic_app_logo.png" width="120" alt="Simorgh logo">
</p>

<h1 align="center">Simorgh</h1>

<p align="center">
  Persian-localized on-device AI app — run large language models directly on your Android phone.
</p>

<p align="center">
  <a href="https://github.com/iamnotmamad/simorgh/actions/workflows/build.yml"><img src="https://github.com/iamnotmamad/simorgh/actions/workflows/build.yml/badge.svg" alt="Build"></a>
  <img src="https://img.shields.io/badge/License-Apache--2.0-blue.svg" alt="License: Apache-2.0">
  <img src="https://img.shields.io/badge/Android-minSdk%2028-brightgreen.svg" alt="Android minSdk 28">
</p>

<p align="center">
  <b>English</b> | <a href="README.fa.md">فارسی</a>
</p>

<p align="center">
  <a href="https://cafebazaar.ir/app/org.persia.simorgh.lab"><img src="docs/store-badges/cafebazaar-logo.png" height="40" alt="Cafe Bazaar logo" style="vertical-align: middle;"> <b>Cafe Bazaar</b></a>
  &nbsp;·&nbsp;
  <a href="https://myket.ir/app/org.persia.simorgh.lab"><img src="docs/store-badges/myket-logo.png" height="40" alt="Myket logo" style="vertical-align: middle;"> <b>Myket</b></a>
</p>

نسخه پایدار سیمرغ رو از کافه‌بازار (https://cafebazaar.ir/app/org.persia.simorgh.lab) یا مایکت (https://myket.ir/app/org.persia.simorgh.lab) بگیر. سورس فعلاً باگ منطقی داره؛ برای استفاده روزمره نسخه فروشگاه رو نصب کن.

Simorgh is an independent on-device AI app for Android, designed from the ground up
around a Persian-first (Farsi UI, RTL) user experience — with agent chat, a skills
system, and MCP tool support built in.

> **What Simorgh is — and is not.** Simorgh is a completely different app from
> Google AI Edge Gallery; it is not a fork, port, or Persian translation of it.
> The only things the two projects share are the same underlying technologies:
> the LiteRT-LM on-device inference engine and standard Android Jetpack libraries.
> Everything else — UI, agent/skill system, model management, and user
> experience — is developed independently for Simorgh.

Models run locally on the device — no cloud required.

## Features

- **On-device LLMs** — download or import models (`.litertlm`) and chat entirely on the phone,
  including multi-turn LLM chat, single-turn prompt templates, and streaming responses.
- **Model manager** — browse the model catalog, download/import models, track download and
  initialization status. The catalog is served at runtime from
  [`model_allowlists/`](model_allowlists/) in this repo (versioned per app version, so older
  installs keep working); a bundled fallback lives in
  `Android/src/app/src/main/assets/model_allowlist.json`.
- **Agent chat with Skills & MCP** — built-in skills ship in
  `Android/src/app/src/main/assets/skills/` (`SKILL.md` + scripts that run in a WebView) and
  can be extended with custom skills and MCP servers.
- **Benchmarks** — run and compare models with the built-in benchmark screens.
- **Mobile actions** — on-device translation and related tasks.
- **Persian first, English supported** — `fa` / `en` locales, RTL enabled.
- **Store flavors** — `bazar`, `myket`, and `public` builds (currently differ only in
  rating-store configuration).

## Tech stack

Kotlin + Jetpack Compose · LiteRT-LM / MediaPipe inference · Hilt · Protobuf/DataStore ·
CameraX · ML Kit GenAI (AI Core) · MCP Kotlin SDK · Ktor

`compileSdk 36` · `targetSdk 35` · `minSdk 28` · JDK 21 toolchain

## Building

Prerequisites: JDK 21 and the Android SDK. The Gradle project root is `Android/src/`
(single module `:app`).

```bash
cd Android/src

# Debug APK (Linux/macOS; use gradlew.bat on Windows)
./gradlew assembleDebug

# Release AABs per store flavor
./gradlew assembleBazarRelease
./gradlew assembleMyketRelease
./gradlew assemblePublicRelease
```

JVM unit tests live under `Android/src/app/src/test/java/com/simorgh/`. Run them, together with a debug build, from `Android/src`:

```bash
./gradlew testDebugUnitTest assembleDebug
```

### Release signing

Release signing is read from `Android/src/app/keystore.properties`, which is **not** in this
repo (by design — see `.gitignore`). To sign a release build, copy
[`keystore.properties.example`](Android/src/app/keystore.properties.example) to
`keystore.properties`, place your keystore next to it, and fill in your own values.
Debug builds work without it.

> ⚠️ Never commit keystores, `keystore.properties`, passwords, or any other secrets.

### Store release flow

- **Myket:** upload the release `.aab` as-is.
- **Cafe Bazaar:** re-sign the `.aab` with the external `bundlesigner` jar to produce a
  `.bin`, then upload the `.bin`. (The signer jar is not distributed in this repo.)

## Project structure

```
.
├── Android/src/                 Gradle project root (single module :app)
│   └── app/src/main/
│       ├── java/com/simorgh/    App code (runtime/, customtasks/agentchat/, ui/, ...)
│       ├── assets/              Bundled model list + built-in skills + tos.json
│       ├── res/                 Drawables, fonts, mipmaps, values/ (en) + values-fa/
│       └── proto/               Protobuf schemas (chat history, settings, skills, MCP, ...)
├── model_allowlists/            Runtime-served model catalogs (per app version)
└── LICENSE                      Apache-2.0
```

## Notes for maintainers

- Released apps fetch model catalogs at runtime from
  `raw.githubusercontent.com/iamnotmamad/simorgh/main/model_allowlists`
  (see `ModelManagerViewModel.kt`). Keep the versioned JSON files for old app versions.
  If this repository is renamed/forked, update that URL accordingly.
- Edit the bundled catalog in `assets/model_allowlist.json` for app changes — do not
  reintroduce a stale copy at the repo root.
- Version bumps (`versionCode` / `versionName`) go in `defaultConfig` of
  `Android/src/app/build.gradle.kts`.
- Firebase's google-services plugin is declared with `apply false`; no
  `google-services.json` is needed to build.

## Credits & License

Simorgh is an independent app built on the LiteRT-LM on-device inference engine
and Android Jetpack libraries. It is not a fork of Google AI Edge Gallery, and it
is not affiliated with Google. This project is released under the Apache
License 2.0 — see [LICENSE](LICENSE).

Gemma, Gemini, and other product names are trademarks of their respective owners.


---

## 🔗 Persia Bot — Find us everywhere · پرشیا بات رو همه‌جا پیدا کنین

- **GitHub:** [@iamnotmamad](https://github.com/iamnotmamad)
- **Telegram channel · کانال تلگرام:** [@persiabot_org](https://t.me/persiabot_org)
- **Instagram · اینستاگرام:** [@persia.bot.official](https://www.instagram.com/persia.bot.official/)
- **Twitter/X · توییتر:** [@persiabot](https://x.com/persiabot)
- **YouTube · یوتیوب:** [@persiabot](https://youtube.com/@persiabot)
- **Hugging Face:** [@mamadmm](https://huggingface.co/mamadmm)
- **Simorgh on Cafe Bazaar · سیمرغ در کافه‌بازار:** [org.persia.simorgh.lab](https://cafebazaar.ir/app/org.persia.simorgh.lab)
- **Simorgh on Myket · سیمرغ در مایکت:** [org.persia.simorgh.lab](https://myket.ir/app/org.persia.simorgh.lab)
