# MANTU JEWELLERS — Setup & Deployment Guide

**Package:** `com.mantujewellers.billing`  
**Business:** MANTU JEWELLERS — BARAHAT, ISHIPUR, BHAGALPUR - 813206 (BHAGALPUR), BIHAR  
**GSTIN:** `10DFVPK0305H1ZS` (Immutable)  
**Developer:** Raman

---

## 1. Supabase Backend Setup
1. Create a Supabase project.
2. Run the SQL migration in `supabase/migrations/20261206000001_initial_schema.sql` using the Supabase SQL Editor or `supabase db push`.
3. Deploy the Edge Functions:
   - `supabase functions deploy activate-device`
   - `supabase functions deploy verify-license`
   - `supabase functions deploy revoke-device`
   - `supabase functions deploy notify-bill-sync`
4. Set Edge Function secrets (never embed `service_role` in the Android APK):
   - `SUPABASE_URL`
   - `SUPABASE_ANON_KEY`
   - `SUPABASE_SERVICE_ROLE_KEY`
   - `FCM_SERVER_KEY` (optional, for push notifications)
5. Insert a license row into `public.licenses` with the SHA-256 hash of your chosen activation key (`max_devices = 3`, `status = 'ACTIVE'`).
6. Create Auth users in Supabase Auth and corresponding rows in `public.profiles` (`role = 'OWNER'` or `'STAFF'`).

## 2. Android App Configuration
1. Add to `local.properties` (never commit secrets to Git):
   ```properties
   SUPABASE_URL=https://<your-project>.supabase.co
   SUPABASE_ANON_KEY=<your-anon-key>
   ```
   *(Alternatively, configure them on first launch via "Supabase Server Setup" on the Login screen.)*
2. Build & install:
   - Debug: `./gradlew assembleDebug`
   - Release (R8 enabled): `./gradlew assembleRelease`
3. For production Play Store / sideload distribution, configure a release `signingConfig` in `app/build.gradle.kts` using environment variables or a local keystore outside Git.

## 3. Pending Real-World Confirmations
1. Shop mobile number (currently unconfigured; ON/OFF toggle in Settings).
2. Whether mobile number should appear on invoice (defaults OFF).
3. Physical printer model and default paper size (A4 default; A5 and Thermal 80mm supported).
4. Counter internet availability (offline-first Room + WorkManager queue handles intermittent connectivity).
5. Exchange GST treatment (currently `AFTER_EXCHANGE_PROVISIONAL` pending CA confirmation).
6. HUID workflow confirmation.
7. Final minimum Android version after physical device verification (currently API 26 / Android 8.0).
