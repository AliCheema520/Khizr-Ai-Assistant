# CheemaAiTech Admin Dashboard & Signed Release APK Checklist

> **Boundary Status**: External companion web portal, merchant credentials, production upload keystore (`my-upload-key.jks`), and HTTPS APK hosting are **outside** this Android repository and remain **BLOCKED BY EXTERNAL DEPENDENCY**.

---

## 1. Admin Dashboard Backend Authorization Contract (Zero-Trust)

Never protect Admin actions by hiding UI pages alone. Every Admin API route must:
1. Verify the caller's Firebase ID Token (`Authorization: Bearer <idToken>`) with `admin.auth().verifyIdToken(token)`.
2. Enforce role claim `decoded.admin === true` (or `decoded.role in ["SUPER_ADMIN", "BILLING_ADMIN"]`), returning HTTP `403` otherwise.
3. Write an immutable audit entry to `/admin_audit_logs/{logId}` (`actorUid`, `action`, `targetUid`, `before`, `after`, `timestamp`).
4. Keep `/payments`, `/admin_audit_logs`, `/subscriptions`, `/entitlements`, `/config`, and `/releases` locked from direct client writes in `firestore.rules`.

### Required Admin API Endpoints
| Endpoint | Role | Purpose |
|---|---|---|
| `GET /api/admin/users?q=&cursor=` | `SUPER_ADMIN`, `SUPPORT` | List users (Firebase UID, account status, current tier). |
| `POST /api/admin/subscriptions/:uid/grant` | `SUPER_ADMIN` | Grant/revoke Monthly, Yearly, or Lifetime with mandatory reason & audit log. |
| `PUT /api/admin/config/pricing` | `SUPER_ADMIN`, `BILLING_ADMIN` | Update `/config/app_config` / `/config/pricing` (`monthlyUsd: 20`, `yearlyUsd: 90`, `lifetimeUsd: 350`, no free customer plan; credit allowances & Lifetime renewal policy pending approval). |
| `GET /api/admin/payments?status=` | `SUPER_ADMIN`, `BILLING_ADMIN` | View verified transactions, failed charges, refunds, and webhook event IDs. |
| `POST /api/admin/releases/android` | `SUPER_ADMIN` | Publish verified signed Release APK metadata (`versionName`, `versionCode`, `downloadUrl`, `sha256`, `notes`). |
| `GET /api/admin/audit-logs` | `SUPER_ADMIN` | Read immutable administrator action history. |

---

## 2. Signed Production Release APK Workflow (Manual — Never Commit Keys)

Current repository state:
- `my-upload-key.jks` is **NOT** present in this workspace.
- `.env` is **NOT** present in this workspace.
- Only `debug` APK (`app/build/outputs/apk/debug/app-debug.apk`, signed with `debug.keystore`) is built. **Do NOT publish the Debug APK as a production download.**

### Steps You Perform Externally:
1. **Generate upload keystore safely on your machine** (store offline backup):
   ```bash
   keytool -genkeypair -v -keystore my-upload-key.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
   ```
2. **Provide signing secrets via CI / environment** (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) — never commit passwords to Git.
3. **Add `com.aistudio.khizr.kzrmqx.play` to Firebase** and place the generated `app/src/release/google-services.json` (release build uses `applicationIdSuffix = ".play"`).
4. **Build signed Release APK**:
   ```bash
   ./gradlew :app:assembleRelease
   ```
5. **Verify signature & metadata**:
   ```bash
   apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
   aapt2 dump badging app/build/outputs/apk/release/app-release.apk | grep package
   sha256sum app/build/outputs/apk/release/app-release.apk
   ```
6. **Upgrade test on physical Android device**:
   - Install previous version, sign in, save profile/voice/theme/notes.
   - Install new signed Release APK over previous version (`adb install -r`).
   - Confirm profile, conversations, notes, voice, and theme remain preserved.
7. **Publish APK & checksum** to HTTPS storage (`https://cheemaaitech.com/downloads/...`) and write `/releases/android` via Admin SDK using the exact `sha256` hash.
