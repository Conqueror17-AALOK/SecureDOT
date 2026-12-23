# SecureDot

TechFiesta ’27 · FT-02 · Team MetaWiz · DMFT580_MetaWiz

SecureDot helps people in India spot suspected scams and choose a safe next step in Marathi, Hindi or English. Phase 0 contains shared specifications and recording scripts only.

## Planned architecture

Android scrubs sensitive data from text, links and UPI details, scores risk locally and sends a request to `POST /v1/analyze`. The server combines those signals with ML analysis. Android displays the explanation and selects a local recording using the returned clip key and requested language.

## Team setup

Start in `securedot/`. No build or service setup is required.

- **Android and server** use the Draft 2020-12 schemas in `shared/api-contract.json` at `#/$defs/request` and `#/$defs/response`. All fields are required. Use empty arrays, empty text and a null UPI payload when absent. Scores are integers from 0 to 100. Channels, severity levels and sources are initial team conventions.
- **ML** uses the seven labels in `shared/scam-taxonomy.json`. Keep labels and clip keys synchronized with the schema. Safe actions are English defaults for localization. Domain lists are review signals, including a provisional TLD watchlist.
- **Voice contributors** follow `docs/voice-recording-script.md`. Recordings belong in `android-app/app/src/main/res/raw/`.

## Reference checks

Review contacts against the [National Cybercrime Reporting Portal](https://cybercrime.gov.in/Webform/crmcondi.aspx), [SBI](https://sbi.bank.in/en/web/customer-care/contact-us) and [HDFC Bank](https://www.hdfc.bank.in/contact-us/customer-care) before release. Keep unverified bank shortcodes disabled. For domain and script reviews, see the [RBI bank directory](https://www.rbi.org.in/scripts/banklinks.aspx), [NPCI fraud guidance](https://www.npci.org.in/fraud-awareness) and [Cyber Byte scam examples](https://crpf.mha.gov.in/Upload/MediaGallery/SPL_EDITION_CYBERBYTE_OCTOBER_2026_ENGLISH.pdf).
