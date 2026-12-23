package com.metawiz.securedot.audio

/** Fixed prompts from docs/voice-recording-script.md. Never speak a user's input or a server response. */
object AlertScripts {
    fun key(type: String, uncertain: Boolean): String =
        if (type == "legitimate" && uncertain) "inconclusive" else type

    fun line(key: String, lang: String): String? = when ("${key}_$lang") {
        "fake_kyc_mr" -> "केवायसीसाठी मेसेज आला आहे का? लिंक उघडू नका. बँकेच्या अ‍ॅपमध्ये आधी तपासून पाहा."
        "fake_kyc_hi" -> "केवाईसी का मैसेज आया है? लिंक मत खोलिए। पहले बैंक के ऐप में जाँच लीजिए।"
        "fake_kyc_en" -> "Got a message about updating your K Y C? Leave the link alone and check your bank’s app first."
        "digital_arrest_mr" -> "घाबरू नका. व्हिडिओ कॉलवर अटक होत नाही. कॉल बंद करा आणि पैसे पाठवू नका."
        "digital_arrest_hi" -> "घबराइए मत। वीडियो कॉल पर गिरफ़्तारी नहीं होती। कॉल काट दीजिए और पैसे मत भेजिए।"
        "digital_arrest_en" -> "Take a breath. You can’t be arrested over a video call. Hang up and don’t send money."
        "qr_pay_trap_mr" -> "पैसे घ्यायचे आहेत ना? त्यासाठी क्यूआर कोड स्कॅन करावा लागत नाही. पिन टाकू नका."
        "qr_pay_trap_hi" -> "आपको पैसे मिलने हैं? इसके लिए क्यूआर कोड स्कैन करने की ज़रूरत नहीं है। पिन मत डालिए।"
        "qr_pay_trap_en" -> "Expecting money? You don’t need to scan a Q R code or enter your U P I PIN to receive it."
        "phishing_url_mr" -> "ही लिंक खोटी असू शकते. ती उघडू नका. थेट अधिकृत अ‍ॅपमध्ये जाऊन तपासा."
        "phishing_url_hi" -> "ये लिंक नकली हो सकता है। इसे मत खोलिए। सीधे असली ऐप में जाकर देख लीजिए।"
        "phishing_url_en" -> "This link could lead to a fake website. Leave it unopened and check the official app directly."
        "investment_task_mr" -> "कमाईचे पैसे मिळवण्यासाठी आधी पैसे मागतायत का? आणखी पैसे पाठवू नका. मेसेज जपून ठेवा."
        "investment_task_hi" -> "अपनी कमाई निकालने के लिए पैसे माँग रहे हैं? और पैसे मत भेजिए। मैसेज संभालकर रखिए।"
        "investment_task_en" -> "Are they asking you to pay to get your earnings? Stop sending money and keep the messages."
        "fake_customer_care_mr" -> "फोनवर कुणालाही ओटीपी सांगू नका. कॉल बंद करा आणि अधिकृत अ‍ॅपमधला नंबर वापरा."
        "fake_customer_care_hi" -> "फ़ोन पर किसी को ओटीपी मत बताइए। कॉल काटकर सीधे कंपनी के ऐप से मदद लीजिए।"
        "fake_customer_care_en" -> "Keep your O T P private. Hang up and call the support number in the company’s own app."
        "legitimate_mr" -> "सध्या काही संशयास्पद दिसत नाही. तरीही पैसे पाठवण्याआधी नाव आणि रक्कम एकदा तपासून घ्या."
        "legitimate_hi" -> "अभी कुछ गड़बड़ नहीं दिख रही है। फिर भी पैसे भेजने से पहले नाम और रकम जाँच लीजिए।"
        "legitimate_en" -> "Nothing looks suspicious so far. Before you pay, please double-check the name and the amount."
        "inconclusive_en" -> "This check was inconclusive. Verify the sender before acting."
        "inconclusive_hi" -> "जाँच का नतीजा साफ़ नहीं है। पहले भेजने वाले की पुष्टि करें।"
        "inconclusive_mr" -> "तपासणीचा निकाल स्पष्ट नाही. आधी पाठवणाऱ्याची खात्री करा."
        else -> null
    }
}
