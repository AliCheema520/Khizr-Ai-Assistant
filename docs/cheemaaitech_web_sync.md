# KHIZR Android ↔ CheemaAiTech Website Cloud Sync Specification

> **Important Workspace Note**: The CheemaAiTech web repository is hosted separately from this Android codebase (`app/`). This document specifies the exact Firebase Authentication, Firestore Database, Security Rules, Profile Schema, and Voice Catalog contract implemented by KHIZR Android so CheemaAiTech Web syncs bidirectionally in real time.

---

## 1. Shared Firebase Project & Named Firestore Database

Both KHIZR Android and CheemaAiTech Web must connect to the same Firebase project and **named Firestore database**:

- **Firebase Project ID**: `gen-lang-client-0423185316`
- **Firestore Database ID**: `ai-studio-android-khizr-036e16cd-8229-4b7f-a7cf-15e63d8863ea` *(non-default named database)*
- **Authentication Provider**: Google Sign-In (`GoogleAuthProvider`) — must authenticate every user before reading/writing `/users/{userId}`

### Web Initialization (`firebase/firestore` v10+)

```ts
import { initializeApp } from 'firebase/app';
import { getAuth, GoogleAuthProvider } from 'firebase/auth';
import { initializeFirestore, getFirestore } from 'firebase/firestore';

export const KHIZR_FIRESTORE_DATABASE_ID =
  'ai-studio-android-khizr-036e16cd-8229-4b7f-a7cf-15e63d8863ea';

const app = initializeApp(firebaseConfig);
export const auth = getAuth(app);
export const googleProvider = new GoogleAuthProvider();
export const db = getFirestore(app, KHIZR_FIRESTORE_DATABASE_ID);
```

---

## 2. Canonical Collection & Document Schema (`/users/{userId}`)

Every authenticated user owns a single personal profile document at:

```
/users/{userId}
```

where `userId === auth.currentUser.uid`.

### Fields (Enforced by `firestore.rules` & `firebase-blueprint.json`)

| Field | Type | Required | Constraints / Rules |
|---|---|---|---|
| `userId` | `string` | Create & Update | Immutable; must equal `request.auth.uid` |
| `email` | `string` | Optional | 1..254 chars (omit when absent) |
| `fullName` | `string` | Create & Update | Trimmed, 1..80 chars |
| `preferredDisplayName` | `string` | Create & Update | Trimmed, 1..40 chars — used by KHIZR for greetings & prompts |
| `profilePictureData` | `string` | Optional | Must be `https://...` or `data:image/(jpeg\|png\|webp);base64,...` (`<= 140000` chars). Delete field (`deleteField()`) to remove avatar |
| `preferredLanguage` | `string` | Create & Update | One of `'AUTO' \| 'ENGLISH' \| 'ROMAN_URDU' \| 'URDU'` |
| `preferredVoiceId` | `string` | Create & Update | Must match the `preferredVoiceGender` category in Section 3 |
| `preferredVoiceGender` | `string` | Create & Update | `'MALE' \| 'FEMALE'` |
| `voiceRate` | `number` | Optional | `0.70` to `1.30` (default `0.94`) |
| `voicePitch` | `number` | Optional | `0.55` to `1.20` (default `0.72` for Algenib, `1.0` for Female) |
| `autoSpeak` | `boolean` | Optional | Default `true` |
| `responseStyle` | `string` | Optional | `'GENERAL' \| 'PROFESSIONAL' \| 'FRIENDLY' \| 'CREATIVE'` |
| `profileCompleted` | `boolean` | Create & Update | `true` once onboarding finishes |
| `createdAt` | `timestamp` | Create | `serverTimestamp()`, immutable on update |
| `updatedAt` | `timestamp` | Create & Update | `serverTimestamp()` on every write |

> **Security Rule Enforcement**:
> - `firestore.rules` forbids listing `/users` (`allow list: if false`).
> - `request.auth.uid == userId` is required for `get`, `create`, `update`, and `delete`.
> - Cross-category voice pairs (e.g. `preferredVoiceGender: 'FEMALE'` with `preferredVoiceId: 'Algenib'`) are rejected server-side by `firestore.rules`.

---

## 3. Dual Male & Female Voice Catalog Contract

CheemaAiTech Web must display the exact same genuine voice IDs and enforce identical gender pairing:

