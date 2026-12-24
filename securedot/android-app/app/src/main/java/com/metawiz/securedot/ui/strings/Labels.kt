package com.metawiz.securedot.ui.strings

fun String.words(en: String, hi: String, mr: String) = when (this) {
    "hi" -> hi
    "mr" -> mr
    else -> en
}

class Labels(val lang: String) {
    val home = lang.words("Home", "होम", "मुख्यपृष्ठ")
    val scan = lang.words("Scan", "स्कैन", "स्कॅन")
    val activity = lang.words("Activity", "गतिविधि", "इतिहास")
    val back = lang.words("Back", "वापस", "मागे")
    val recent = lang.words("Recent scans", "हाल के स्कैन", "अलीकडील तपासण्या")
    val historyInfo = lang.words("Last 20 manual and shared scans. No message content is saved.",
        "पिछले 20 मैन्युअल और शेयर किए गए स्कैन। संदेश का टेक्स्ट सेव नहीं होता।",
        "शेवटच्या २० मॅन्युअल आणि शेअर केलेल्या तपासण्या. संदेशांचा मजकूर साठवला जात नाही.")
    val empty = lang.words("Your first scan will appear here.", "पहला स्कैन यहाँ दिखेगा।", "पहिली तपासणी इथे दिसेल.")
    val large = lang.words("Large text", "बड़ा टेक्स्ट", "मोठा मजकूर")
    val night = lang.words("Dark mode", "डार्क मोड", "गडद मोड")
    val voice = lang.words("Voice language", "आवाज़ की भाषा", "आवाजाची भाषा")
    val unavailable = lang.words("Audio transcription is unavailable. Paste a call transcript instead.",
        "ऑडियो से टेक्स्ट बनाना उपलब्ध नहीं है। कॉल का टेक्स्ट पेस्ट करें।",
        "ऑडिओचे रूपांतर उपलब्ध नाही. कॉलचा मजकूर पेस्ट करा.")
    val risk = lang.words("Risk score", "जोखिम अंक", "जोखीम गुण")
    val edit = lang.words("Edit scan", "स्कैन बदलें", "स्कॅन बदला")
    val clear = lang.words("Clear activity?", "इतिहास मिटाएँ?", "इतिहास हटवायचा?")
    val confirmClear = lang.words("This removes the scan counts and recent results on this device.",
        "इस डिवाइस से स्कैन की गिनती और हाल के नतीजे मिट जाएँगे.",
        "या डिव्हाइसवरील तपासण्यांची संख्या आणि अलीकडील निकाल हटवले जातील.")
}

fun localizedAction(action: String, lang: String) = when (action) {
    "Do not open the KYC link." -> lang.words(action, "KYC लिंक न खोलें।", "KYC लिंक उघडू नका.")
    "Check the request in your bank’s app." -> lang.words(action, "बैंक के ऐप में अनुरोध जाँचें।", "बँकेच्या अ‍ॅपमध्ये विनंती तपासा.")
    "End the call." -> lang.words(action, "कॉल काट दें।", "कॉल बंद करा.")
    "Do not transfer money." -> lang.words(action, "पैसे न भेजें।", "पैसे पाठवू नका.")
    "Contact local police independently." -> lang.words(action, "खुद स्थानीय पुलिस से संपर्क करें।", "स्वतः स्थानिक पोलिसांशी संपर्क साधा.")
    "Cancel the payment request." -> lang.words(action, "भुगतान का अनुरोध रद्द करें।", "पैसे पाठवण्याची विनंती रद्द करा.")
    "Do not enter a UPI PIN to receive money." -> lang.words(action, "पैसे लेने के लिए UPI पिन न डालें।", "पैसे घेण्यासाठी UPI पिन टाकू नका.")
    "Leave the link unopened." -> lang.words(action, "लिंक न खोलें।", "लिंक उघडू नका.")
    "Open the official app directly." -> lang.words(action, "सीधे आधिकारिक ऐप खोलें।", "थेट अधिकृत अ‍ॅप उघडा.")
    "Stop sending money." -> lang.words(action, "और पैसे न भेजें।", "आणखी पैसे पाठवू नका.")
    "Save the messages and payment receipts." -> lang.words(action, "संदेश और भुगतान की रसीदें सँभालें।", "संदेश आणि पावत्या जपून ठेवा.")
    "Use the support number in the official app." -> lang.words(action, "आधिकारिक ऐप का सहायता नंबर इस्तेमाल करें।", "अधिकृत अ‍ॅपमधील मदत क्रमांक वापरा.")
    "Keep your OTP private." -> lang.words(action, "OTP किसी को न बताएँ।", "OTP कोणालाही सांगू नका.")
    "Check the recipient and amount before paying." -> lang.words(action, "भुगतान से पहले नाम और रकम जाँचें।", "पैसे पाठवण्यापूर्वी नाव आणि रक्कम तपासा.")
    else -> action
}
