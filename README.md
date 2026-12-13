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
  <b>English</b> | <a href="#fa">فارسی</a> | <a href="README.fa.md">نسخهٔ فارسی</a>
</p>

Simorgh is a fork of Google's [AI Edge Gallery](https://github.com/google-ai-edge/gallery),
fully localized for Persian-speaking users (Farsi UI, RTL), with agent chat, a skills system,
and MCP tool support built on top of the upstream on-device inference stack
(LiteRT-LM / MediaPipe). Models run locally on the device — no cloud required.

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

There are no unit-test sources; a successful build is the verification step.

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

Simorgh is a Persian-localized fork of Google's
[AI Edge Gallery](https://github.com/google-ai-edge/gallery). Upstream code remains
under the Apache License 2.0 — see [LICENSE](LICENSE).

Gemma, Gemini, and other product names are trademarks of their respective owners.
This project is not affiliated with Google.

---

<a id="fa"></a>

<div dir="rtl" markdown="1">

## فارسی

سلام و خوش آمدید! خوشحالیم که سیمرغ را انتخاب کرده‌اید.

سیمرغ نسخهٔ فارسی‌سازی‌شدهٔ «AI Edge Gallery» گوگل است که مدل‌های زبانی را مستقیماً روی گوشی شما اجرا می‌کند؛ بدون نیاز به اینترنت و بدون ارسال داده به سرورهای خارجی. نسخهٔ کامل فارسی این راهنما در فایل [README.fa.md](README.fa.md) موجود است.

### ویژگی‌ها

- **اجرای مدل‌های زبانی روی گوشی:** دانلود یا وارد کردن مدل‌ها (`.litertlm`)، گفت‌وگوی چندمرحله‌ای و پاسخ‌های تک‌مرحله‌ای با قالب‌های آماده، کاملاً آفلاین و روی دستگاه.
- **مدیریت مدل‌ها:** مشاهدهٔ فهرست مدل‌ها، دانلود و وارد کردن آن‌ها و پیگیری وضعیتشان. فهرست مدل‌ها هنگام اجرا از پوشهٔ `model_allowlists/` دریافت می‌شود تا نسخه‌های قدیمی‌تر برنامه نیز پشتیبانی شوند.
- **گفت‌وگوی ایجنت با مهارت‌ها و MCP:** مهارت‌های داخلی همراه برنامه عرضه می‌شوند (`assets/skills/`) و افزودن مهارت‌های دلخواه و سرورهای MCP نیز امکان‌پذیر است.
- **بنچمارک و اقدامات موبایل:** مقایسهٔ مدل‌ها با بنچمارک داخلی و ترجمه روی دستگاه بدون نیاز به اینترنت.
- **فارسی در اولویت، انگلیسی هم پشتیبانی می‌شود:** رابط کاملاً فارسی و راست‌چین، همراه با زبان انگلیسی.
- **نسخه‌های فروشگاهی:** بازار، مایکت و عمومی (`public`).

### فناوری‌ها

Kotlin و Jetpack Compose · استنتاج LiteRT-LM / MediaPipe ·‎ Hilt‏ ·‎ Protobuf و DataStore‏ ·‎ CameraX‏ ·‎ ML Kit GenAI (AI Core)‏ ·‎ MCP Kotlin SDK‏ ·‎ Ktor — ‏`compileSdk 36` · `targetSdk 35` · `minSdk 28` · JDK 21

### ساخت پروژه

پیش‌نیازها: JDK 21 و Android SDK. ریشهٔ پروژهٔ Gradle در پوشهٔ `Android/src/` است.

<div dir="ltr">

```bash
cd Android/src
./gradlew assembleDebug
./gradlew assembleBazarRelease
./gradlew assembleMyketRelease
./gradlew assemblePublicRelease
```

</div>

تست واحدی در پروژه وجود ندارد؛ موفقیت فرایند ساخت، معیار اصلی صحت تغییرات است.

### امضای نسخهٔ انتشار و انتشار در فروشگاه‌ها

فایل `keystore.properties` به‌عمد در این مخزن قرار ندارد. برای ساخت نسخهٔ امضاشده، نمونهٔ [`keystore.properties.example`](Android/src/app/keystore.properties.example) را کپی کنید و مقادیر خودتان را وارد نمایید. **توجه مهم:** لطفاً هرگز کلیدها و رمزها را در مخزن ثبت نکنید. برای مایکت فایل AAB مستقیم بارگذاری می‌شود و برای کافه‌بازار ابتدا باید آن را با ابزار خارجی `bundlesigner` به فایل `.bin` تبدیل کنید.

### ساختار پروژه و نکات نگهداری

کد برنامه در `Android/src/app/src/main/java/com/simorgh/`، دارایی‌های داخلی (فهرست مدل‌ها و مهارت‌ها) در `assets/` و فهرست مدل‌های ارائه‌شده هنگام اجرا در `model_allowlists/` قرار دارند. جزئیات کامل در [نسخهٔ فارسی README](README.fa.md) آمده است. برنامه‌های منتشرشده فهرست مدل‌ها را از `raw.githubusercontent.com/iamnotmamad/simorgh` دریافت می‌کنند؛ اگر نام مخزن تغییر کرد، لطفاً این نشانی را در `ModelManagerViewModel.kt` به‌روزرسانی فرمایید.

### مشارکت و مجوز

خوشحال می‌شویم در توسعهٔ سیمرغ همراه ما باشید؛ راهنمای [CONTRIBUTING.md](CONTRIBUTING.md) را مطالعه فرمایید. سیمرغ نسخهٔ فارسی‌سازی‌شدهٔ [AI Edge Gallery](https://github.com/google-ai-edge/gallery) گوگل است و کدهای بالادستی تحت مجوز آپاچی ۲٫۰ در فایل [LICENSE](LICENSE) منتشر شده‌اند. نام‌های تجاری متعلق به مالکان آن‌ها هستند و این پروژه وابستگی به گوگل ندارد.

امیدواریم تجربهٔ خوبی با سیمرغ داشته باشید.

</div>
