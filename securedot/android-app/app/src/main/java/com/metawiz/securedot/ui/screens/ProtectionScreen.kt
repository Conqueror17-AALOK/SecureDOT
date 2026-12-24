package com.metawiz.securedot.ui.screens

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.NotificationManager
import android.content.ComponentName
import androidx.core.app.NotificationManagerCompat
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.metawiz.securedot.data.Options
import com.metawiz.securedot.data.PreferencesStore
import com.metawiz.securedot.data.Protection
import com.metawiz.securedot.service.NotificationFallbackService
import com.metawiz.securedot.service.SecureDotAccessibilityService
import com.metawiz.securedot.ui.strings.words
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.launch

@Composable
fun protectionReady(mode: Protection): Boolean {
    val context = LocalContext.current
    var ready by remember(mode) { mutableStateOf(false) }
    LifecycleResumeEffect(mode) {
        ready = when (mode) {
            Protection.SCREEN -> context.getSystemService(AccessibilityManager::class.java)
                ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                ?.any { it.resolveInfo.serviceInfo.name == SecureDotAccessibilityService::class.java.name &&
                    it.resolveInfo.serviceInfo.packageName == context.packageName } == true
            Protection.NOTIFICATIONS -> {
                val manager = context.getSystemService(NotificationManager::class.java)
                manager?.areNotificationsEnabled() == true &&
                    if (Build.VERSION.SDK_INT >= 27) {
                        manager.isNotificationListenerAccessGranted(ComponentName(context, NotificationFallbackService::class.java))
                    } else context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
            }
            Protection.OFF -> false
        }
        onPauseOrDispose { }
    }
    return ready
}

