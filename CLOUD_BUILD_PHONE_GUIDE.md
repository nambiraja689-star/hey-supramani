# Build Signed Release APK From Your Android Phone (No PC Required)

Your project already configures release signing securely in `app/build.gradle.kts` using environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`, and key alias `upload`) — no passwords or keys are hardcoded anywhere.

Follow these steps in **Chrome on your Android phone** (or the GitHub mobile app) to build and download a properly signed release APK using GitHub Actions.

## 1. Push This Project to a Private GitHub Repository
1. Export or connect this project to a **private** GitHub repository (using the GitHub option in AI Studio).
2. Confirm `.github/workflows/build-release.yml` is present in the repository.

## 2. Generate Your Upload Keystore in the Cloud (No PC)
1. Open your repository on GitHub in Chrome (enable **Desktop site** if needed).
2. Tap **Code → Codespaces → Create codespace on main**.
3. Wait for the browser terminal to load, then run:
   ```bash
   keytool -genkeypair -v -keystore my-upload-key.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
   base64 -w 0 my-upload-key.jks > keystore.b64
   ```
4. Copy the contents of `keystore.b64` (you can run `cat keystore.b64`), and **remember the keystore password and key password** you entered.
5. Delete the temporary files before closing the Codespace (`rm -f my-upload-key.jks keystore.b64`), or back up `my-upload-key.jks` somewhere safe offline (you need the same keystore to update your app later). Never commit `.jks` or `.b64` files to GitHub — `.gitignore` already blocks `*.jks` and `*.keystore`.

## 3. Add Encrypted Signing Secrets on GitHub
1. In your repository, go to **Settings → Secrets and variables → Actions → New repository secret**.
2. Add these 3 secrets exactly as named:
   - `UPLOAD_KEYSTORE_BASE64` — the single-line base64 output from step 2
   - `STORE_PASSWORD` — your keystore password
   - `KEY_PASSWORD` — your key password (same as `STORE_PASSWORD` if PKCS12)

## 4. Run the Release Build & Download Your APK
1. Open the **Actions** tab on your phone.
2. Select **Build Signed Release APK → Run workflow**.
3. When it finishes with a green checkmark, scroll to **Artifacts** and tap **`hey-supramani-release-apk`** to download the signed `app-release.apk` (unzip it with your phone's Files app and install).
4. Also download **`build-verification-report`** to inspect:
   - Signing certificate SHA-1 / SHA-256 and validity dates
   - `zipalign` 16 KB page alignment check
   - Package ID (`com.aistudio.heysupramani.kqvrmt`), `minSdk 24`, `targetSdk 37`
   - Exact merged permission list

## 5. Before Installing on Your Samsung Phone
- **Uninstall any previous debug-signed copy** of `Hey Supramani` (`com.aistudio.heysupramani.kqvrmt`) first, or Android will show `"App not installed"` due to a signing-key mismatch.
- **Firebase App Check (optional for Gemini):** Copy the release certificate **SHA-1** from `build-verification-report.txt` and add it under Firebase Console → Project Settings → Your Android App so release attestation matches your upload key.
- **About Google Play Protect:** A release APK signed with your own key avoids debug-key and future-date `debug.keystore` problems, **but Play Protect approval is not guaranteed** for sideloaded APKs that declare `BIND_ACCESSIBILITY_SERVICE`, `RECORD_AUDIO`, `FOREGROUND_SERVICE_MICROPHONE`, and `READ_CONTACTS`. Do **not** disable Play Protect; to clear warnings legitimately, distribute through Google Play Console or remove the optional Accessibility service if you don't need cross-app navigation and typing.
