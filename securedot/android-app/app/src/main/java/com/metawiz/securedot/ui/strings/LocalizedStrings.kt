package com.metawiz.securedot.ui.strings

data class UiCopy(
    val quickActions: String,
    val dotGuide: String,
    val notificationWarning: String,
    val appTagline: String,
    val protectedTitle: String,
    val protectedSubtitle: String,
    val pausedTitle: String,
    val pausedSubtitle: String,
    val liveProtection: String,
    val liveOn: String,
    val liveOff: String,
    val scanQrOrLink: String,
    val scanQrOrLinkSub: String,
    val checkCallAudio: String,
    val checkCallAudioSub: String,
    val languageTile: String,
    val privacyPill: String,
    val phaseNote: String,
    val alertsSummaryTitle: String,
    val scansLabel: String,
    val threatsLabel: String,
    val noThreatsYet: String,
    val modelStatusTitle: String,
    val scannerTitle: String,
    val scannerHint: String,
    val checkNowButton: String,
    val pickImageButton: String,
    val pickAudioButton: String,
    val analyzingTitle: String,
    val analyzingSubtitle: String,
    val threatTitle: String,
    val safeTitle: String,
    val cautionTitle: String,
    val listenButton: String,
    val stopListeningButton: String,
    val call1930Button: String,
    val redFlagsTitle: String,
    val safeActionsTitle: String,
    val settingsTitle: String,
    val serverSectionTitle: String,
    val baseUrlLabel: String,
    val remoteConfigLabel: String,
    val saveEndpoints: String,
    val testHealth: String,
    val languageSectionTitle: String,
    val appearanceSectionTitle: String,
    val daylightMode: String,
    val darkShowcaseMode: String,
    val privacyGuaranteesButton: String,
    val resetStatsButton: String,
    val privacyTitle: String,
    val privacyBullets: List<String>,
    val shareEmptyHint: String,
)

object LocalizedStrings {
    fun forLang(lang: String): UiCopy = when (lang) {
        "mr" -> marathi
        "hi" -> hindi
        else -> english
    }

    fun languageDisplayName(lang: String): String = when (lang) {
        "mr" -> "मराठी"
        "hi" -> "हिन्दी"
        else -> "English"
    }

    fun nextLanguage(current: String): String = when (current) {
        "mr" -> "hi"
        "hi" -> "en"
        else -> "mr"
    }

    fun scamLabel(type: String, lang: String): String = when (lang) {
        "mr" -> when (type) {
            "fake_kyc" -> "बनावट KYC फसवणूक"
            "digital_arrest" -> "डिजिटल अटक धमकी"
            "qr_pay_trap" -> "QR पेमेंट सापळा"
            "phishing_url" -> "संशयास्पद लिंक / फिशिंग"
            "investment_task" -> "बनावट गुंतवणूक / टास्क"
            "fake_customer_care" -> "बनावट कस्टमर केअर"
            else -> "धोका आढळला नाही"
        }
        "hi" -> when (type) {
            "fake_kyc" -> "नकली KYC धोखाधड़ी"
            "digital_arrest" -> "डिजिटल अरेस्ट धमकी"
            "qr_pay_trap" -> "QR पेमेंट जाल"
            "phishing_url" -> "संदिग्ध लिंक / फ़िशिंग"
            "investment_task" -> "नकली निवेश / टास्क"
            "fake_customer_care" -> "नकली कस्टमर केयर"
            else -> "कोई स्पष्ट खतरा नहीं"
        }
        else -> when (type) {
            "fake_kyc" -> "Fake KYC Scam"
            "digital_arrest" -> "Digital Arrest Threat"
            "qr_pay_trap" -> "QR Pay Trap"
            "phishing_url" -> "Phishing / Suspicious Link"
            "investment_task" -> "Investment / Task Scam"
            "fake_customer_care" -> "Fake Customer Care"
            else -> "No Clear Scam Found"
        }
    }

