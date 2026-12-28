# Soumili AI

A fresh Android voice-assistant project. This repository contains the new Soumili AI codebase; no legacy Srija AI source is reused.

## Current prototype
- Bengali speech input using the Android SpeechRecognizer (manual start button).
- Bengali TextToSpeech, preferring bn-BD and falling back to bn-IN when available.
- Launch shortcuts for Facebook, WhatsApp and Messenger.
- Contact picker using Android's system contact picker.
- Phone dialing through the system dialer; the user must initiate the call.
- Confirmation before opening social apps, sharing a prepared message, or opening a dialer with a number.
- Message sharing hands off to the selected app. Soumili does not press Send or publish automatically.
- Accessibility service is an early restricted scaffold. It is not yet connected to voice commands and is not full-device control.

## Bengali offline voice (Mithi via NekoSpeak)

Soumili can use the separately installed NekoSpeak Android Text-to-Speech engine for the offline Mithi Bengali voice. NekoSpeak is an independent open-source app; its APK and optional speech models are not bundled inside Soumili.

**Direct install (Android ARM64):**
[Download NekoSpeak 1.5.9 ARM64 APK](https://github.com/siva-sub/NekoSpeak/releases/download/v1.5.9/NekoSpeak-1.5.9-arm64.apk)

[Official NekoSpeak release page](https://github.com/siva-sub/NekoSpeak/releases/tag/v1.5.9) · [Source repository](https://github.com/siva-sub/NekoSpeak)

Setup:
1. Install the ARM64 APK above. If Android says the app cannot be installed, check that the phone uses a 64-bit ARM system and use the official release page to choose another APK variant.
2. Open NekoSpeak and download the optional **Mithi Edge** model from its Downloads screen.
3. In NekoSpeak, select **Mithi Edge** as the speech engine and **Charvi** (mithi:bn:charvi) as the Bengali voice.
4. Open Soumili. With internet unavailable, its next speech response should select NekoSpeak's Mithi engine if Android exposes the Charvi voice. If the engine or voice is unavailable, Soumili falls back to Android system TTS.

Mithi Edge requires a one-time model download; synthesis then runs locally. NekoSpeak's app code and bundled dependencies/models have separate license terms. Install and obtain models from the official NekoSpeak app/release; this repository links to the upstream APK rather than republishing it.

## Security boundaries
- Banking, mobile financial service and payment-app automation is intentionally unsupported.
- Do not read, capture, store, transmit or process OTPs, PINs, passwords, CVVs or banking screens.
- The current accessibility scaffold only permits a short allowlist of supported social/phone/contact packages. It does not control every Android app.
- Outgoing calls, messages and posts require the user to review and complete the final action in the target app.

## Not implemented yet
- Always-on wake-word detection for Soumili.
- Continuous active conversation and the Bye / Bye Soumili sleep/shutdown states.
- Reliable contact-name voice lookup and direct chat selection.
- Full Messenger/WhatsApp UI automation and Facebook publishing.
- General-purpose control of arbitrary apps.

## Model assets
Large ONNX model binaries are not committed. Add the exact model files under app/src/main/assets/kws/ only after validating the matching KWS model and pronunciation encoding. An English/Chinese KWS model is not Bengali-trained, so detection of Soumili is not guaranteed.

## Build
A GitHub Actions workflow builds a debug APK on every push to main and uploads it as a 14-day artifact when successful. Open the repository's Actions tab, select Build Soumili AI APK, open the latest successful run, and download the Soumili-AI-debug-apk artifact.

Android 8.0+ (minSdk 26). Do not commit API keys, tokens, passwords or signing keys.