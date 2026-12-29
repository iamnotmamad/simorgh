<p align="center">
  <img src="Android/src/app/src/main/res/drawable/ic_app_logo.png" width="120" alt="لوگوی سیمرغ">
</p>

<div dir="rtl" markdown="1">

# سیمرغ

**زبان:** فارسی | [English](README.md)

سلام و خوش آمدید! خوشحالیم که سیمرغ را انتخاب کرده‌اید.

سیمرغ یک اپلیکیشن کاملاً مستقل و از پایه طراحی‌شده برای اندروید است که تجربهٔ کاربری فارسی و راست‌چین در اولویت آن قرار دارد و قابلیت‌های گفت‌وگوی هوشمند (ایجنت)، مهارت‌ها (Skills) و ابزارهای MCP را نیز در بر می‌گیرد.

**سیمرغ چیست و چه چیزی نیست:** سیمرغ اپلیکیشنی کاملاً متفاوت از Google AI Edge Gallery است؛ نه فورک، نه نسخهٔ ترجمه‌شده و نه بازسازی آن. تنها اشتراک سیمرغ با آن پروژه، فناوری‌های زیربنایی یکسان است: موتور استنتاج روی دستگاه LiteRT-LM و کتابخانه‌های استاندارد Jetpack اندروید. باقی بخش‌ها — رابط کاربری، سامانهٔ ایجنت و مهارت‌ها، مدیریت مدل‌ها و تجربهٔ کلی کاربر — به‌طور مستقل برای سیمرغ توسعه داده شده‌اند.

سیمرغ مدل‌های زبانی را مستقیماً روی گوشی شما اجرا می‌کند؛ بدون نیاز به اینترنت و بدون ارسال داده به سرورهای خارجی. کافی است مدل دلخواه خود را دانلود کنید و از گفت‌وگو با آن لذت ببرید.

</div>

<p align="center">
  <a href="https://github.com/iamnotmamad/simorgh/actions/workflows/build.yml"><img src="https://github.com/iamnotmamad/simorgh/actions/workflows/build.yml/badge.svg" alt="وضعیت ساخت"></a>
  <img src="https://img.shields.io/badge/License-Apache--2.0-blue.svg" alt="مجوز: آپاچی ۲٫۰">
  <img src="https://img.shields.io/badge/Android-minSdk%2028-brightgreen.svg" alt="اندروید، حداقل نسخه ۲۸">
</p>

<p align="center">
  <a href="https://cafebazaar.ir/app/org.persia.simorgh.lab"><img src="docs/store-badges/cafebazaar-logo.png" height="40" alt="لوگوی کافه‌بازار" style="vertical-align: middle;"> <b>دریافت از کافه‌بازار</b></a>
  &nbsp;·&nbsp;
  <a href="https://myket.ir/app/org.persia.simorgh.lab"><img src="docs/store-badges/myket-logo.png" height="40" alt="لوگوی مایکت" style="vertical-align: middle;"> <b>دریافت از مایکت</b></a>
</p>

<div dir="rtl" markdown="1">

## ویژگی‌ها

- **اجرای مدل‌های زبانی روی گوشی:** مدل‌ها را دانلود یا وارد (Import) کنید و کاملاً روی دستگاه با آن‌ها گفت‌وگو کنید؛ گفت‌وگوی چندمرحله‌ای با مدل، پاسخ‌های تک‌مرحله‌ای با قالب‌های آماده و نمایش زندهٔ پاسخ‌ها در کنار یکدیگر قرار گرفته‌اند.
- **مدیریت مدل‌ها:** فهرست مدل‌ها را مشاهده کنید، مدل‌ها را دانلود یا وارد کنید (`.litertlm`) و وضعیت دانلود و آماده‌سازی آن‌ها را پیگیری کنید. فهرست مدل‌ها هنگام اجرا از پوشهٔ `model_allowlists/` این مخزن دریافت می‌شود تا نسخه‌های قدیمی‌تر برنامه نیز بتوانند به‌درستی کار کنند؛ نسخهٔ داخلی جایگزین نیز در مسیر `Android/src/app/src/main/assets/model_allowlist.json` قرار دارد.
- **گفت‌وگوی ایجنت با مهارت‌ها و MCP:** مهارت‌های داخلی برنامه همراه آن عرضه می‌شوند (در پوشهٔ `assets/skills/`) و شما می‌توانید مهارت‌های دلخواه خودتان و سرورهای MCP را نیز به برنامه اضافه کنید.
- **بنچمارک:** مدل‌ها را با ابزار بنچمارک داخلی اجرا و با یکدیگر مقایسه کنید.
- **اقدامات موبایل:** ترجمه روی دستگاه و امکانات مشابه، بدون نیاز به اینترنت.
- **فارسی در اولویت، انگلیسی نیز پشتیبانی می‌شود:** رابط کاربری کاملاً فارسی و راست‌چین است و زبان انگلیسی نیز در کنار آن پشتیبانی می‌شود.
- **نسخه‌های فروشگاهی:** نسخه‌های بازار، مایکت و عمومی (`public`) آماده شده‌اند؛ در حال حاضر تفاوت آن‌ها تنها در تنظیمات فروشگاه برای امتیازدهی است.

## فناوری‌ها

Kotlin و Jetpack Compose · استنتاج LiteRT-LM / MediaPipe ·‎ Hilt‏ ·‎ Protobuf و DataStore‏ ·‎ CameraX‏ ·‎ ML Kit GenAI (AI Core)‏ ·‎ MCP Kotlin SDK‏ ·‎ Ktor

