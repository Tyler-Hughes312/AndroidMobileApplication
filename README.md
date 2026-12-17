# AndroidNightlifeApp2

Android app for nightlife discovery, chat, and ticket exchange with Firebase-backed data, auth, and cloud functions.

## Quick Start (Fresh Clone)

From the project root:

```bash
bash scripts/setup-dev.sh
```

Then:

1. Open the project in Android Studio.
2. Let Gradle sync finish.
3. Run the `app` configuration on an emulator or device.

If you only need to run the Android app locally, this is usually enough.

## What You Need Installed

- macOS or Linux
- Android Studio (latest stable recommended)
- Android SDK Platform 36
- A connected Android device or emulator
- Git

Optional (needed for Firebase Functions work):

- Node.js 24 (functions runtime target)
- npm

## Project Setup in Detail

### 1) Clone the repository

```bash
git clone <your-repo-url>
cd AndroidNightlifeApp2
```

### 2) Run the setup script

```bash
bash scripts/setup-dev.sh
```

This script:

- Detects OS (`Darwin`/`Linux`)
- Installs or verifies Java 17
- Exports `JAVA_HOME` in your shell profile
- Verifies the Gradle wrapper
- Checks Android SDK wiring in `local.properties`

### 3) Open in Android Studio

- Open the repository folder.
- Accept prompts for Android SDK/tool installation if shown.
- Wait for Gradle sync to complete.

Android Studio will generate `local.properties` if missing.

### 4) Confirm environment

```bash
bash scripts/verify-env.sh
```

### 5) Build / install

```bash
./gradlew assembleDebug
./gradlew installDebug
```

## Firebase Configuration

Client credentials are not in git. Use your own Firebase project.

1. Create or select a Firebase project.
2. Register an Android app with package `edu.UC3M.whereuat`.
3. Download `google-services.json` and save it as `app/google-services.json`. `app/google-services.json.example` shows the expected shape.
4. Put your Maps SDK key in `google_maps_api_key` in `app/src/main/res/values/strings.xml`.
5. Set the default project in `.firebaserc` before deploying rules or functions.

Places and Stripe keys belong in Firebase Functions secrets, not in the repo.

## Cloud Functions Setup (Optional)

Only required if you are working on server-side map cache refresh or other Firebase function changes.

### 1) Install dependencies

```bash
cd functions
npm install
cd ..
```

### 2) Set required secret

```bash
npx -y firebase-tools@latest functions:secrets:set GOOGLE_PLACES_API_KEY
```

### 3) Deploy functions, Firestore rules, and indexes

```bash
npx -y firebase-tools@latest deploy --only functions,firestore
```

### 4) Useful functions commands

```bash
cd functions
npm run build
npm run serve
npm run verify:refreshCityViewport
cd ..
```

## Features Requiring Extra Backend Setup

### Stripe Payments

The Android app uses Firebase callable functions for Stripe Connect:

- `createStripeSellerOnboarding` creates/reuses a seller Express account and opens Stripe onboarding.
- `createStripeCheckoutSession` creates a buyer Checkout Session for the selected ticket.
- `stripeWebhook` listens for `checkout.session.completed` and marks the listing as paid/held.
- `releaseStripeSellerPayout` transfers funds to the connected seller after the buyer confirms receipt.

Set these Firebase secrets before deploying functions:

```bash
npx -y firebase-tools@latest functions:secrets:set STRIPE_SECRET_KEY
npx -y firebase-tools@latest functions:secrets:set STRIPE_WEBHOOK_SECRET
npx -y firebase-tools@latest functions:secrets:set STRIPE_RETURN_BASE_URL
```

`STRIPE_RETURN_BASE_URL` should be a valid HTTPS URL used for Stripe success, cancel, and onboarding return pages. For local prototype testing, use a Firebase Hosting URL or another temporary HTTPS page.

Deploy after setting secrets:

```bash
npx -y firebase-tools@latest deploy --only functions,firestore
```

## Common Commands

From repository root:

```bash
# Verify local setup
bash scripts/verify-env.sh

# Build app debug APK
./gradlew assembleDebug

# Install on connected device/emulator
./gradlew installDebug

# Compile tests
./gradlew testClasses
```

## Troubleshooting

### `local.properties with sdk.dir is missing`

Open the project once in Android Studio and let it generate `local.properties`.

### Java version issues

Re-run:

```bash
bash scripts/setup-dev.sh
```

Then restart terminal/Android Studio to ensure `JAVA_HOME` is loaded.

### Gradle not executable

```bash
chmod +x gradlew
```

### Firebase deploy fails

- Confirm Firebase CLI auth (`npx -y firebase-tools@latest login`).
- Confirm your active Firebase project in `.firebaserc`.
- Confirm required secrets are set.

## Repository Layout (High Level)

- `app/` - Android application module
- `functions/` - Firebase Cloud Functions (TypeScript)
- `scripts/` - local setup/verification scripts
- `firestore.rules` and `firestore.indexes.json` - Firestore security/index config
- `storage.rules` - Cloud Storage security rules
