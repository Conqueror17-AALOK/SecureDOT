<div align="center">
  <img src="securedot/shared/branding/securedot-logo.jpg" alt="SecureDot Logo" width="112" />
  <h1>SecureDot</h1>
  <p><strong>Privacy-first, offline-capable scam detection for India — in Marathi, Hindi, and English.</strong></p>

  <p>
    <img src="https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026–35)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android API 26-35" />
    <img src="https://img.shields.io/badge/Kotlin-2.1.10-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.1.10" />
    <img src="https://img.shields.io/badge/Jetpack%20Compose-2025.02.00-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
    <img src="https://img.shields.io/badge/LiteRT%20(TFLite)-1.2.0-FF6F00?style=flat-square&logo=tensorflow&logoColor=white" alt="LiteRT" />
    <img src="https://img.shields.io/badge/Python-3.12-3776AB?style=flat-square&logo=python&logoColor=white" alt="Python 3.12" />
    <img src="https://img.shields.io/badge/TechFiesta%20'27-FT--02-0F172A?style=flat-square" alt="TechFiesta '27 FT-02" />
  </p>

  <p><em>Team MetaWiz · DMFT580_MetaWiz · TechFiesta ’27 (Track FT-02)</em></p>
</div>

---

## Overview

**SecureDot** helps everyday smartphone users in India recognize suspected scams — fake KYC links, digital arrest threats, UPI QR pay-as-receive traps, phishing URLs, investment/task fraud, and fake customer-care numbers — and guides them to a safe next step in **Marathi (`mr`)**, **Hindi (`hi`)**, or **English (`en`)**.

The Android app is **offline-first**: it combines deterministic local security rules with a bundled INT8 quantized TFLite gatekeeper (`gatekeeper_int8.tflite`, 33.72 MB) and on-device ML Kit OCR/barcode scanning, so core protection works with **zero network dependency**. An optional remote `POST /v1/analyze` contract is defined in [`securedot/shared/api-contract.json`](securedot/shared/api-contract.json) for escalated analysis when a backend is configured.

<div align="center">
  <img src="securedot/android-app/app/src/main/res/drawable-nodpi/securedot_states.png" alt="SecureDot visual states" width="680" />
</div>

---

## Key Features

- **Manual & Share-Sheet Scanning** — Check pasted text, URLs, UPI QR images, screenshots (English + Devanagari OCR via ML Kit), or audio shared directly from any app via `ShareScanActivity` (`text/plain`, `image/*`, `audio/*`) without requiring Accessibility permissions.
- **Live Screen Protection (Phase 7)** — Optional Accessibility-based scanner with a non-intrusive floating dot overlay (no `SYSTEM_ALERT_WINDOW` permission required) strictly allowlisted to **WhatsApp, WhatsApp Business, Telegram, Chrome, and Google Messages**.
- **Notification Listener Fallback** — Optional notification-level scanning for **WhatsApp, WhatsApp Business, and Google Messages** when Accessibility mode isn't used.
- **Deterministic Security Engine** — Local risk floors covering bank lookalike/homograph domains (IDNA + skeleton Levenshtein check), suspicious TLDs, URL shorteners, IP literals, userinfo spoofing, UPI `pay`-vs-`receive` traps, duplicate/invalid UPI fields, and unverified customer-care mobile numbers.
- **On-Device ML Gatekeeper** — INT8 quantized TFLite classifier bundled inside the APK to triage inputs (`safe_ignore`, `suspicious_escalate`, `obvious_scam`) before any optional remote escalation.
- **Localized Voice & Safe Actions** — Fixed, human-friendly warning prompts in Marathi, Hindi, and English ([`AlertScripts.kt`](securedot/android-app/app/src/main/java/com/metawiz/securedot/audio/AlertScripts.kt)) paired with Ogg Vorbis voice-recording scripts ([`voice-recording-script.md`](securedot/docs/voice-recording-script.md)). Never speaks untrusted user input or arbitrary server text.
- **Context-Aware PII Scrubbing** — Masks OTPs, UPI PINs, account/card/Aadhaar/PAN numbers, balances, phone numbers, and names locally before export or optional API requests.

---

## Architecture

