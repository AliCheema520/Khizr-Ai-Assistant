# KHIZR Physical Android Device Verification Checklist

> **Important**: Automated JVM/Robolectric unit tests and Firestore emulator tests **do not** replace physical-device testing. Every item below starts as **NOT TESTED** until verified on a real Android phone.

## A. Microphone
- [ ] First-time `RECORD_AUDIO` permission dialog appears only when user taps Mic / Wake-Word.
- [ ] Denying permission shows a clear, non-crashing explanation and respects user choice.
- [ ] Granting permission enables immediate voice capture.
- [ ] Repeated sequential voice commands work without freezing.
- [ ] Incoming phone call / another app taking microphone suspends capture cleanly.
- [ ] Disabling/revoking microphone permission in Android Settings stops capture cleanly.
- [ ] Stop and Restart voice session recover cleanly.

## B. Wake-Word (`KhizrWakeWordService`)
> **Known Architecture Limitation**: Current wake-word uses looping Android `SpeechRecognizer` inside a `foregroundServiceType="microphone"` service, NOT a dedicated low-power offline DSP hotword engine (e.g. Porcupine / openWakeWord). Expect potential OS recognition chimes, throttling/busy errors, and higher battery usage compared to hardware DSP wake-word engines.
- [ ] "Hey KHIZR" triggers activation reliably across quiet and moderate noise.
- [ ] Measure false activations over 30 minutes of normal speech/TV audio.
- [ ] Recognition failure (`ERROR_NO_MATCH`, `ERROR_RECOGNIZER_BUSY`, offline) backs off cleanly.
- [ ] Foreground notification clearly displays live status with working **Pause / Resume / Stop** buttons.
- [ ] Battery usage monitored for 1 hour with screen on and screen off.

## C. Continuous Voice Loop
- [ ] Start KHIZR voice session -> say `"WhatsApp kholo."` -> confirm WhatsApp opens.
- [ ] Return / speak next command -> confirm KHIZR re-arms after TTS playback finishes.
- [ ] Execute 3+ sequential commands without tapping mic between turns.
- [ ] Test **Pause**, **Resume**, and **Stop** controls.
- [ ] Test app backgrounding, screen lock, phone call interruption, and OEM battery optimization (Samsung/Xiaomi/Oppo/Vivo).

## D. Google Sign-In & Multi-User Isolation
- [ ] New Google account sign-in -> lands on first-time profile setup -> saves under exact Firebase UID.
- [ ] Existing Google account sign-in -> restores display name, language, voice, and theme.
- [ ] Cancelled Google Sign-In returns cleanly with no crash or phantom login.
- [ ] Airplane mode login failure displays clear error message.
- [ ] Sign out -> sign in with second Google account -> confirm zero cross-account profile/data bleed.

## E. Dual Male & Female TTS Playback
- [ ] Preview & switch between **Male** (`Algenib`, `Charon`, `Orus`, `Puck`) and **Female** (`Aoede`, `Kore`, `Zephyr`, `Despina`) voices.
- [ ] Test English, Roman Urdu, and Urdu script responses.
- [ ] Verify female voice is genuinely distinct (not pitch-shifted male voice) on both Gemini neural TTS and native Android fallback voices.
- [ ] Verify audio interruption (incoming call / headset unplug) and saved voice restoration after app restart.

## F. Opt-In Notification Access (`KhizrNotificationReaderService`)
- [ ] Rationale clearly explains why Notification Access is optional before opening Android Settings.
- [ ] Status reflects enabled/disabled state accurately upon returning to the app.
- [ ] Hidden/encrypted/summary notifications (e.g. `"3 new messages"`, `"Sensitive notification content hidden"`) are reported honestly rather than bypassed.
- [ ] Disabling/disconnecting clears the in-memory notification buffer immediately.

## G. MediaProjection Screen Understanding (`KhizrScreenCaptureService`)
- [ ] Consent dialog appears every session on `"Share Screen"` / `"KHIZR, meri screen ko samjho"`.
- [ ] Cancelling consent leaves screen sharing off cleanly.
- [ ] Persistent Android status-bar notification appears while active with a working **Stop** button.
- [ ] Single-frame capture analyzes visible UI accurately after switching to another app.
- [ ] Screen lock, system stop, or app termination revokes projection and clears state immediately.
- [ ] Confirm zero video recording is written to device storage.

## H. WhatsApp & Dialer Handoffs
- [ ] `"Ali ka WhatsApp chat kholo"` resolves exact contact; duplicate `"Ali"` entries pause and ask the user to choose (`1`, `2`, etc.).
- [ ] Reply drafting previews the exact recipient and text and requires explicit user confirmation before sending/opening draft.
- [ ] `"Sara ko call karo"` confirms contact + phone number and opens Android `ACTION_DIAL` (never auto-places calls).
- [ ] Missing WhatsApp or denied `READ_CONTACTS` produces a clear, honest message.

## I. Live Open-Meteo Weather & Command Regressions
- [ ] Fetch live weather for Lahore, Karachi, Islamabad, London, Dubai — verify temp, feels-like, humidity, wind, rain probability, hourly, 7-day forecast, and updated timestamp match current conditions.
- [ ] Test optional `"My Area"` coarse location grant and denial fallback.
- [ ] Test airplane mode timeout error (must show error, never fake weather values).
- [ ] Confirm `"Why is my battery draining fast?"` routes to chat (not weather).
- [ ] Confirm `"Google par Lahore weather search karo"` routes to web search (not weather).
- [ ] Confirm `"WhatsApp kholo, Ali ka chat kholo, latest accessible message parho aur reply draft karo."` preserves Ali context and stops for confirmation/body.
