# AndroidNightlifeApp2

## Requirements

- macOS or Linux
- Android Studio (latest stable recommended)
- Android SDK Platform/API 36
- A connected Android device or emulator

## First Run After Pulling

Run this from the project root:

```bash
bash scripts/setup-dev.sh
```

What this does:

- Detects macOS vs Linux
- Installs Java 17 if needed
- Sets `JAVA_HOME` in your shell profile
- Verifies Java + Gradle wrapper
- Checks whether `local.properties` has `sdk.dir`

## If Android SDK Is Missing

The setup script can verify SDK config, but SDK installation is typically managed by Android Studio.

If needed:

1. Open the project in Android Studio.
2. Accept SDK install prompts.
3. Sync Gradle.
4. Run the `app` configuration.

## Useful Commands

```bash
./gradlew assembleDebug
./gradlew installDebug
./scripts/verify-env.sh
```