```mermaid
flowchart LR
    Input["User Input / Share Sheet / Live Screen / Notification"] --> Policy["LivePolicy & Allowlist Gate"]
    Policy --> Extract["ML Kit OCR / QR / UPI Parser"]
    Extract --> Scrub["PiiScrubber (Local Redaction)"]
    Extract --> Rules["Deterministic SecurityEngine (Local Risk Floors)"]
    Scrub --> Gate["TFLite Gatekeeper (gatekeeper_int8.tflite)"]
    Rules --> Gate
    Gate --> Verdict{"Offline Verdict"}
    Verdict -- "Default / Safe / Offline" --> UI["SecureDot Dot + Card + Safe Actions"]
    Gate -. "Optional (if configured & escalated)" .-> API["POST /v1/analyze (Minimized / Closed-Vocab Payload)"]
    API -. "Combined Score >= Local Floor" .-> UI
    UI --> Voice["Localized Voice Alert (mr / hi / en)"]
```

### Offline-First & Privacy-by-Design

| Safeguard | Implementation |
|---|---|
| **Minimal permissions** | Declares only `INTERNET` and `POST_NOTIFICATIONS` (no `READ_SMS`, no `SYSTEM_ALERT_WINDOW`). Optional `BIND_ACCESSIBILITY_SERVICE` and `BIND_NOTIFICATION_LISTENER_SERVICE` are user-enabled via Android Settings. |
| **Strict app allowlist** | Screen scanning: `com.whatsapp`, `com.whatsapp.w4b`, `org.telegram.messenger`, `com.android.chrome`, `com.google.android.apps.messaging`. Notifications: WhatsApp, WhatsApp Business, Google Messages. |
| **Sensitive-field blocking** | Automatically skips password fields, OTP/UPI PIN inputs, CVV/card fields, incognito views, galleries, photo pickers, and autofill views. |
| **No raw backups or logs** | `android:allowBackup="false"`, `android:fullBackupContent="false"`, and custom `dataExtractionRules`. Alert history stores only anonymized `{scamType, riskScore, source, timestampMs}` metrics. |
| **Zero free-text live escalation** | Live screen/notification optional server calls send only closed-vocabulary signal tags (`identity request`, `arrest threat`, `link present`, etc.), with `urls: []` and `upi_payload: null`. |
| **Manual scan minimization** | Manual remote calls strip query/path details (hosts only), mask VPAs/numbers, and redact PII via `PiiScrubber`. |
| **Salted ephemeral cache** | `RecentChecks` stores SHA-256 hashes salted per service lifetime (128-entry LRU, 30s TTL) with classifications only. |
| **Risk-floor integrity** | Remote responses can never lower a local deterministic risk floor (e.g., `qr_pay_trap = 100`, `bank_lookalike = 95`, `kyc_link = 90`). |

---

## Scam Taxonomy

Defined in [`securedot/shared/scam-taxonomy.json`](securedot/shared/scam-taxonomy.json) and synchronized across Android, ML, and the API contract:

| `scam_type` | `voice_clip_key` | Default Safe Actions |
|---|---|---|
| `fake_kyc` | `fake_kyc` | Do not open the KYC link. Check the request in your bank’s app. |
| `digital_arrest` | `digital_arrest` | End the call. Do not transfer money. Contact local police independently. |
| `qr_pay_trap` | `qr_pay_trap` | Cancel the payment request. Do not enter a UPI PIN to receive money. |
| `phishing_url` | `phishing_url` | Leave the link unopened. Open the official app directly. |
| `investment_task` | `investment_task` | Stop sending money. Save the messages and payment receipts. |
| `fake_customer_care` | `fake_customer_care` | End the call. Use the support number in the official app. Keep your OTP private. |
| `legitimate` | `legitimate` | Check the recipient and amount before paying. |

---

## Repository Structure

