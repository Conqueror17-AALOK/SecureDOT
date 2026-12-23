# SecureDot (`securedot/`)

This directory contains the SecureDot Android application, ML pipeline, shared contracts, Python reference rules engine, and voice recording scripts.

For the full project overview, architecture, privacy guarantees, and setup guide, see the [root README](../README.md).

## Quick Commands

### Android App (`android-app/`)
```bash
cd android-app
./gradlew test assembleDebug
```
*(On Windows PowerShell, use `.\gradlew.bat test assembleDebug`.)*

### Python Security Engine Tests (`server/`)
```bash
python -m unittest discover -s server/tests -v
```

### Shared Contracts (`shared/`)
- **`api-contract.json`** — Draft 2020-12 JSON schemas at `#/$defs/request` and `#/$defs/response`. All fields are required (empty arrays, empty text, and `null` UPI payload when absent). Scores are integers `0..100`.
- **`scam-taxonomy.json`** — Seven canonical labels (`fake_kyc`, `digital_arrest`, `qr_pay_trap`, `phishing_url`, `investment_task`, `fake_customer_care`, `legitimate`) synced with voice clip keys.
- **`allowlist-domains.json`** — Verified bank/institution domains, URL shorteners, and provisional TLD watchlist.
- **`verified-helplines.json`** — Verified Indian helplines (`1930`, SBI `18001234`, HDFC `18001600`/`18002600`). Keep unverified bank shortcodes disabled.

### Voice Recording Contributors (`docs/`)
Follow [voice-recording-script.md](docs/voice-recording-script.md) and place `<voice_clip_key>_<lang>.ogg` recordings in `android-app/app/src/main/res/raw/`.

### ML Pipeline (`ml/`)
Install `ml/requirements.txt` (Python 3.12) only when regenerating data, retraining the gatekeeper, or running `ml/scripts/eval_benchmark.py`.