    fun flagLabel(flag: String, lang: String): String = if (flag == "server_review") {
        when (lang) {
            "mr" -> "सर्व्हरला संशयास्पद संकेत आढळले."
            "hi" -> "सर्वर ने संदिग्ध संकेत पहचाने।"
            else -> "The server flagged this combination of risk signals."
        }
    } else when (lang) {
        "mr" -> when (flag) {
            "pay_instead_of_receive" -> "पैसे घेण्यासाठी नाही, पाठवण्यासाठी हा QR कोड आहे."
            "bank_lookalike" -> "ही वेबसाइट बँकेच्या अधिकृत नावासारखी बनावट दिसते."
            "kyc_link" -> "अनधिकृत लिंकवरून KYC अपडेट करण्याची मागणी आहे."
            "ip_literal" -> "लिंकमध्ये वेबसाइटच्या नावाऐवजी थेट IP पत्ता आहे."
            "userinfo" -> "लिंकमध्ये दिशाभूल करणारे '@' चिन्ह वापरले आहे."
            "unverified_helpline" -> "हा हेल्पलाइन नंबर अधिकृत बँकेचा नाही."
            "invalid_host" -> "लिंकमधील वेबसाइटचा पत्ता चुकीचा आहे."
            "invalid_upi" -> "QR मधील UPI माहिती चुकीची किंवा अपूर्ण आहे."
            "suspicious_tld" -> "लिंकचा डोमेन प्रकार संशयास्पद आहे."
            "shortener" -> "खरा पत्ता लपवण्यासाठी शॉर्ट लिंक वापरली आहे."
            "unverified_vpa" -> "UPI आयडी सत्यापित नाही किंवा संशयास्पद आहे."
            "prefilled_amount" -> "QR कोडमध्ये रक्कम आधीच भरलेली आहे."
            "invalid_amount" -> "QR मधील रक्कम चुकीची दिसते."
            "invalid_currency" -> "QR मधील चलन INR नाही."
            "duplicate_field" -> "QR मध्ये एकापेक्षा जास्त दुबार माहिती आहे."
            "arrest_threat" -> "डिजिटल अटक किंवा पोलिसांची भीती दाखवली आहे."
            "earnings_promise" -> "खात्रीशीर परतावा किंवा कामाच्या बदल्यात पैशांचे आमिष आहे."
            else -> flag.replace('_', ' ')
        }
        "hi" -> when (flag) {
            "pay_instead_of_receive" -> "यह QR पैसे लेने के लिए नहीं, भेजने के लिए है।"
            "bank_lookalike" -> "यह लिंक किसी असली बैंक जैसी नकली वेबसाइट लगती है।"
            "kyc_link" -> "अनधिकृत लिंक से KYC अपडेट करने को कहा गया है।"
            "ip_literal" -> "लिंक में वेबसाइट के नाम की जगह सीधा IP पता है।"
            "userinfo" -> "लिंक में भ्रमित करने वाला '@' चिन्ह है।"
            "unverified_helpline" -> "यह हेल्पलाइन नंबर आधिकारिक बैंक का नहीं है।"
            "invalid_host" -> "लिंक में वेबसाइट का पता गलत है।"
            "invalid_upi" -> "QR में UPI जानकारी गलत या अधूरी है।"
            "suspicious_tld" -> "इस लिंक का डोमेन संदिग्ध है।"
            "shortener" -> "असली पता छुपाने के लिए छोटी (short) लिंक उपयोग की गई है।"
            "unverified_vpa" -> "UPI आईडी असत्यापित या संदिग्ध है।"
            "prefilled_amount" -> "QR कोड में राशि पहले से भरी हुई है।"
            "invalid_amount" -> "QR में राशि का प्रारूप गलत है।"
            "invalid_currency" -> "QR की मुद्रा INR नहीं है।"
            "duplicate_field" -> "QR में दोहराए गए फ़ील्ड मौजूद हैं।"
            "arrest_threat" -> "डिजिटल अरेस्ट या पुलिस की धमकी दी गई है।"
            "earnings_promise" -> "पक्की कमाई या टास्क के लिए पैसे मांगने का संकेत है।"
            else -> flag.replace('_', ' ')
        }
        else -> when (flag) {
            "pay_instead_of_receive" -> "This QR code requests a payment instead of letting you receive money."
            "bank_lookalike" -> "This link mimics an official bank domain name."
            "kyc_link" -> "Asks for a KYC update through an unverified link."
            "ip_literal" -> "Uses a raw IP address instead of a verified website domain."
            "userinfo" -> "Uses a misleading '@' character inside the URL."
            "unverified_helpline" -> "Mobile number near a support/KYC cue is not a verified helpline."
            "invalid_host" -> "The website address in this link is malformed."
            "invalid_upi" -> "The UPI payment data in this QR code is malformed."
            "suspicious_tld" -> "Uses a domain suffix frequently seen in scam campaigns."
            "shortener" -> "Uses a URL shortener that hides the true destination."
            "unverified_vpa" -> "The UPI ID pattern looks unverified or suspicious."
            "prefilled_amount" -> "The QR code already contains a prefilled payment amount."
            "invalid_amount" -> "The payment amount field is malformed."
            "invalid_currency" -> "The QR code currency is not INR."
            "duplicate_field" -> "The QR code contains conflicting duplicate parameters."
            "arrest_threat" -> "Uses fear tactics such as digital arrest threats."
            "earnings_promise" -> "Promises guaranteed returns or upfront payment for tasks."
            else -> flag.replace('_', ' ')
        }
    }

