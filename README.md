# MY BUSINESS – Business Management System

An offline-first, production-ready native Android business management application built with **Kotlin**, **Jetpack Compose**, **Material 3**, and **Room SQLite**.

## Core Features

1. **Home Dashboard**: Real-time Total Sales, Total Orders, Total Payments, Outstanding Dues, Today/Week/Month summaries, Low-Stock alert banner, Recent Orders, and Recent Payments.
2. **Items & Orders**:
   - **Add Order**: Customer name & mobile (with quick customer picker), order date, multi-product line items (KG & BDT price/KG), automatic subtotal & grand total, notes, and atomic stock deduction.
   - **Order Details**: Excel-style horizontally scrollable sales table + mobile card view, search, date/product filters, sorting, full order inspection, editing, deletion (with stock restoration), and single-order PDF invoice sharing.
   - **Products & Inventory**: Pre-seeded with 9 initial date varieties (`MEDJOOL`, `SUKKARI (ROTAB)`, `SUKKARI (MUFATTAL)`, `AJWA`, `MARYAM (IRANI)`, `MABROOM (MARYAM)`, `DABBAS`, `SAFAWI (MARYAM)`, `KAMRANGA (MARYAM)`). Add, edit, and delete products with unlimited custom categories, stock additions/deductions, low-stock alerts, and full stock adjustment history.
3. **Payment & Customer Management**:
   - Record, edit, and delete payments via Cash, bKash, Nagad, Rocket, Bank, or Other with optional Transaction IDs and notes.
   - Automatic paid/remaining due calculation with strict validation preventing overpayment or invalid amounts.
   - Unique customer ledger showing purchase history, payment history, and outstanding balance.
4. **Sell Dashboard**: Daily, Weekly, Monthly, and All-Time sales analytics, sales trend bar chart, product-wise sales, customer-wise sales, payment method breakdown, and one-tap PDF report export.
5. **Settings & Data Safety**:
   - Instant **Bangla (বাংলা)** and **English** localization.
   - **System / Light / Dark** theme modes.
   - Business Profile (`BDT ৳`), 4-digit App Lock PIN, Notification toggles, Complete JSON Backup & Restore with schema validation, Excel-compatible UTF-8 BOM CSV exports, and PDF report generation.

---

## Step-by-Step GitHub Setup & Automatic APK Build

This repository includes `.github/workflows/android-build.yml` to automatically build a working Android APK on GitHub Actions whenever code is pushed to `main` or `master` (or triggered manually).

### 1. Push Project to GitHub
```bash
git init
git add .
git commit -m "Initial commit: MY BUSINESS Android app"
git branch -M main
git remote add origin https://github.com/<YOUR_USERNAME>/<YOUR_REPO>.git
git push -u origin main
```

### 2. Automatic APK Build
- Immediately after pushing to `main` or `master`, GitHub Actions starts the **Android APK Build** workflow.
- You can also run it manually anytime from the **Actions** tab → **Android APK Build** → **Run workflow**.
- The workflow installs JDK 21, configures the Android SDK, accepts SDK licenses, runs `./gradlew :app:testDebugUnitTest`, and builds `app/build/outputs/apk/debug/app-debug.apk`.

### 3. How to Download the Built APK
1. Open your repository on GitHub and click the **Actions** tab.
2. Click the latest completed **Android APK Build** workflow run.
3. Scroll down to the **Artifacts** section.
4. Click **`my-business-debug-apk`** to download the ZIP containing `my-business-debug.apk`.
5. Extract the ZIP and install `my-business-debug.apk` on any Android 8.0+ (SDK 26+) device.

### 4. Future Modifications & Automatic Rebuilds
- Every time you commit and push changes to `main` or `master` (new features, UI updates, bug fixes), GitHub Actions automatically runs tests and builds a fresh APK artifact with zero manual configuration needed.

### 5. Optional: Configuring Signed Release APKs via GitHub Secrets
Never commit signing keystores or passwords to Git. To enable automatic signed release APK builds (`my-business-release-apk`), add these three **Repository Secrets** under **Settings → Secrets and variables → Actions**:
1. `KEYSTORE_BASE64`: Base64-encoded upload keystore (`base64 -w 0 my-upload-key.jks`).
2. `STORE_PASSWORD`: Keystore password.
3. `KEY_PASSWORD`: Key password for the `upload` alias.

---

## Local Development (Android Studio)
- Open the root directory in **Android Studio** (JDK 21, Android SDK 36, Min SDK 26).
- Run `./gradlew :app:testDebugUnitTest` for unit & Robolectric database tests.
- Run `./gradlew :app:assembleDebug` to build the debug APK locally.
