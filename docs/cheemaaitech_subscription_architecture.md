# CheemaAiTech Subscription, Payment Webhook, Admin & APK Distribution Architecture

> **Workspace Boundary Note**: The external CheemaAiTech Next.js / web application, live Safepay / Stripe merchant secrets, and production Google Play / upload release keystore are **not** stored inside this Android repository. This specification defines the exact server contract so CheemaAiTech Web and KHIZR Android share one zero-trust Firebase backend.

---

## 1. Shared Firebase Project & Database

- **Firebase Project ID**: `gen-lang-client-0423185316`
- **Firestore Database ID**: `ai-studio-android-khizr-036e16cd-8229-4b7f-a7cf-15e63d8863ea`
- **Auth**: Google Sign-In (`GoogleAuthProvider` / Jetpack `CredentialManager`)

---

## 2. Subscription Tiers & Entitlement Mapping

> **Policy Status:** No free customer plan. Credit allowances, Lifetime credit renewal policy, and payment provider selection/integration remain **PENDING APPROVAL**. Do not invent unapproved credit counts.

| Plan Code | Price (USD) | Billing | Validity | Credits | Max Devices | Server Docs Updated |
|---|---:|---|---|---|---|---|
| `OWNER` | Internal | Owner UID (`/config/owner`) | Permanent | **Unlimited** | `5` (default) | `/config/owner` + `/entitlements/{uid}` |
| `MONTHLY` | `$20` | Monthly | `+30 days` (`expiresAtMillis`) | `PENDING_APPROVAL` | `2` | `/subscriptions/{uid}` + `/entitlements/{uid}` + `/credit_wallets/{uid}` |
| `YEARLY` | `$90` | Annual | `+365 days` (`expiresAtMillis`) | `PENDING_APPROVAL` | `3` | `/subscriptions/{uid}` + `/entitlements/{uid}` + `/credit_wallets/{uid}` |
| `LIFETIME` | `$350` | One-time | `isLifetime = true`, `expiresAtMillis = null` | Renewal policy `PENDING_APPROVAL` | `5` | `/subscriptions/{uid}` + `/entitlements/{uid}` + `/credit_wallets/{uid}` |

### Server-Side Enforcement Rules
1. **Android & Web Clients Never Write Entitlements**: `firestore.rules` sets `allow create, update, delete: if false;` on `/entitlements/{userId}`, `/subscriptions/{userId}`, `/credit_wallets/{userId}`, `/credit_ledger/{txId}`, `/topups/{orderId}`, `/payments/{paymentId}`, and `/admin_audit_logs/{logId}`.
2. **Webhook Verification**: Payment webhooks from Stripe (`stripe-signature`) or Safepay/PayFast (`X-SFPY-SIGNATURE` HMAC verification) MUST be verified inside HTTPS Cloud Functions before using the **Firebase Admin SDK** to update `/subscriptions/{uid}` and `/entitlements/{uid}`.
3. **Lifetime Immunity Rule**:
   - Scheduled expiry jobs and webhook downgrade handlers **MUST** check:
     ```ts
     if (sub.isLifetime === true || sub.planCode === 'LIFETIME') {
       // Never expire or downgrade from monthly/yearly cleanup jobs
       return;
     }
     ```
4. **Account-Linked Identity**: Every checkout session passes `firebaseUid = auth.currentUser.uid` in gateway metadata so the account unlocks seamlessly across Android and CheemaAiTech Web.

---

## 3. Android Release Metadata & Checksum Verification (`/releases/android`)

When hosting a signed Release APK on CheemaAiTech (`https://cheemaaitech.com/khizr/download`):
- Write `/releases/android` via Admin SDK:
  ```json
  {
    "versionName": "1.0.0",
    "versionCode": 1,
    "downloadUrl": "https://cheemaaitech.com/downloads/khizr-v1.0.0-release.apk",
    "sha256": "<exact-64-char-sha256-of-signed-apk>"
  }
  ```
- Signed-in clients may `get` `/releases/android` (`firestore.rules` denies `list` and all client writes).