    private val english = UiCopy(
        quickActions = "Quick actions",
        dotGuide = "SecureDOT colors",
        notificationWarning = "Check your recent notifications.",
        appTagline = "On-device Scam Guard",
        protectedTitle = "You’re protected",
        protectedSubtitle = "Checking visible text in supported apps.",
        pausedTitle = "Protection paused",
        pausedSubtitle = "You can still scan messages and links.",
        liveProtection = "Live Protection",
        liveOn = "Active",
        liveOff = "Paused",
        scanQrOrLink = "Scan QR / Link",
        scanQrOrLinkSub = "Paste or pick photo",
        checkCallAudio = "Check Call Audio",
        checkCallAudioSub = "Audio or transcript",
        languageTile = "Language",
        privacyPill = "No raw chats stored",
        phaseNote = "Manage screen or notification access in Live Protection. Manual scans always work.",
        alertsSummaryTitle = "Device activity",
        scansLabel = "Checked",
        threatsLabel = "Flagged",
        noThreatsYet = "No suspicious items flagged yet.",
        modelStatusTitle = "On-Device Engines",
        scannerTitle = "Check Message, QR or Audio",
        scannerHint = "Paste a suspicious SMS, WhatsApp text, URL, UPI QR text, or call transcript...",
        checkNowButton = "Check Safety",
        pickImageButton = "Scan Photo / QR",
        pickAudioButton = "Pick Call Audio",
        analyzingTitle = "Analyzing…",
        analyzingSubtitle = "Scrubbing OTPs & numbers locally before scoring.",
        threatTitle = "Likely scam",
        safeTitle = "Looks Safe",
        cautionTitle = "Verify Before Acting",
        listenButton = "Listen",
        stopListeningButton = "Stop Audio",
        call1930Button = "Report scam · Call 1930",
        redFlagsTitle = "Why this was flagged",
        safeActionsTitle = "Safe Next Steps",
        settingsTitle = "Settings",
        serverSectionTitle = "Optional Analysis Server",
        baseUrlLabel = "Server Base URL (HTTPS or localhost)",
        remoteConfigLabel = "Remote Config URL (optional JSON)",
        saveEndpoints = "Save URLs",
        testHealth = "Test /health",
        languageSectionTitle = "Preferred Language",
        appearanceSectionTitle = "Display Mode",
        daylightMode = "High-Contrast Daylight",
        darkShowcaseMode = "Dark Showcase Mode",
        privacyGuaranteesButton = "Privacy Guarantees (DPDP)",
        resetStatsButton = "Clear activity",
        privacyTitle = "Privacy Guarantees",
        privacyBullets = listOf(
            "OTPs, UPI PINs, PAN, Aadhaar, card numbers, account numbers, names, and phone numbers are scrubbed locally before any optional API request.",
            "Only anonymized counters and categories (type, risk score, source, timestamp) are saved on-device. Raw messages, links, and screenshots are never stored.",
            "Call audio stays 100% on your device and is never uploaded to any server.",
            "If offline or the server takes longer than 3 seconds, SecureDot falls back to local deterministic rules.",
            "Screen or notification checks require separate consent. Automatic checks never upload message text.",
            "Tapping Call 1930 opens the phone dialer so you stay in full control.",
        ),
        shareEmptyHint = "Share any suspicious text, link, screenshot, or call recording to SecureDot, or enter it below.",
    )