```text
SecureDOT/
├── README.md
└── securedot/
    ├── README.md
    ├── android-app/                   # Kotlin + Jetpack Compose Android app (v0.6)
    │   └── app/src/main/
    │       ├── assets/                # TFLite INT8 model, vocab, taxonomy, allowlists, contract
    │       ├── java/com/metawiz/securedot/
    │       │   ├── audio/             # AlertScripts & HumanVoiceAlertPlayer (mr / hi / en)
    │       │   ├── data/              # Analyzer & DataStore Preferences
    │       │   ├── ml/                # ML Kit extractor, WordPiece, TFLiteGatekeeper, offline ASR
    │       │   ├── security/          # PiiScrubber, Rules, UpiQrParser, UrlRiskAnalyzer
    │       │   ├── service/           # LivePolicy, LiveScanner, Accessibility, Notification, Overlay
    │       │   └── ui/                # Home, Scan, Protection, Settings, SecureDotView, theme, strings
    │       ├── res/                   # Drawables, raw voice clip slot, XML configs & rules
    │       └── test/                  # JUnit unit tests (Engine, Tokenizer, Live, Alert, State, Signal)
    ├── docs/
    │   └── voice-recording-script.md  # Marathi, Hindi, and English recording guide
    ├── ml/
    │   ├── data/                      # train.jsonl (192), val.jsonl (64), test.jsonl (64)
    │   ├── requirements.txt           # Python 3.12 ML & schema validation deps
    │   └── scripts/                   # build_dataset.py, train_gatekeeper.py, eval_benchmark.py
    ├── server/
    │   ├── app/deterministic.py       # Python reference implementation of offline risk rules & scrubber
    │   └── tests/                     # Python unittest suite for deterministic engine
    └── shared/
        ├── allowlist-domains.json     # Verified bank/institution domains, shorteners, watchlist TLDs
        ├── api-contract.json          # JSON Schema Draft 2020-12 (#/$defs/request & #/$defs/response)
        ├── scam-taxonomy.json         # 7 canonical labels, clip keys, and safe actions
        ├── verified-helplines.json    # Verified Indian helplines (1930, SBI, HDFC)
        └── branding/securedot-logo.jpg
```

---

## Tech Stack

| Layer | Technologies |
|---|---|
| **Android App** | Kotlin `2.1.10`, AGP `8.8.2`, Jetpack Compose (BOM `2025.02.00`), Material 3, DataStore Preferences `1.1.3`, Coroutines `1.10.1` |
| **On-Device ML & Vision** | Google LiteRT `1.2.0` (`gatekeeper_int8.tflite`), ML Kit Barcode Scanning `17.3.0`, Text Recognition `16.0.1` (Latin & Devanagari) |
| **Networking (Optional)** | Retrofit `2.11.0`, OkHttp `4.12.0`, Gson `2.11.0` |
| **ML Pipeline** | Python `3.12`, PyTorch `2.9.1`, Transformers `4.57.6` (`distilbert-base-multilingual-cased` / `google/mobilebert-uncased`), TensorFlow `2.20.0`, NumPy |
| **Validation & Rules** | Python `unittest`, JUnit `4.13.2`, JSON Schema Draft 2020-12 (`jsonschema`), `RapidFuzz` |

---

## Getting Started

### Prerequisites
- **JDK 17** (`JAVA_HOME` configured)
- **Android Studio** (or Android SDK with `platforms;android-35` and `platform-tools`)
- **Android device or emulator** running Android 8.0+ (`minSdk = 26`, `targetSdk = 35`)
- **Python 3.12** *(for server rule tests and ML scripts)*

### 1. Run with Android Studio
1. Open **`securedot/android-app`** (not the repository root) in Android Studio.
2. Wait for **Gradle Sync** to finish.
3. Connect an Android device (USB debugging enabled) or start an emulator.
4. Click **Run (`▶`)** to install and launch **SecureDot**.

### 2. Build & Run Tests from the Command Line

**Windows (PowerShell):**
```powershell
cd securedot\android-app
.\gradlew.bat test
.\gradlew.bat assembleDebug
```

**macOS / Linux:**
```bash
cd securedot/android-app
./gradlew test
./gradlew assembleDebug
```

