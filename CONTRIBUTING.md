# Contributing to Simorgh

Thanks for your interest! Contributions are welcome.

## Build

Prerequisites: JDK 21 and the Android SDK. The Gradle project root is `Android/src/`.

```bash
cd Android/src
./gradlew assembleDebug          # Linux/macOS (use gradlew.bat on Windows)
```

See [README.md](README.md) for flavors, release signing, and project layout.
There are no unit-test sources — a successful build is the verification step.

## Guidelines

- Keep changes focused; describe what and why in the pull request.
- UI text goes in `res/values/strings.xml` (English) with Persian overrides in
  `res/values-fa/strings.xml`.
- **Never commit secrets**: no keystores, `keystore.properties`, passwords, tokens,
  or `google-services.json`. They are blocked by `.gitignore` — if you have to
  force-add one, stop.
- Built-in agent skills live in `Android/src/app/src/main/assets/skills/`
  (`SKILL.md` + scripts). Runtime model catalogs live in `model_allowlists/`.

## Reporting issues

Use the issue templates. Include the app version, device/Android version,
and relevant (sanitized) logs for bugs.
