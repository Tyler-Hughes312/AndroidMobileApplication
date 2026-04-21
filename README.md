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

## Square Payments Setup

The app now uses Square for both seller onboarding and buyer payment authorization in the ticket marketplace.

### 1) Backend endpoints required

Implement these HTTPS endpoints on your backend:

- `POST /square/sellers/onboarding-link`
  - Request JSON:
    - `sellerUserId` (string)
    - `sellerEmail` (string)
  - Response JSON:
    - `sellerAccountId` (string)
    - `onboardingUrl` (string)
    - `status` (string, optional; example: `pending`)

- `POST /square/payments/authorize`
  - Request JSON:
    - `listingId` (number)
    - `buyerUserId` (string)
    - `amount` (number, USD amount)
    - `currency` (string, default `USD`)
  - Response JSON:
    - `paymentId` (string)
    - `status` (string, optional; example: `authorized`)

### 2) Configure backend auth + Square secrets

At minimum, your backend should have:

- `SQUARE_ACCESS_TOKEN`
- `SQUARE_APPLICATION_ID`
- `SQUARE_LOCATION_ID`
- `SQUARE_ENVIRONMENT` (`sandbox` or `production`)

Recommended:

- `SQUARE_WEBHOOK_SIGNATURE_KEY`
- `APP_BASE_URL` (for success/return links)

Do not hardcode these values in Android source.

### 3) Point Android app to your backend

Update the base URL passed to `SquarePaymentService` in:

- `app/src/main/java/com/yourapp/payment/SquarePaymentService.kt`

Current placeholder:

- `https://your-backend.example.com`

Replace with your real API host (example: `https://api.yourdomain.com`).

### 4) Seller onboarding flow in app

In the Post Ticket wizard:

- Seller enters payout email
- App calls `createSellerOnboardingLink(...)`
- Backend returns `onboardingUrl`
- Seller should complete Square onboarding (currently link is displayed in UI)

Production recommendation:

- Open `onboardingUrl` in a Custom Tab/WebView and validate completion state via backend.

### 5) Buyer payment flow in app

On ticket buy:

- App calls `authorizeBuyerPayment(...)`
- Backend returns `paymentId`
- App marks listing as paid/held in escrow state

### 6) Firestore/Room payment reference note

The listing model still stores this reference in the legacy field name:

- `paymentIntentId`

Even though Square is used now, this field is treated as a generic payment reference for backward compatibility with existing local/remote data.

### 7) Testing checklist

- Seller can connect Square account from Post Ticket payment step
- Buyer can authorize payment for an active listing
- Listing transitions to paid/held state
- Buyer can confirm ticket received and trigger payout release flow
