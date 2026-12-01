# JARVIS Mobile

A hybrid Android assistant project designed for an Android phone.

## Initial goals
- Native Android application (Kotlin)
- Dark, neon-inspired JARVIS interface
- Voice input and spoken responses using Android speech services
- Local notes and simple memory stored on-device
- Optional online AI connection, configured by the user
- Build APK automatically with GitHub Actions

## Device compatibility
The project targets ordinary Android devices and will include 32-bit ARM compatibility where supported. Features that require a network connection will be clearly separated from offline features.

## Build
The Android project and automated build workflow are being added. When the first workflow is ready, open **Actions** in this repository to see the APK build result.

## Security
Never commit API keys, passwords, access tokens, or other secrets to this repository. Do not put private credentials directly in the APK.