    private val marathi = UiCopy(
        quickActions = "झटपट कृती",
        dotGuide = "SecureDOT चे रंग",
        notificationWarning = "अलीकडील सूचना तपासा.",
        appTagline = "ऑन-डिव्हाइस फसवणूक रक्षक",
        protectedTitle = "तुम्ही सुरक्षित आहात",
        protectedSubtitle = "निवडलेल्या अ‍ॅपमधील दिसणारा मजकूर तपासला जातो.",
        pausedTitle = "संरक्षण तात्पुरते थांबवले",
        pausedSubtitle = "मॅन्युअल तपासणी आणि शेअर-शीट स्कॅन कधीही ऑफलाइन सुरू राहतात.",
        liveProtection = "लाइव्ह संरक्षण",
        liveOn = "सुरू",
        liveOff = "बंद",
        scanQrOrLink = "QR / लिंक तपासा",
        scanQrOrLinkSub = "पेस्ट किंवा फोटो निवडा",
        checkCallAudio = "कॉल ऑडिओ तपासा",
        checkCallAudioSub = "ऑडिओ किंवा मजकूर",
        languageTile = "भाषा",
        privacyPill = "मूळ चॅट साठवले जात नाहीत",
        phaseNote = "स्क्रीन किंवा सूचना तपासण्यासाठी लाइव्ह संरक्षण निवडा.",
        alertsSummaryTitle = "अनामित सुरक्षा सारांश",
        scansLabel = "तपासलेले",
        threatsLabel = "धोकादायक",
        noThreatsYet = "अजून कोणताही संशयास्पद संदेश आढळलेला नाही.",
        modelStatusTitle = "ऑन-डिव्हाइस इंजिन स्थिती",
        scannerTitle = "मेसेज, QR किंवा ऑडिओ तपासा",
        scannerHint = "संशयास्पद SMS, WhatsApp मजकूर, लिंक, QR किंवा कॉलचा मजकूर इथे पेस्ट करा...",
        checkNowButton = "सुरक्षितता तपासा",
        pickImageButton = "फोटो / QR स्कॅन",
        pickAudioButton = "कॉल ऑडिओ निवडा",
        analyzingTitle = "काळजीपूर्वक तपासणी सुरू आहे...",
        analyzingSubtitle = "OTP व वैयक्तिक नंबर फोनवरच लपवून तपासले जात आहेत.",
        threatTitle = "सावधान — संभाव्य फसवणूक",
        safeTitle = "सुरक्षित दिसत आहे",
        cautionTitle = "कृतीपूर्वी खात्री करा",
        listenButton = "ऐका",
        stopListeningButton = "थांबवा",
        call1930Button = "तक्रार / 1930 वर कॉल करा",
        redFlagsTitle = "हा धोका का आढळला",
        safeActionsTitle = "सुरक्षित पावले",
        settingsTitle = "सेटिंग्ज",
        serverSectionTitle = "पर्यायी सर्व्हर सेटिंग",
        baseUrlLabel = "सर्व्हर बेस URL (HTTPS किंवा localhost)",
        remoteConfigLabel = "रिमोट कॉन्फिग URL (पर्यायी JSON)",
        saveEndpoints = "URL जतन करा",
        testHealth = "/health तपासा",
        languageSectionTitle = "पसंतीची भाषा",
        appearanceSectionTitle = "डिस्प्ले मोड",
        daylightMode = "हाय-कॉन्ट्रास्ट डेलाइट मोड",
        darkShowcaseMode = "डार्क शोकेस मोड",
        privacyGuaranteesButton = "गोपनीयता हमी (DPDP)",
        resetStatsButton = "इतिहास साफ करा",
        privacyTitle = "गोपनीयता हमी",
        privacyBullets = listOf(
            "OTP, UPI PIN, PAN, आधार, कार्ड नंबर, खाते क्रमांक, नावे आणि फोन नंबर कोणत्याही सर्व्हरला पाठवण्यापूर्वी फोनवरच लपवले जातात.",
            "फोनवर फक्त अनामित संख्या व प्रकार (धोका श्रेणी, स्कोअर, वेळ) जतन केले जातात. मूळ मेसेज, लिंक किंवा स्क्रीनशॉट कधीही जतन होत नाहीत.",
            "कॉल ऑडिओ पूर्णपणे तुमच्या फोनवरच राहतो; तो कधीही अपलोड केला जात नाही.",
            "इंटरनेट नसेल किंवा सर्व्हरला 3 सेकंदांपेक्षा जास्त वेळ लागला तर स्थानिक नियम तात्काळ काम करतात.",
            "स्क्रीन किंवा सूचना तपासण्यासाठी तुमची परवानगी आवश्यक आहे.",
            "1930 वर क्लिक केल्यावर फक्त डायलर उघडतो — कॉल करण्याचा निर्णय नेहमी तुमचाच असतो.",
        ),
        shareEmptyHint = "कोणताही संशयास्पद मजकूर, लिंक, स्क्रीनशॉट किंवा कॉल रेकॉर्डिंग SecureDot मध्ये शेअर करा किंवा खाली पेस्ट करा.",
    )