**Install & launch via ADB:**
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.metawiz.securedot/.MainActivity
```

### 3. Run Python Security Engine Tests
```bash
cd securedot
python -m unittest discover -s server/tests -v
```

### 4. ML Pipeline *(Optional)*
Install ML dependencies only if you plan to rebuild the dataset, train/export the gatekeeper model, or run benchmarks:
```bash
cd securedot
python -m pip install -r ml/requirements.txt
python ml/scripts/eval_benchmark.py --baseline
```

> **Note:** No backend server is required to run or demo the app. `securedot/server/app/` currently ships the deterministic Python reference engine (`deterministic.py`), while the Android app runs completely offline out of the box. To connect a future compatible `POST /v1/analyze` server, set its HTTPS URL (or `http://10.0.2.2:<port>` on the Android emulator) in **Settings**.

---

## Quick Manual & Live Verification

Paste these sample payloads into **Manual Scan** (or share them to SecureDot) to verify core detection:

| Scenario | Sample Input | Expected Behavior |
|---|---|---|
| Fake KYC / lookalike link | `Urgent! Update SBI KYC now: https://sb1-kyc-update.xyz/login` | High risk (**95+**, `fake_kyc` / threat) |
| UPI pay-as-receive trap | `Scan to receive ₹2,000 upi://pay?pa=9876543210@upi&pn=Someone&am=2000&cu=INR` | **100** (`qr_pay_trap`) |
| Unverified support number | `KYC customer-care: +91 98765-43210` | High risk (**85+**, unverified helpline) |
| Legitimate bank OTP | `SBI: 123456 is your OTP for INR 500. Do not share it. https://sbi.bank.in` | **0** (`legitimate` / safe) |

To test **Phase 7 live SMS/notification detection** on an emulator:
1. Open **SecureDot → Protection** and enable **Screen protection** or **Notifications**.
2. Send a test SMS via ADB:
   ```bash
   adb emu sms send 9876543210 "Urgent! Update SBI KYC now: https://sb1-kyc-update.xyz/login"
   ```

---

## Contributing Voice Alerts

Follow [`securedot/docs/voice-recording-script.md`](securedot/docs/voice-recording-script.md) to record warm, 5–10 second Ogg Vorbis clips for each scam type and language, saving them under:

```text
securedot/android-app/app/src/main/res/raw/<voice_clip_key>_<lang>.ogg
```

Supported languages: `mr` (Marathi), `hi` (Hindi), `en` (English).

---

## Verified Helplines & References

Keep unverified bank shortcodes disabled before release. Last checked: `2026-12-23` (see [`securedot/shared/verified-helplines.json`](securedot/shared/verified-helplines.json)):

- **National Cybercrime Helpline:** `1930` — [cybercrime.gov.in](https://cybercrime.gov.in/Webform/crmcondi.aspx)
- **SBI Customer Care:** `1800 1234` — [sbi.bank.in](https://sbi.bank.in/en/web/customer-care/contact-us)
- **HDFC Bank Customer Care:** `1800 1600` / `1800 2600` — [hdfc.bank.in](https://www.hdfc.bank.in/contact-us/customer-care)
- **Domain & fraud references:** [RBI Bank Directory](https://www.rbi.org.in/scripts/banklinks.aspx) · [NPCI Fraud Awareness](https://www.npci.org.in/fraud-awareness) · [Cyber Byte Scam Examples (PDF)](https://crpf.mha.gov.in/Upload/MediaGallery/SPL_EDITION_CYBERBYTE_OCTOBER_2026_ENGLISH.pdf)

---

## Project Status

- [x] Shared schemas, scam taxonomy, allowlists, verified helplines, and voice scripts
- [x] Deterministic URL, UPI QR, helpline, and PII-scrubbing engines (Kotlin & Python + tests)
- [x] Dataset (`train`/`val`/`test`) and INT8 quantized TFLite gatekeeper model (`gatekeeper_int8.tflite`)
- [x] Android app with manual scan, ML Kit OCR/QR, share-sheet scan, and localized UI (`mr`/`hi`/`en`)
- [x] Phase 7 live screen protection (Accessibility overlay), notification fallback, and floating dot states
- [x] Localized voice alert scripts & player integration
- [ ] Optional remote `POST /v1/analyze` HTTP service implementation
- [ ] Studio-recorded Ogg Vorbis audio clips in `res/raw/`

---

<div align="center">
  <sub>Built by <strong>Team MetaWiz</strong> (<code>DMFT580_MetaWiz</code>) for TechFiesta ’27 · FT-02</sub>
</div>