@Composable
fun ProtectionScreen(options: Options, preferences: PreferencesStore, done: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lang = options.lang
    var share by remember { mutableStateOf(options.liveServer) }
    var notice by remember(lang) { mutableStateOf("") }
    val remote = options.base.isNotBlank() || options.config.isNotBlank()
    val ready = protectionReady(options.mode)
    val overlayReady = protectionReady(Protection.SCREEN)
    fun settings(action: String) {
        try {
            context.startActivity(Intent(action))
        } catch (_: SecurityException) {
            notice = lang.words("Android has restricted this setting. Manual scans are available.", "Android ने यह सेटिंग रोकी है। मैन्युअल जाँच कर सकते हैं।", "Android ने ही सेटिंग रोखली आहे. मॅन्युअल तपासणी उपलब्ध आहे.")
        } catch (_: android.content.ActivityNotFoundException) {
            notice = lang.words("Open Android Settings to manage this permission.", "अनुमति के लिए Android सेटिंग्स खोलें।", "परवानगीसाठी Android सेटिंग्ज उघडा.")
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) settings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        else notice = lang.words("Notifications are off. You can still check messages manually.", "सूचनाएँ बंद हैं। मैन्युअल जाँच कर सकते हैं।", "सूचना बंद आहेत. मॅन्युअल तपासणी उपलब्ध आहे.")
    }
    fun consent(mode: Protection) {
        scope.launch {
            preferences.consent(mode, remote && share)
            when (mode) {
                Protection.SCREEN -> settings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                Protection.NOTIFICATIONS -> {
                    if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else settings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                }
                Protection.OFF -> done()
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(lang.words("Choose your protection", "अपनी सुरक्षा चुनें", "संरक्षण निवडा"),
            style = MaterialTheme.typography.headlineMedium)
        ReadingOptions(options, preferences)
        Text(lang.words("Both modes are optional. Scan or share messages without granting access.",
            "दोनों विकल्प वैकल्पिक हैं। बिना अनुमति के भी संदेश स्कैन या शेयर कर सकते हैं।",
            "दोन्ही पर्याय ऐच्छिक आहेत. परवानगी न देताही संदेश स्कॅन किंवा शेअर करता येतात."))
        if (options.mode != Protection.OFF) {
            Text(when {
                !options.live -> lang.words("Paused", "रुका हुआ", "थांबवले आहे")
                !ready -> lang.words("Android permission needed", "Android की अनुमति चाहिए", "Android ची परवानगी आवश्यक आहे")
                options.mode == Protection.SCREEN -> lang.words("Screen checks enabled", "स्क्रीन जाँच चालू है", "स्क्रीन तपासणी चालू आहे")
                else -> lang.words("Notification checks enabled", "सूचना जाँच चालू है", "सूचना तपासणी चालू आहे")
            }, fontWeight = FontWeight.Bold)
            Button(onClick = done, modifier = Modifier.fillMaxWidth()) {
                Text(lang.words("Done", "हो गया", "पूर्ण"))
            }
        }
        OutlinedButton(onClick = { consent(Protection.OFF) }, modifier = Modifier.fillMaxWidth()) {
            Text(lang.words("Use manual scans only", "सिर्फ़ मैन्युअल स्कैन करें", "फक्त मॅन्युअल तपासणी वापरा"),
                color = MaterialTheme.colorScheme.onSurface)
        }
        Surface(shape = RoundedCornerShape(20.dp)) {
            Column {
                SwitchRow(lang.words("Floating SecureDOT", "फ़्लोटिंग SecureDOT", "फ्लोटिंग SecureDOT"), options.pinMascot) {
                    scope.launch { preferences.pinMascot(it) }
                }
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(lang.words(
                        "Drag SecureDOT to either edge over other apps while Live Protection is on. Green is idle, amber is checking and red warns of danger.",
                        "लाइव सुरक्षा में SecureDOT को किसी भी ऐप के ऊपर स्क्रीन के किनारे खींचें। हरा यानी तैयार, पीला जाँच और लाल खतरा।",
                        "लाइव्ह संरक्षण सुरू असताना इतर अ‍ॅपवर SecureDOT कडेला ओढा. हिरवा म्हणजे सज्ज, पिवळा तपासणी आणि लाल धोका."))
                    if (options.pinMascot && !overlayReady) {
                        Text(lang.words("The dot needs SecureDOT screen protection in Accessibility. In notification mode it never reads screen text.",
                            "डॉट के लिए सुलभता में SecureDOT स्क्रीन सुरक्षा चालू करें। सूचना मोड में स्क्रीन नहीं पढ़ी जाती।",
                            "डॉटसाठी प्रवेशयोग्यतेत SecureDOT स्क्रीन संरक्षण सुरू करा. सूचना मोडमध्ये स्क्रीन वाचली जात नाही."))
                        OutlinedButton(onClick = { settings(Settings.ACTION_ACCESSIBILITY_SETTINGS) }) {
                            Text(lang.words("Open Accessibility", "सुलभता खोलें", "प्रवेशयोग्यता उघडा"), color = MaterialTheme.colorScheme.onSurface)
                        }
                    } else if (options.pinMascot) {
                        Text(lang.words("Seeing two icons? Disable the separate Android accessibility shortcut.",
                            "दो आइकन दिखें तो Android का अलग सुलभता शॉर्टकट बंद करें।",
                            "दोन चिन्हे दिसल्यास Android चा स्वतंत्र प्रवेशयोग्यता शॉर्टकट बंद करा."))
                    }
                }
            }
        }
        Text(lang.words("Your privacy", "आपकी गोपनीयता", "तुमची गोपनीयता"), style = MaterialTheme.typography.titleLarge)
        Text(lang.words("Automatic checks use text and positions temporarily. No screenshots, saved chats or automated taps. Locked screens, banks, payment apps, PINs, passwords, password managers and galleries are skipped.",
            "अपने आप जाँच में टेक्स्ट और स्थान अस्थायी रहते हैं। स्क्रीनशॉट, चैट सेव या अपने आप टैप नहीं होते। लॉक स्क्रीन, बैंक, भुगतान ऐप, पिन, पासवर्ड, पासवर्ड मैनेजर और गैलरी की जाँच नहीं होती।",
            "स्वयंचलित तपासणीत मजकूर आणि स्थान तात्पुरते राहतात. स्क्रीनशॉट, चॅट जतन किंवा स्वयंचलित टॅप होत नाहीत. लॉक स्क्रीन, बँका, पेमेंट अ‍ॅप, पिन, पासवर्ड, पासवर्ड मॅनेजर आणि गॅलरी वगळतो."))
        if (remote) {
            Text(lang.words("Optional live server checks send only risk labels, channel, language, a random request ID and score. No original text, phone numbers, URLs, OTPs or UPI IDs. Your server sees your IP address.",
                "लाइव जाँच में सर्वर को सिर्फ़ जोखिम संकेत, माध्यम, भाषा, रैंडम अनुरोध आईडी और अंक जाते हैं। मूल टेक्स्ट, फ़ोन नंबर, URL, OTP या UPI आईडी नहीं। सर्वर आपका IP देख सकता है।",
                "लाइव्ह तपासणीत सर्व्हरला फक्त जोखीम संकेत, माध्यम, भाषा, यादृच्छिक विनंती आयडी आणि गुण पाठवले जातात. मूळ मजकूर, फोन नंबर, URL, OTP किंवा UPI आयडी नाही. सर्व्हर तुमचा IP पाहू शकतो."))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = share, onCheckedChange = { share = it })
                Text(lang.words("Allow automatic checks to send these signals to my server.",
                    "ये संकेत मेरे सर्वर पर भेजने दें।", "हे संकेत माझ्या सर्व्हरला पाठवण्यास अनुमती द्या."))
            }
        }
        Text(lang.words("Manual and shared scans can send masked text and website names if you configure a server separately.",
            "अलग से सर्वर सेट करने पर मैन्युअल और शेयर किए स्कैन में निजी जानकारी छिपाकर टेक्स्ट और वेबसाइट के नाम भेजे जा सकते हैं।",
            "स्वतंत्र सर्व्हर सेट केल्यास मॅन्युअल आणि शेअर केलेल्या तपासणीत वैयक्तिक माहिती लपवलेला मजकूर आणि वेबसाइटची नावे पाठवली जाऊ शकतात."))
        Text(lang.words("Screen checks", "स्क्रीन जाँच", "स्क्रीन तपासणी"), style = MaterialTheme.typography.titleLarge)
        Text(lang.words("Accessibility reads visible messages in WhatsApp, WhatsApp Business, Google Messages and Telegram, plus the Chrome address bar and page text. Warnings appear beside risky text.",
            "सुलभता WhatsApp, WhatsApp Business, Google Messages और Telegram में दिखते संदेश और Chrome का पता व पेज पढ़ती है। संदिग्ध टेक्स्ट के पास चेतावनी दिखती है।",
            "प्रवेशयोग्यता WhatsApp, WhatsApp Business, Google Messages व Telegram मधील दिसणारे संदेश आणि Chrome मधील पत्ता व पान वाचते. संशयास्पद मजकुराजवळ इशारा दिसतो."))
        Button(onClick = { consent(Protection.SCREEN) }, modifier = Modifier.fillMaxWidth()) {
            Text(lang.words("I agree · Open Accessibility", "मैं सहमत हूँ · सुलभता खोलें", "मी सहमत आहे · प्रवेशयोग्यता उघडा"))
        }
        Text(lang.words("Notification checks", "सूचना जाँच", "सूचना तपासणी"), style = MaterialTheme.typography.titleLarge)
        Text(lang.words("Android grants broad notification access. SecureDOT checks only new, visible WhatsApp, WhatsApp Business and Google Messages notifications while unlocked. Allow SecureDOT to post warnings too.",
            "Android सभी सूचनाओं की अनुमति देता है। SecureDOT सिर्फ़ अनलॉक होने पर WhatsApp, WhatsApp Business और Google Messages की नई, दिखाई देने वाली सूचनाएँ जाँचता है। चेतावनी भेजने की अनुमति भी दें।",
            "Android सर्व सूचनांचा प्रवेश देतो. SecureDOT फक्त अनलॉक असताना WhatsApp, WhatsApp Business आणि Google Messages च्या नवीन, दिसणाऱ्या सूचना तपासतो. इशारे पाठवण्याची परवानगीही द्या."))
        OutlinedButton(onClick = { consent(Protection.NOTIFICATIONS) }, modifier = Modifier.fillMaxWidth()) {
            Text(lang.words("I agree · Set up notifications", "मैं सहमत हूँ · सूचनाएँ सेट करें", "मी सहमत आहे · सूचना सेट करा"),
                color = MaterialTheme.colorScheme.onSurface)
        }
        Text(lang.words("Choosing one mode stops the other. Pause from Home. Remove system access separately in Android Settings.",
            "एक विकल्प से दूसरा बंद होगा। होम पर रोकें। सिस्टम अनुमति Android सेटिंग्स से अलग हटाएँ।",
            "एक पर्याय निवडल्यास दुसरा बंद होतो. मुख्यपृष्ठावर थांबवा. सिस्टम परवानगी Android सेटिंग्जमधून स्वतंत्रपणे काढा."))
        if (notice.isNotEmpty()) Text(notice, color = MaterialTheme.colorScheme.error)
    }
}