    private val hindi = UiCopy(
        quickActions = "त्वरित विकल्प",
        dotGuide = "SecureDOT के रंग",
        notificationWarning = "हाल की सूचनाएँ देखें।",
        appTagline = "ऑन-डिवाइस स्कैम सुरक्षा",
        protectedTitle = "आप सुरक्षित हैं",
        protectedSubtitle = "चुने हुए ऐप में दिखने वाले संदेशों की जाँच चालू है।",
        pausedTitle = "सुरक्षा अस्थायी रूप से रुकी",
        pausedSubtitle = "मैन्युअल और शेयर-शीट जांच कभी भी ऑफलाइन चलती रहेगी।",
        liveProtection = "लाइव सुरक्षा",
        liveOn = "चालू",
        liveOff = "बंद",
        scanQrOrLink = "QR / लिंक जांचें",
        scanQrOrLinkSub = "पेस्ट या फोटो चुनें",
        checkCallAudio = "कॉल ऑडियो जांचें",
        checkCallAudioSub = "ऑडियो या टेक्स्ट",
        languageTile = "भाषा",
        privacyPill = "मूल चैट सेव नहीं होती",
        phaseNote = "स्क्रीन या सूचनाओं की जाँच के लिए लाइव सुरक्षा चुनें।",
        alertsSummaryTitle = "अनाम सुरक्षा सारांश",
        scansLabel = "जांचे गए",
        threatsLabel = "संदिग्ध",
        noThreatsYet = "अभी तक कोई संदिग्ध संदेश नहीं मिला है।",
        modelStatusTitle = "ऑन-डिवाइस इंजन स्थिति",
        scannerTitle = "मैसेज, QR या ऑडियो जांचें",
        scannerHint = "संदिग्ध SMS, WhatsApp टेक्स्ट, लिंक, QR या कॉल ट्रांसक्रिप्ट यहाँ पेस्ट करें...",
        checkNowButton = "सुरक्षा जांचें",
        pickImageButton = "फोटो / QR स्कैन",
        pickAudioButton = "कॉल ऑडियो चुनें",
        analyzingTitle = "सावधानी से जांच हो रही है...",
        analyzingSubtitle = "OTP व निजी नंबर फोन पर ही हटाकर जांच हो रही है।",
        threatTitle = "सावधान — संभावित धोखाधड़ी",
        safeTitle = "सुरक्षित लगता है",
        cautionTitle = "कार्रवाई से पहले पुष्टि करें",
        listenButton = "सुनें",
        stopListeningButton = "रोकें",
        call1930Button = "रिपोर्ट / 1930 पर कॉल करें",
        redFlagsTitle = "यह चेतावनी क्यों मिली",
        safeActionsTitle = "सुरक्षित अगला कदम",
        settingsTitle = "सेटिंग्स",
        serverSectionTitle = "वैकल्पिक विश्लेषण सर्वर",
        baseUrlLabel = "सर्वर बेस URL (HTTPS या localhost)",
        remoteConfigLabel = "रिमोट कॉन्फिग URL (वैकल्पिक JSON)",
        saveEndpoints = "URL सेव करें",
        testHealth = "/health जांचें",
        languageSectionTitle = "पसंदीदा भाषा",
        appearanceSectionTitle = "डिस्प्ले मोड",
        daylightMode = "हाई-कॉन्ट्रास्ट डेलाइट",
        darkShowcaseMode = "डार्क शोकेस मोड",
        privacyGuaranteesButton = "गोपनीयता गारंटी (DPDP)",
        resetStatsButton = "इतिहास मिटाएँ",
        privacyTitle = "गोपनीयता गारंटी",
        privacyBullets = listOf(
            "OTP, UPI PIN, PAN, आधार, कार्ड नंबर, खाता नंबर, नाम और फोन नंबर किसी भी वैकल्पिक API अनुरोध से पहले फोन पर ही हटा दिए जाते हैं।",
            "डिवाइस पर केवल अनाम गिनती व श्रेणियां (प्रकार, जोखिम स्कोर, समय) सेव होती हैं। कच्चे मैसेज, लिंक या स्क्रीनशॉट कभी सेव नहीं होते।",
            "कॉल ऑडियो पूरी तरह आपके फोन पर रहता है और कभी सर्वर पर नहीं भेजा जाता।",
            "ऑफलाइन होने पर या सर्वर से 3 सेकंड में जवाब न मिलने पर स्थानीय नियम तुरंत काम करते हैं।",
            "स्क्रीन या सूचनाओं की जाँच के लिए आपकी सहमति ज़रूरी है।",
            "1930 बटन केवल फोन डायलर खोलता है — कॉल का नियंत्रण हमेशा आपके पास रहता है।",
        ),
        shareEmptyHint = "कोई भी संदिग्ध टेक्स्ट, लिंक, स्क्रीनशॉट या कॉल रिकॉर्डिंग SecureDot पर शेयर करें या नीचे पेस्ट करें।",
    )
}