### Male Voices (`preferredVoiceGender = 'MALE'`)
| Voice ID | Label | Description |
|---|---|---|
| `Algenib` | Algenib (Male) | Deep • Cinematic • Composed Baritone *(Classic KHIZR default)* |
| `Charon` | Charon (Male) | Calm • Executive • Clear Informative Male |
| `Orus` | Orus (Male) | Firm • Focused • Crisp Authoritative Male |
| `Puck` | Puck (Male) | Natural • Warm • Conversational Male |

### Female Voices (`preferredVoiceGender = 'FEMALE'`)
| Voice ID | Label | Description |
|---|---|---|
| `Aoede` | Aoede (Female) | Warm • Natural • Expressive Female |
| `Kore` | Kore (Female) | Clear • Confident • Professional Female |
| `Zephyr` | Zephyr (Female) | Bright • Friendly • Welcoming Female |
| `Despina` | Despina (Female) | Smooth • Gentle • Calm Female |

**Voice Rule**: Never pitch-shift a Male Web Speech/TTS voice to imitate Female speech, and never silently overwrite `preferredVoiceId`.

---

## 4. Web Sync Implementation Reference (TypeScript)

```ts
import {
  doc,
  onSnapshot,
  setDoc,
  updateDoc,
  getDoc,
  serverTimestamp,
  deleteField,
} from 'firebase/firestore';

export type KhizrLanguageCode = 'AUTO' | 'ENGLISH' | 'ROMAN_URDU' | 'URDU';
export type KhizrVoiceGender = 'MALE' | 'FEMALE';

export const MALE_VOICE_IDS = ['Algenib', 'Charon', 'Orus', 'Puck'] as const;
export const FEMALE_VOICE_IDS = ['Aoede', 'Kore', 'Zephyr', 'Despina'] as const;

export interface KhizrUserProfile {
  userId: string;
  email?: string;
  fullName: string;
  preferredDisplayName: string;
  profilePictureData?: string;
  preferredLanguage: KhizrLanguageCode;
  preferredVoiceId: string;
  preferredVoiceGender: KhizrVoiceGender;
  voiceRate?: number;
  voicePitch?: number;
  autoSpeak?: boolean;
  responseStyle?: 'GENERAL' | 'PROFESSIONAL' | 'FRIENDLY' | 'CREATIVE';
  profileCompleted: boolean;
}

export function subscribeKhizrProfile(
  uid: string,
  onUpdate: (profile: KhizrUserProfile | null) => void,
  onError: (err: Error) => void
) {
  return onSnapshot(
    doc(db, 'users', uid),
    (snap) => onUpdate(snap.exists() ? (snap.data() as KhizrUserProfile) : null),
    onError
  );
}

export async function saveKhizrProfile(
  uid: string,
  profile: Omit<KhizrUserProfile, 'userId'>,
  removePicture = false
) {
  const ref = doc(db, 'users', uid);
  const existing = await getDoc(ref);
  if (existing.exists()) {
    await updateDoc(ref, {
      fullName: profile.fullName.trim().slice(0, 80),
      preferredDisplayName: profile.preferredDisplayName.trim().slice(0, 40),
      preferredLanguage: profile.preferredLanguage,
      preferredVoiceId: profile.preferredVoiceId,
      preferredVoiceGender: profile.preferredVoiceGender,
      ...(profile.voiceRate !== undefined ? { voiceRate: profile.voiceRate } : {}),
      ...(profile.voicePitch !== undefined ? { voicePitch: profile.voicePitch } : {}),
      ...(profile.autoSpeak !== undefined ? { autoSpeak: profile.autoSpeak } : {}),
      ...(profile.responseStyle ? { responseStyle: profile.responseStyle } : {}),
      profileCompleted: true,
      profilePictureData: removePicture || !profile.profilePictureData
        ? deleteField()
        : profile.profilePictureData,
      updatedAt: serverTimestamp(),
    });
  } else {
    await setDoc(ref, {
      userId: uid,
      ...(profile.email ? { email: profile.email } : {}),
      fullName: profile.fullName.trim().slice(0, 80),
      preferredDisplayName: profile.preferredDisplayName.trim().slice(0, 40),
      ...(profile.profilePictureData ? { profilePictureData: profile.profilePictureData } : {}),
      preferredLanguage: profile.preferredLanguage,
      preferredVoiceId: profile.preferredVoiceId,
      preferredVoiceGender: profile.preferredVoiceGender,
      voiceRate: profile.voiceRate ?? 0.94,
      voicePitch: profile.voicePitch ?? (profile.preferredVoiceGender === 'FEMALE' ? 1.0 : 0.72),
      autoSpeak: profile.autoSpeak ?? true,
      responseStyle: profile.responseStyle ?? 'GENERAL',
      profileCompleted: true,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }
}
```
