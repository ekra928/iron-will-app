# Privacy Policy — Iron Will – No Relapse

**Effective Date:** November 28, 2026  
**Developer Contact:** mafujurrahmanekramul@gmail.com  
**Package Name:** `com.ironwill.norelapse`

## 1. Overview

Iron Will – No Relapse is an offline-first habit and self-discipline tracking application. The app does not require an account, does not include advertising, and does not transmit your personal data to external servers.

## 2. Data Stored Locally on Your Device

All app data is stored strictly on your device in private application storage (Room SQLite database and Jetpack DataStore):

* **Streak & Habit Tracking Data:** Current streak start timestamp, best streak duration, relapse count, archived streak history records, custom quotes, badge preferences, selected app theme, active goal targets, custom goals, daily discipline scores, and unlocked achievement IDs.
* **Private Journal Entries:** Titles, written reflections, categories, mood tags, streak day count at the time of entry, and timestamps.
* **App Preferences & Reminder Schedule:** Daily reminder toggle and chosen reminder time, plus optional Journal Lock settings.

## 3. Journal Encryption & Security

* **Encrypted At Rest:** Private Journal entry titles and contents are encrypted inside the local Room database using **AES-256-GCM** authenticated encryption backed by the **Android Keystore** (`iron_will_journal_data_key`).
* **Private Journal Lock (Optional):** If you enable the 4-digit PIN lock, your PIN is hashed with **PBKDF2WithHmacSHA256** (120,000 iterations, random 16-byte salt) and encrypted with a separate Android Keystore key (`iron_will_journal_pin_key`). Plaintext PINs are never saved.
* **Biometric Unlock (Optional):** When enabled, identity verification is handled directly by the Android operating system's `BiometricPrompt` / `FingerprintManager` APIs. Iron Will never reads, accesses, or stores biometric templates or raw fingerprint/face data.
* **Cloud Auto-Backup Disabled:** Android automatic cloud backup and device-to-device data extraction are disabled (`android:allowBackup="false"`, `backup_rules.xml`, and `data_extraction_rules.xml`) so encrypted app databases and preferences are not silently synced to external cloud backups.

## 4. Permissions Used

Iron Will requests only permissions strictly required for optional features:

* `POST_NOTIFICATIONS` (Android 13+, optional runtime permission): Used only to display your daily check-in reminders and milestone/achievement notifications if you turn reminders on.
* `RECEIVE_BOOT_COMPLETED`: Used to restore your locally scheduled daily reminder alarm after your phone restarts.
* `USE_BIOMETRIC`: Used solely when you opt in to unlock your Private Journal with fingerprint/face authentication.

The app does **not** declare `INTERNET` permission and does **not** access contacts, location, camera, microphone, or shared external media storage.

## 5. Manual Backup Export & Import

* **Portable JSON Backups:** You may manually export your streak history, goals, daily scores, preferences, and decrypted Private Journal entries into a JSON file via Android's Storage Access Framework (`CreateDocument`) or copy it to the clipboard.
* **Important Warning About Portable Backups:** Exported JSON files contain readable journal text so they can be restored on a new device or fresh installation. Store exported backup files safely; anyone with access to an exported JSON file can read its contents.
* **Important Warning About Android Keystore Loss:** Android Keystore encryption keys are bound to your app installation on your device and are permanently erased by Android if you uninstall the app or clear app storage. Encrypted entries cannot be recovered after uninstalling or clearing data unless you exported a JSON backup beforehand.

## 6. Third-Party Sharing & Analytics

* **No Data Collection or Sharing:** Iron Will includes no third-party advertising SDKs, no analytics trackers, and no crash-reporting uploads.
* **User-Initiated Image Sharing:** When you tap Share on the home streak card or progress report, the app generates a PNG image in private cache (`cache/shared/`) and opens Android's system share sheet (`FileProvider`) so only the apps you explicitly choose receive that image. Shared images include streak/score statistics and quotes—never private journal entries.

## 7. Data Deletion

You have complete control over your local data at all times:

* Delete individual journal entries, custom goals, or archived streak records directly in the app.
* Erase all local app data at once via **Settings → Reset All Data** (or Android **App Info → Clear Storage**).
* Uninstalling the app permanently removes all local databases, preferences, and Android Keystore keys from your device.

## 8. Changes to This Policy

Updates to this Privacy Policy will be published alongside updated releases in the official project repository (`https://github.com/ekra928/iron-will-app`) and linked from the Google Play Store listing.
