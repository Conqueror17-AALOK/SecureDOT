# SecureDot voice recordings

Speak warmly, as if helping a friend. Pause briefly between sentences. Aim for 5–10 seconds per clip and check the duration after recording. Say each letter of KYC, QR, UPI and OTP separately.

Save each line as Ogg Vorbis in `android-app/app/src/main/res/raw/`. Each heading is the taxonomy’s voice clip key. Append the language code using `<voice_clip_key>_<preferred_language>.ogg`. Read only the words after the filename.

## fake_kyc

- `fake_kyc_mr.ogg` केवायसीसाठी मेसेज आला आहे का? लिंक उघडू नका. बँकेच्या अ‍ॅपमध्ये आधी तपासून पाहा.
- `fake_kyc_hi.ogg` केवाईसी का मैसेज आया है? लिंक मत खोलिए। पहले बैंक के ऐप में जाँच लीजिए।
- `fake_kyc_en.ogg` Got a message about updating your KYC? Leave the link alone and check your bank’s app first.

## digital_arrest

- `digital_arrest_mr.ogg` घाबरू नका. व्हिडिओ कॉलवर अटक होत नाही. कॉल बंद करा आणि पैसे पाठवू नका.
- `digital_arrest_hi.ogg` घबराइए मत। वीडियो कॉल पर गिरफ़्तारी नहीं होती। कॉल काट दीजिए और पैसे मत भेजिए।
- `digital_arrest_en.ogg` Take a breath. You can’t be arrested over a video call. Hang up and don’t send money.

## qr_pay_trap

- `qr_pay_trap_mr.ogg` पैसे घ्यायचे आहेत ना? त्यासाठी क्यूआर कोड स्कॅन करावा लागत नाही. पिन टाकू नका.
- `qr_pay_trap_hi.ogg` आपको पैसे मिलने हैं? इसके लिए क्यूआर कोड स्कैन करने की ज़रूरत नहीं है। पिन मत डालिए।
- `qr_pay_trap_en.ogg` Expecting money? You don’t need to scan a QR code or enter your UPI PIN to receive it.

## phishing_url

- `phishing_url_mr.ogg` ही लिंक खोटी असू शकते. ती उघडू नका. थेट अधिकृत अ‍ॅपमध्ये जाऊन तपासा.
- `phishing_url_hi.ogg` ये लिंक नकली हो सकता है। इसे मत खोलिए। सीधे असली ऐप में जाकर देख लीजिए।
- `phishing_url_en.ogg` This link could lead to a fake website. Leave it unopened and check the official app directly.

## investment_task

- `investment_task_mr.ogg` कमाईचे पैसे मिळवण्यासाठी आधी पैसे मागतायत का? आणखी पैसे पाठवू नका. मेसेज जपून ठेवा.
- `investment_task_hi.ogg` अपनी कमाई निकालने के लिए पैसे माँग रहे हैं? और पैसे मत भेजिए। मैसेज संभालकर रखिए।
- `investment_task_en.ogg` Are they asking you to pay to get your earnings? Stop sending money and keep the messages.

## fake_customer_care

- `fake_customer_care_mr.ogg` फोनवर कुणालाही ओटीपी सांगू नका. कॉल बंद करा आणि अधिकृत अ‍ॅपमधला नंबर वापरा.
- `fake_customer_care_hi.ogg` फ़ोन पर किसी को ओटीपी मत बताइए। कॉल काटकर सीधे कंपनी के ऐप से मदद लीजिए।
- `fake_customer_care_en.ogg` Keep your OTP private. Hang up and call the support number in the company’s own app.

## legitimate

- `legitimate_mr.ogg` सध्या काही संशयास्पद दिसत नाही. तरीही पैसे पाठवण्याआधी नाव आणि रक्कम एकदा तपासून घ्या.
- `legitimate_hi.ogg` अभी कुछ गड़बड़ नहीं दिख रही है। फिर भी पैसे भेजने से पहले नाम और रकम जाँच लीजिए।
- `legitimate_en.ogg` Nothing looks suspicious so far. Before you pay, please double-check the name and the amount.
