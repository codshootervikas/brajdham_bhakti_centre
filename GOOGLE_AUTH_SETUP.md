# Google Authentication & Supabase Setup Guide

## 1. Android App Identifiers & SHA-1 Fingerprints
- **Android Package Name:** `com.vikas.brajdhambhakticentre`
- **Debug SHA-1 Fingerprint (extracted from your local debug keystore):**
  `D3:2E:02:C1:15:5D:43:3E:EA:EE:43:0C:14:A3:EE:6D:CE:E1:6F:C4`
- **Release SHA-1 Fingerprint:** Run this on your release keystore before Play Store upload:
  ```powershell
  keytool -list -v -keystore path\to\your-release-key.jks -alias your-key-alias
  ```

## 2. Google Cloud Console Configuration
1. Open [Google Cloud Console → APIs & Services → Credentials](https://console.cloud.google.com/apis/credentials).
2. Configure the **OAuth consent screen** (External, App name: `Brajdham Bhakti Centre`).
3. Create an **Android OAuth 2.0 Client ID**:
   - Package name: `com.vikas.brajdhambhakticentre`
   - SHA-1: `D3:2E:02:C1:15:5D:43:3E:EA:EE:43:0C:14:A3:EE:6D:CE:E1:6F:C4` (add a second Android client for your Release SHA-1).
4. Create a **Web application OAuth 2.0 Client ID**:
   - Authorized redirect URI: `https://wtcgvylzyviclxtjmfzj.supabase.co/auth/v1/callback`
   - Copy the **Web Client ID** (ends in `.apps.googleusercontent.com`) and **Web Client Secret**.

## 3. Supabase Dashboard Configuration
1. Run `supabase/migrations/005_google_registration_fields.sql` in **SQL Editor** (after `001`–`004`).
2. Go to **Authentication → Providers → Google**:
   - Enable **Google**.
   - Paste your **Web Client ID** and **Web Client Secret**.
   - Under **Authorized Client IDs** (for native Android Credential Manager), add your **Web Client ID** (and Android Client ID if needed).

## 4. Configure Android `gradle.properties`
Add your Web Client ID to `gradle.properties`:
```properties
GOOGLE_WEB_CLIENT_ID=YOUR_WEB_CLIENT_ID.apps.googleusercontent.com
```
*(Note: Never place your Web Client Secret or Supabase Secret Key in `gradle.properties`.)*

Rebuild and run the Android app!
