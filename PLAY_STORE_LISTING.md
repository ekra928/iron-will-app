# Google Play Store Listing & Release Checklist — Iron Will – No Relapse

**Package Name:** `com.ironwill.norelapse`  
**Version Name:** `1.0.0`  
**Min SDK:** `26` (Android 8.0)  
**Target SDK:** `36` (Android 16)

---

## 1. Google Play Store Listing Metadata

* **App Title (23 / 30 characters max, policy compliant):**
  `Iron Will – No Relapse`
* **Short Description (78 / 80 characters max):**
  `Offline discipline tracker with streak timer, goals, encrypted journal & stats.`
* **Category:** `Health & Fitness` *(or `Lifestyle`)*
* **Tags:** Habit tracker, self-discipline, sobriety/streak counter, private journal
* **Content Rating Notes:** No user-generated social feeds, no ads, no in-app purchases, no violence/gambling.

### Full Description

> Build lasting self-discipline with **Iron Will – No Relapse**, a privacy-focused offline habit and streak tracker designed to keep you focused every single day.
>
> **Key Features:**
> * **Live Streak Timer & Discipline Ranks:** Track your active streak down to the second and advance through progressive discipline levels.
> * **Target Goals & Custom Milestones:** Choose preset day challenges (7, 14, 30, 90+ days) or create custom goals with visual progress tracking.
> * **Private Encrypted Journal:** Record daily reflections, urges overcome, and victories. Entries are encrypted locally using AES-256-GCM backed by Android Keystore, with optional 4-digit PIN (PBKDF2) and biometric lock.
> * **Calendar Heatmap & Progress Reports:** Review weekly and monthly discipline scores, streak history, and visual trends.
> * **Home Screen Widget & Daily Reminders:** Stay grounded with a resizable home-screen widget and optional local check-in notifications restored automatically after device restarts.
> * **100% Offline & Portable JSON Backups:** Zero accounts, zero ads, and zero cloud tracking. Export and validate full JSON backups whenever you switch devices.

### Initial Release Notes (`1.0.0`)

```text
Initial production release of Iron Will – No Relapse:
• Real-time streak timer, discipline ranks, and custom goals
• AES-256-GCM encrypted Private Journal with optional PIN & biometric lock
• Weekly & monthly progress reports, calendar heatmap, and achievements
• Home screen widget and daily local check-in reminders
• Validated JSON backup export and restore
```

---

## 2. Google Play Data Safety Checklist (Based Strictly on Actual App Behavior)

* **Does your app collect or share any of the required user data types?**  
  **No** — All data stays strictly on the user's device; the app has no `INTERNET` permission, no backend server, no analytics SDK, and no advertising SDK.
* **Is all of the user data collected by your app encrypted in transit?**  
  Not applicable (zero network transmission / no data collected).
* **Do you provide a way for users to request that their data be deleted?**  
  Not applicable for server data (none collected); users can delete all local data anytime via **Settings → Reset All Data** or uninstalling.
* **Note on User-Initiated Actions:** Manual SAF backup exports (`CreateDocument`), clipboard copies, and Android system share sheet image sharing are initiated explicitly by the user under OS user consent.

---

## 3. Store Graphics & Icon Specifications

* **App Icon (`512 × 512 px`, 32-bit PNG, max 1024 KB, no alpha transparency issues on Play listing):**
  * Existing adaptive icon in codebase: `res/mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml` referencing `@drawable/ic_launcher_background` and `@drawable/ic_launcher_foreground`, plus rasterized densities (`mdpi` through `xxxhdpi`).
  * Export a flat `512 × 512 px` PNG composite of `ic_launcher_background` + `ic_launcher_foreground` for the Play Console Store Icon slot (do not add badges like `"#1"`, `"Free"`, or `"New"`).
* **Feature Graphic (`1024 × 500 px`, JPEG or 24-bit PNG, no alpha):**
  * Required for publishing on Google Play; keep key visuals/text inside a safe center margin avoiding the outer ~15%.
* **Screenshots (Minimum 2 Phone Screenshots required; recommend 4–6):**
  * Phone (`16:9` or `9:16`, e.g., `1080 × 1920 px` or `1080 × 2400 px`, PNG/JPEG): Home streak timer, Target Goals, Encrypted Story Journal (with lock or entries), Calendar Heatmap / Progress Report, Settings & Themes.
  * Tablet (`7-inch` and `10-inch`, e.g., `1200 × 1920 px` / `1600 × 2560 px`) recommended to showcase the adaptive `NavigationRail` layout on `>= 600dp` screens.

---

## 4. Google Play Console Pre-Upload Checklist

1. **Create & Store Permanent Release Keystore** (one-time; must use `-alias upload`):
   ```bash
   keytool -genkeypair -v -keystore my-upload-key.jks -alias upload \
     -keyalg RSA -keysize 2048 -validity 10000
   ```
   Back up `my-upload-key.jks` and passwords in multiple encrypted offline vaults; never commit `.jks` files to Git.
2. **Add GitHub Actions Repository Secrets:**
   * `RELEASE_KEYSTORE_BASE64` (`base64 -w 0 my-upload-key.jks`)
   * `RELEASE_STORE_PASSWORD`
   * `RELEASE_KEY_PASSWORD`
3. **Run CI Workflow & Download Artifacts:**
   * Trigger **Build & Verify Iron Will Release (APK & AAB)** on `main`.
   * Download `IronWill-NoRelapse-Play-AAB` (`IronWill-NoRelapse.aab`) for Google Play Console and `IronWill-NoRelapse-Release-APK` (`IronWill-NoRelapse.apk`) for device verification.
4. **Google Play App Signing:**
   * Enroll in Play App Signing using your upload key (`upload`), host `PRIVACY_POLICY.md` at a public HTTPS URL (e.g., GitHub Pages or repository link), complete Data Safety + Content Rating + Target Audience declarations, and upload `IronWill-NoRelapse.aab` to Internal Testing first before Production rollout.