`compileSdk 36` · `targetSdk 35` · `minSdk 28` · JDK 21

## ساخت پروژه

پیش‌نیازها: نسخهٔ 21 جاوا (JDK 21) و Android SDK. ریشهٔ پروژهٔ Gradle در پوشهٔ `Android/src/` قرار دارد (ماژول منفرد `:app`).

<div dir="ltr">

```bash
cd Android/src

# ساخت APK نسخهٔ دیباگ (در ویندوز از gradlew.bat استفاده کنید)
./gradlew assembleDebug

# ساخت AAB نسخهٔ انتشار برای هر فروشگاه
./gradlew assembleBazarRelease
./gradlew assembleMyketRelease
./gradlew assemblePublicRelease
```

</div>

تست‌های واحد JVM در مسیر `Android/src/app/src/test/java/com/simorgh/` قرار دارند. برای اجرای تست‌ها همراه با ساخت نسخه دیباگ، از پوشه `Android/src` این دستور را اجرا کنید:

```bash
./gradlew testDebugUnitTest assembleDebug
```

### امضای نسخهٔ انتشار

امضای نسخه‌های انتشار از فایل `Android/src/app/keystore.properties` خوانده می‌شود که **به‌عمد** در این مخزن قرار ندارد. برای ساخت نسخهٔ امضاشده، لطفاً فایل نمونهٔ [`keystore.properties.example`](Android/src/app/keystore.properties.example) را با نام `keystore.properties` در همان پوشه کپی کنید، فایل کلید (keystore) خود را در کنار آن قرار دهید و مقادیر دلخواهتان را وارد نمایید. برای ساخت نسخهٔ دیباگ نیازی به این فایل نیست.

**توجه مهم:** لطفاً هرگز فایل‌های کلید، رمزها یا `keystore.properties` را در مخزن ثبت نکنید؛ این مخزن عمومی است.

### انتشار در فروشگاه‌ها

- **مایکت:** فایل AAB نسخهٔ انتشار را مستقیماً بارگذاری کنید.
- **کافه‌بازار:** ابتدا فایل AAB را با ابزار خارجی `bundlesigner` به فایل `.bin` تبدیل و امضا کنید، سپس فایل نهایی را بارگذاری نمایید. (این ابزار در این مخزن توزیع نمی‌شود.)

## ساختار پروژه

<div dir="ltr">

```
.
├── Android/src/                 ریشهٔ پروژهٔ Gradle (ماژول منفرد :app)
│   └── app/src/main/
│       ├── java/com/simorgh/    کد برنامه (runtime/، customtasks/agentchat/، ui/، ...)
│       ├── assets/              فهرست داخلی مدل‌ها + مهارت‌های داخلی + tos.json
│       ├── res/                 منابع ظاهری، فونت‌ها، آیکون‌ها، مقادیر انگلیسی + values-fa/
│       └── proto/               تعریف‌های Protobuf (تاریخچهٔ گفت‌وگو، تنظیمات، مهارت‌ها، MCP، ...)
├── model_allowlists/            فهرست مدل‌های ارائه‌شده هنگام اجرا (به‌ازای هر نسخهٔ برنامه)
└── LICENSE                      مجوز آپاچی ۲٫۰
```

</div>

## نکات مهم برای نگهدارنده

- برنامه‌های منتشرشده فهرست مدل‌ها را هنگام اجرا از نشانی `raw.githubusercontent.com/iamnotmamad/simorgh/main/model_allowlists` دریافت می‌کنند (به فایل `ModelManagerViewModel.kt` مراجعه کنید). لطفاً فایل‌های نسخه‌های قدیمی را نگه دارید تا برنامه‌های نصب‌شدهٔ قبلی از کار نیفتند. اگر نام این مخزن تغییر کرد، لطفاً این نشانی را در کد به‌روزرسانی فرمایید.
- برای تغییرات مربوط به برنامه، فایل داخلی `assets/model_allowlist.json` را ویرایش کنید و نسخهٔ قدیمی و تکراری دیگری در ریشهٔ مخزن قرار ندهید.
- افزایش شمارهٔ نسخه (`versionCode` / `versionName`) در بخش `defaultConfig` فایل `Android/src/app/build.gradle.kts` انجام می‌شود.
- افزونهٔ google-services فیسبیس با حالت `apply false` تعریف شده است؛ برای ساخت برنامه نیازی به فایل `google-services.json` نیست.

## مشارکت

خوشحال می‌شویم در توسعهٔ سیمرغ همراه ما باشید. لطفاً پیش از ارسال درخواست مشارکت، راهنمای [CONTRIBUTING.md](CONTRIBUTING.md) را مطالعه فرمایید. اگر سؤال یا پیشنهادی دارید، خوشحال می‌شویم آن را با ما در میان بگذارید.

## قدردانی و مجوز

سیمرغ اپلیکیشنی مستقل است که بر پایهٔ موتور استنتاج روی دستگاه LiteRT-LM و کتابخانه‌های Jetpack اندروید ساخته شده است؛ این پروژه فورک Google AI Edge Gallery نیست و وابستگی به گوگل ندارد. سیمرغ تحت مجوز آپاچی نسخهٔ ۲٫۰ منتشر می‌شود؛ متن کامل مجوز در فایل [LICENSE](LICENSE) موجود است.

نام‌هایی مانند Gemma و Gemini و سایر نام‌های تجاری، متعلق به مالکان آن‌ها هستند و این پروژه وابستگی به گوگل ندارد.

امیدواریم تجربهٔ خوبی با سیمرغ داشته باشید.

</div>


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
