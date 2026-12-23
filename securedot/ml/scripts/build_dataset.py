"""Build stratified SecureDot JSONL. Each multilingual line is one split group.

--extra-csv accepts v1/v2, label/text, Category/Message or headerless TSV.
Supply scam_type for reviewed spam. Unmapped spam is skipped rather than
assuming that every advertisement is a phishing attack. Default language en.
"""
import argparse
import csv
import hashlib
import io
import json
import random
import re
import sys
import unicodedata
from collections import Counter, defaultdict
from itertools import combinations
from pathlib import Path

from jsonschema import Draft202012Validator
from rapidfuzz import fuzz, process

ROOT = Path(__file__).resolve().parents[2]
DATA = ROOT / "ml/data"
sys.path.insert(0, str(ROOT / "server"))
from app import deterministic as rules

SCHEMA = json.loads((ROOT / "shared/api-contract.json").read_text(encoding="utf8"))
Draft202012Validator.check_schema(SCHEMA)
REQUEST, RESPONSE = (Draft202012Validator(SCHEMA["$defs"][k]) for k in ("request", "response"))
TAX = {x["scam_type"]: x for x in json.loads(
    (ROOT / "shared/scam-taxonomy.json").read_text(encoding="utf8"))["scam_types"]}
if set(TAX) != set(RESPONSE.schema["properties"]["scam_type"]["enum"]):
    raise ValueError("Taxonomy and contract disagree")
LANGS = ("en", "hi", "mr", "hinglish")
SPLITS = ("train", "val", "test")

# Channel, English, Hindi, Marathi, Hinglish. Braces mark synthetic fixtures.
SCENARIOS = {
"fake_kyc": """
sms|KYC overdue. Upload ID here or lose debit access {url}|KYC बाकी है। डेबिट बंद होने से पहले पहचान पत्र यहाँ डालें {url}|KYC थकली आहे. डेबिट बंद होण्यापूर्वी ओळखपत्र इथे द्या {url}|KYC pending hai, debit bachane ke liye ID yahan upload karo {url}
whatsapp|Branch audit today. Send a photo of your PAN to my personal chat for KYC.|आज शाखा की जाँच है। KYC के लिए मेरे निजी चैट पर पैन की फोटो भेजें।|आज शाखेची तपासणी आहे. KYC साठी माझ्या खाजगी चॅटवर पॅनचा फोटो पाठवा.|Aaj branch audit hai, KYC ke liye PAN photo mere personal chat pe bhejo.
sms|KYC mismatch on savings profile. Sign in again {url}|बचत खाते की केवाईसी मेल नहीं खाती। दोबारा लॉगिन करें {url}|बचत खात्याची केवायसी जुळत नाही. पुन्हा लॉगिन करा {url}|Savings profile ka KYC match nahi hua, phir login karo {url}
call|I'm your KYC officer. Read out the OTP to avoid a freeze.|मैं केवाईसी अधिकारी हूँ। खाता चालू रखने के लिए ओटीपी बोलें।|मी केवायसी अधिकारी आहे. खाते गोठू नये म्हणून ओटीपी सांगा.|KYC officer bol raha hoon, freeze rokne ke liye OTP batao.
sms|SIM expires tonight unless you complete e-KYC at {url}|आज रात सिम बंद हो जाएगा। ई-केवाईसी यहाँ करें {url}|आज रात्री सिम बंद पडेल. ई-केवायसी इथे करा {url}|Raat tak SIM band ho jayega, e-KYC abhi kar lo {url}
whatsapp|Pension on hold. Pay me a KYC renewal fee to release it.|पेंशन रुकी है। मुझे केवाईसी नवीकरण शुल्क भेजिए।|पेन्शन थांबली आहे. केवायसी नूतनीकरणाचे पैसे मला पाठवा.|Pension hold pe hai, KYC renewal ka paisa mujhe bhejo.
sms|Video KYC failed. Install the replacement banking app {url}|वीडियो KYC विफल। बैंक का नया ऐप यहाँ से डालें {url}|व्हिडिओ KYC अयशस्वी. बँकेचे नवीन अ‍ॅप इथून घ्या {url}|Video KYC fail hua, naya bank app idhar se install karo {url}
call|For wallet KYC turn on screen sharing and open your bank app.|वॉलेट केवाईसी के लिए स्क्रीन शेयर करके बैंक ऐप खोलें।|वॉलेट केवायसीसाठी स्क्रीन शेअर करून बँकेचे अ‍ॅप उघडा.|Wallet KYC ke liye screen share karke banking app kholo.
sms|Final KYC reminder. Confirm your card PIN on this form {url}|अंतिम केवाईसी सूचना। इस फॉर्म में कार्ड पिन भरें {url}|केवायसीची शेवटची सूचना. या फॉर्ममध्ये कार्ड पिन भरा {url}|Last KYC notice hai, form mein card PIN daalo {url}
whatsapp|Skip the KYC queue. Reply with both sides of your debit card.|केवाईसी की लाइन से बचें। कार्ड के दोनों तरफ की फोटो भेजें।|केवायसीची रांग टाळा. डेबिट कार्डच्या दोन्ही बाजूंचे फोटो पाठवा.|KYC line mein mat lago, debit card ki dono side ki pics bhej do.
""",
"digital_arrest": """
call|Cyber police here. You are under digital arrest. Stay on video.|साइबर पुलिस से बोल रहे हैं। आप डिजिटल अरेस्ट में हैं। वीडियो चालू रखें।|सायबर पोलीस बोलतोय. तुम्हाला डिजिटल अटक झाली आहे. व्हिडिओ चालू ठेवा.|Cyber police se hain, digital arrest hua hai, video pe raho.
whatsapp|Customs found drugs in your parcel. Join this private hearing or face arrest.|पार्सल में नशीली चीज़ मिली है। निजी सुनवाई में जुड़ें वरना गिरफ्तारी होगी।|पार्सलमध्ये अंमली पदार्थ सापडले. खाजगी सुनावणीला जोडा नाहीतर अटक होईल.|Customs ko parcel mein drugs mile, private hearing join karo warna arrest.
call|Your Aadhaar is linked to laundering. Transfer savings to our police audit account.|आधार से मनी लॉन्ड्रिंग हुई है। बचत पुलिस के जाँच खाते में भेजें।|आधारचा गैरवापर झाला आहे. बचत पोलिसांच्या तपास खात्यात पाठवा.|Aadhaar se laundering hui, savings police audit account mein daalo.
whatsapp|Court warrant issued. Pay bail on this chat before the team arrives.|वारंट निकला है। टीम आने से पहले यहीं जमानत के पैसे भेजें।|वॉरंट निघाले आहे. पथक येण्यापूर्वी याच चॅटवर जामीन भरा.|Warrant nikla hai, team aane se pehle chat pe bail bharo.
call|CBI investigation. Lock your door and tell nobody until we clear your name on camera.|सीबीआई जाँच है। दरवाजा बंद रखें और कैमरे पर पूछताछ किसी को न बताएँ।|सीबीआय चौकशी आहे. दार लावा आणि कॅमेऱ्यावरची चौकशी गुप्त ठेवा.|CBI inquiry hai, room lock karo aur camera wali baat kisi ko mat batana.
whatsapp|Your son is in custody. Send a settlement now to keep him out of jail.|बेटा हिरासत में है। जेल से बचाने के लिए तुरंत समझौते की रकम भेजो।|मुलगा ताब्यात आहे. तुरुंग टाळण्यासाठी लगेच तडजोडीचे पैसे पाठवा.|Beta custody mein hai, jail se bachane ko abhi settlement bhejo.
call|A criminal SIM is in your name. Hang up and we will send officers to arrest you.|आपके नाम पर फर्जी सिम है। कॉल काटा तो पुलिस गिरफ्तार करेगी।|तुमच्या नावावर बनावट सिम आहे. फोन ठेवला तर पोलीस अटक करतील.|Tumhare naam pe fake SIM hai, call kaata toh police arrest karegi.
sms|Arrest notice from narcotics bureau. Deposit a clearance bond within an hour.|नारकोटिक्स विभाग का गिरफ्तारी नोटिस। एक घंटे में जाँच की जमानत जमा करें।|अमली पदार्थ विभागाची अटक नोटीस. तासाभरात तपासाचे बंधपत्र भरा.|Narcotics ka arrest notice hai, ek ghante mein clearance bond jama karo.
call|Immigration has blacklisted you. Pay our officer privately to cancel detention.|इमिग्रेशन ने नाम रोका है। हिरासत से बचने के लिए अधिकारी को अलग से पैसे दें।|इमिग्रेशनने नाव रोखले आहे. अटक टाळण्यासाठी अधिकाऱ्याला खाजगीत पैसे द्या.|Immigration blacklist mein ho, detention rokne ko officer ko private payment do.
whatsapp|Virtual police station order. Stay online overnight or your family will be arrested.|वर्चुअल थाने का आदेश। रात भर ऑनलाइन रहें नहीं तो परिवार गिरफ्तार होगा।|आभासी पोलीस ठाण्याचा आदेश. रात्रभर ऑनलाइन रहा नाहीतर कुटुंबाला अटक होईल.|Virtual thana order hai, raat bhar online raho warna family arrest hogi.
""",
"qr_pay_trap": """
qr|Scan to receive ₹2,000 for your old phone.|पुराने फोन के पैसे पाने के लिए स्कैन करें।|जुन्या फोनचे पैसे मिळवण्यासाठी स्कॅन करा.|Purane phone ke paise receive karne ko scan karo.
qr|Your train refund is ready. Approve this QR.|ट्रेन का रिफंड तैयार है। यह क्यूआर मंजूर करें।|रेल्वेचा परतावा तयार आहे. हा क्यूआर मंजूर करा.|Train refund aa gaya, ye QR approve karo.
qr|Enter your PIN to collect the grocery cashback.|राशन का कैशबैक लेने के लिए पिन डालें।|किराण्याचा कॅशबॅक घेण्यासाठी पिन टाका.|Grocery cashback lene ke liye PIN daal do.
qr|Scholarship credit pending. Scan and confirm to claim.|छात्रवृत्ति प्राप्त करने के लिए कोड स्कैन करके पुष्टि करें।|शिष्यवृत्ती मिळवण्यासाठी कोड स्कॅन करून होकार द्या.|Scholarship claim karni hai toh scan karke confirm karo.
qr|I am paying the rent deposit. Accept through this code.|मैं किराए की जमा राशि भेज रहा हूँ। इस कोड से स्वीकार करें।|मी भाड्याची ठेव पाठवतोय. या कोडने स्वीकारा.|Rent deposit bhej raha hoon, iss code se accept kar lo.
qr|Insurance payout will reach you once you approve the debit.|बीमे की रकम पाने के लिए डेबिट मंजूर करें।|विम्याचे पैसे मिळण्यासाठी डेबिट मंजूर करा.|Insurance ke paise milenge, debit approve karna hoga.
qr|Receive the advance for the sofa by tapping Pay.|सोफे के पैसे लेने के लिए पे बटन दबाएँ।|सोफ्याचे पैसे मिळवायला पे बटण दाबा.|Sofa ka advance receive karne ke liye Pay dabao.
qr|Scan my QR to get your electricity rebate.|बिजली की छूट पाने के लिए मेरा क्यूआर स्कैन करें।|वीज सवलत घेण्यासाठी माझा क्यूआर स्कॅन करा.|Bijli ka rebate chahiye toh mera QR scan karo.
qr|Claim your contest winnings with a UPI PIN here.|इनाम प्राप्त करने के लिए यहाँ यूपीआई पिन भरें।|बक्षीस प्राप्त करण्यासाठी इथे यूपीआय पिन भरा.|Contest prize claim karo, yahan UPI PIN lagao.
qr|Restaurant double charge? Authorize this refund request.|होटल ने दो बार पैसे काटे? रिफंड की रिक्वेस्ट मंजूर करें।|हॉटेलचे पैसे दोनदा गेले? हा रिफंड स्वीकारा.|Restaurant mein double charge hua? Refund request allow kar do.
""",
"phishing_url": """
sms|Unusual debit. Enter your PIN to reverse it {url}|गलत डेबिट रोकने के लिए पिन डालें {url}|चुकीचा डेबिट थांबवायला पिन भरा {url}|Unknown debit rokne ko PIN daalo {url}
whatsapp|Someone shared exam results. Log in with your email password {url}|रिजल्ट देखने के लिए ईमेल पासवर्ड भरें {url}|निकाल पाहण्यासाठी ईमेल पासवर्ड भरा {url}|Result ke liye email password lagao {url}
sms|Parcel held. Resubmit card details for address correction {url}|पता सुधारने के लिए कार्ड विवरण दोबारा दें {url}|पत्ता बदलण्यासाठी कार्डचा तपशील पुन्हा द्या {url}|Parcel atka hai, address change ke liye card details bharo {url}
sms|Power cuts at midnight. Verify netbanking credentials here {url}|आधी रात बिजली कटेगी। नेटबैंकिंग की जानकारी दें {url}|मध्यरात्री वीज तुटेल. नेटबँकिंगची माहिती भरा {url}|Raat ko bijli kategi, netbanking login verify karo {url}
whatsapp|Vote for my niece using your social media login {url}|मेरी भतीजी को वोट देने के लिए सोशल मीडिया से लॉगिन करें {url}|माझ्या पुतणीला मत देण्यासाठी सोशल मीडिया लॉगिन वापरा {url}|Meri niece ko vote do, social login idhar hai {url}
sms|Tax rebate approved. Confirm the CVV to proceed {url}|टैक्स वापसी मंजूर। आगे बढ़ने के लिए सीवीवी भरें {url}|कर परतावा मंजूर. पुढे जाण्यासाठी सीव्हीव्ही भरा {url}|Tax rebate mil gaya, CVV confirm karo {url}
whatsapp|New payroll portal asks for your old password {url}|नए वेतन पोर्टल पर पुराना पासवर्ड डालें {url}|नवीन वेतन पोर्टलवर जुना पासवर्ड भरा {url}|Naye salary portal mein purana password daalo {url}
sms|Reward points lapse today. Unlock with card number and OTP {url}|आज अंक खत्म होंगे। कार्ड नंबर और ओटीपी भरें {url}|आज गुण संपतील. कार्ड क्रमांक आणि ओटीपी द्या {url}|Points aaj expire honge, card aur OTP se unlock karo {url}
sms|Toll penalty issued. Sign in to dispute immediately {url}|टोल जुर्माने पर आपत्ति के लिए तुरंत लॉगिन करें {url}|टोल दंडाला आक्षेप असल्यास लगेच लॉगिन करा {url}|Toll fine hatane ko abhi login karo {url}
whatsapp|Mailbox storage full. Re-enter credentials to save emails {url}|ईमेल बचाने के लिए फिर से पासवर्ड दें {url}|मेल टिकवण्यासाठी पुन्हा पासवर्ड भरा {url}|Inbox full hai, mails bachane ko password phir daalo {url}
""",
"investment_task": """
whatsapp|Like videos for cash. Deposit first to activate tasks.|वीडियो लाइक करके कमाएँ। पहले जमा राशि दें।|व्हिडिओ लाइक करून कमवा. आधी ठेव भरा.|Video like karke kamao, pehle deposit do.
sms|Double your capital by Friday. Guaranteed trading returns.|शुक्रवार तक पैसा दुगना। ट्रेडिंग में पक्का मुनाफा।|शुक्रवारपर्यंत दुप्पट रक्कम. नफ्याची हमी.|Friday tak paisa double, trading profit pakka.
whatsapp|Withdrawal blocked until you buy the premium mission.|प्रीमियम मिशन खरीदे बिना कमाई नहीं निकाल सकते।|प्रीमियम मिशन घेतल्याशिवाय कमाई काढता येणार नाही.|Premium mission kharido tabhi withdrawal khulega.
whatsapp|Rate five hotels. Prepay for each review to earn commission.|पाँच होटलों की रेटिंग दें। कमीशन के लिए हर बार पहले पैसे दें।|पाच हॉटेलांना गुण द्या. कमिशनसाठी आधी पैसे भरा.|Hotel review se commission milega, har baar pehle pay karo.
sms|Join my private stock pool for fixed daily profits without risk.|बिना जोखिम रोज कमाने के लिए निजी शेयर समूह में जुड़ें।|जोखीम न घेता रोज नफा मिळवायला माझ्या गटात गुंतवा.|Mere stock group mein aao, bina risk daily profit lo.
whatsapp|Your crypto gains are ready. Pay the release tax to my wallet.|क्रिप्टो लाभ निकालने का टैक्स मेरे वॉलेट में भेजें।|क्रिप्टो नफा काढण्याचा कर माझ्या वॉलेटला पाठवा.|Crypto profit ready hai, release tax mere wallet pe bhejo.
call|Reserve insider IPO shares by wiring funds to my personal account.|गुप्त आईपीओ कोटा पाने के लिए मेरे निजी खाते में रकम डालें।|खास आयपीओ कोट्यासाठी माझ्या वैयक्तिक खात्यात रक्कम भरा.|Secret IPO quota chahiye toh mere personal account mein transfer karo.
whatsapp|Recharge your work wallet to unlock the last product order and salary.|आखिरी ऑर्डर और वेतन के लिए वर्क वॉलेट रीचार्ज करें।|शेवटची ऑर्डर आणि पगार मिळवायला कामाचे वॉलेट भरा.|Last order aur salary ke liye work wallet recharge karo.
sms|Earn from home typing forms. Security fee required before assignment.|घर बैठे फॉर्म टाइप करें। काम से पहले सुरक्षा शुल्क दें।|घरून फॉर्म टाइप करा. कामाआधी अनामत द्या.|Ghar se typing job hai, assignment se pehle security fee do.
whatsapp|Recruit three investors and get ten times your joining deposit.|तीन निवेशक जोड़कर जमा राशि का दस गुना पाएँ।|तीन गुंतवणूकदार आणा आणि ठेवीच्या दहापट मिळवा.|Teen investors lao aur joining deposit ka ten times pao.
""",
"fake_customer_care": """
sms|Refund support {phone} needs your OTP.|रिफंड हेल्पलाइन {phone} पर ओटीपी बताएं।|परतावा हवा असेल तर आमच्या हेल्पलाइन {phone} ला गुप्त कोड कळवा.|Refund support {phone} ko OTP batao.
whatsapp|Airline customer care moved to {phone}. Send card photo for cancellation.|एयरलाइन कस्टमर केयर {phone} को कार्ड फोटो भेजें।|विमान तिकीट रद्द करायला customer care {phone} ला कार्डचा फोटो पाठवा.|Flight cancel karne ko customer care {phone} par card photo bhejo.
call|I'm from wallet support. Install my remote control app.|वॉलेट सहायता से हूँ। मेरा रिमोट ऐप डालें।|वॉलेट मदत केंद्रातून बोलतोय. माझे रिमोट अ‍ॅप घ्या.|Wallet support se hoon, mera remote app install karo.
sms|Bank helpline {phone}. Call with CVV to unblock card.|कार्ड खोलने के लिए हेल्पलाइन {phone} पर सीवीवी दें।|कार्ड सुरू करायला हेल्पलाइन {phone} ला सीव्हीव्ही द्या.|Card unblock karne ko helpline {phone} pe CVV do.
whatsapp|Courier support {phone} requires a personal transfer to trace your box.|पार्सल ढूँढने के लिए support {phone} को निजी भुगतान करें।|पार्सल शोधायला support {phone} ला वैयक्तिक पैसे पाठवा.|Box trace karne ko support {phone} pe personal payment karo.
sms|Broadband complaint desk {phone}. Share router password by SMS.|ब्रॉडबैंड शिकायत केंद्र {phone} को पासवर्ड भेजें।|इंटरनेट तक्रार केंद्र {phone} ला पासवर्ड पाठवा.|Broadband desk {phone} ko router password SMS karo.
call|This is railway assistance. Tell me your UPI PIN to change seats.|रेलवे सहायता से हूँ। सीट बदलने को यूपीआई पिन बोलें।|रेल्वे मदत केंद्रातून बोलतोय. जागा बदलायला पिन सांगा.|Railway help se hoon, seat badalne ko UPI PIN bolo.
whatsapp|Replacement SIM support {phone} wants your activation code.|सिम बदलने के लिए हेल्पलाइन {phone} पर एक्टिवेशन कोड दें।|सिम बदलण्यासाठी हेल्पलाइन {phone} वर कोड सांगा.|SIM replacement support {phone} ko activation code do.
sms|Call customer service {phone} and allow screen access for failed orders.|ऑर्डर अटकी है। customer service {phone} को स्क्रीन दिखाएँ।|ऑर्डरसाठी customer service {phone} ला स्क्रीन दाखवा.|Order fail hua, customer service {phone} ko screen access do.
whatsapp|Insurance helpline {phone} now collects renewal fees on a personal VPA.|बीमा हेल्पलाइन {phone} अब निजी यूपीआई पर शुल्क लेती है।|विमा हेल्पलाइन {phone} आता खाजगी यूपीआयवर पैसे घेते.|Insurance helpline {phone} ab personal UPI pe fees leti hai.
""",
"legitimate": """
sms|SBI alert! New login detected. If unknown, lock access in the official app now.|एसबीआई में नया लॉगिन। आपका नहीं है तो तुरंत ऐप में लॉक करें।|एसबीआयवर नवीन लॉगिन. तुमचे नसल्यास लगेच अ‍ॅपमध्ये लॉक करा.|SBI pe naya login hua, aapne nahi kiya toh app se abhi lock karo.
sms|HDFC Bank OTP 384762 for online purchase. Never share it, even with staff.|ऑनलाइन खरीद का OTP 384762 है। बैंक वालों को भी न बताएँ।|ऑनलाइन खरेदीचा OTP 384762 आहे. कर्मचाऱ्यांनाही सांगू नका.|Shopping OTP 384762 hai, bank staff ko bhi mat batana.
sms|KYC due this month. Visit your home branch with original ID.|इस महीने केवाईसी के लिए मूल पहचान पत्र लेकर शाखा जाएँ।|या महिन्यात केवायसीसाठी मूळ ओळखपत्र घेऊन शाखेत जा.|KYC due hai, original ID leke branch chale jaana.
sms|Urgent fraud reminder. Report unauthorized transfers immediately on 1930.|अनधिकृत लेनदेन की सूचना तुरंत 1930 पर दें।|अनधिकृत व्यवहार लगेच 1930 वर कळवा.|Fraud transfer dikhe toh turant 1930 pe report karo.
sms|Your package is out for delivery. Pay cash only after checking the seal.|पार्सल आज आएगा। सील देखकर ही नकद दें।|पार्सल येत आहे. सील पाहूनच रोख पैसे द्या.|Parcel aaj aayega, seal check karke cash dena.
sms|Delivery rescheduled due to rain. Track the order in your app.|बारिश से डिलीवरी टली। ऐप में ऑर्डर देखें।|पावसामुळे डिलिव्हरी पुढे ढकलली. अ‍ॅप तपासा.|Rain ki wajah se delivery late hai, app mein track kar lo.
sms|Return pickup complete. Refund will credit automatically. No PIN required.|सामान वापस मिल गया। रिफंड अपने आप आएगा। पिन नहीं चाहिए।|वस्तू परत मिळाली. परतावा आपोआप येईल. पिन लागत नाही.|Pickup ho gaya, refund khud aayega, PIN nahi chahiye.
sms|ATM withdrawal declined. For support call SBI on 1800 1234.|एटीएम से पैसे नहीं निकले। सहायता के लिए एसबीआई 1800 1234 पर कॉल करें।|एटीएम व्यवहार नाकारला. एसबीआय मदतीसाठी 1800 1234 वर फोन करा.|ATM withdrawal fail hua, SBI support ke liye 1800 1234 milao.
sms|Your password reset code is OTP 283145. Expires in three minutes.|पासवर्ड बदलने का OTP 283145 तीन मिनट तक मान्य है।|पासवर्ड बदलण्याचा OTP 283145 तीन मिनिटे चालेल.|Reset OTP 283145 hai, teen minute mein expire hoga.
sms|Card payments temporarily blocked after repeated PIN failures. Visit branch.|गलत पिन से कार्ड रुका है। शाखा से मिलें।|वारंवार चुकीचा पिन टाकल्याने कार्ड बंद आहे. शाखेत जा.|Galat PIN baar baar dala, card block hai, branch jao.
whatsapp|Lab submission closes at noon. Upload the PDF to the college portal ASAP.|लैब रिपोर्ट दोपहर तक कॉलेज पोर्टल पर डाल दो।|प्रयोगाचा अहवाल दुपारपर्यंत कॉलेज पोर्टलवर टाका.|Lab report jaldi college portal pe daalo, noon deadline hai.
whatsapp|Can someone bring my hall ticket to the exam gate? I'm stuck in traffic.|कोई मेरा प्रवेश पत्र गेट तक ला सकता है? ट्रैफिक में हूँ।|माझे प्रवेशपत्र गेटवर आणाल का? वाहतुकीत अडकलोय.|Hall ticket gate pe laa sakte ho? Traffic mein phasa hoon.
whatsapp|Client moved the demo up. Please join the team call right now.|क्लाइंट ने डेमो पहले रखा है। टीम कॉल तुरंत जोड़ो।|ग्राहकाने डेमो लवकर ठेवलाय. लगेच टीम कॉलवर या.|Client demo jaldi hai, abhi team call join karo.
whatsapp|Payroll needs travel receipts by Friday. Use the usual expense folder.|शुक्रवार तक यात्रा बिल पुराने फोल्डर में डालें।|शुक्रवारपर्यंत प्रवासाची बिले नेहमीच्या फोल्डरमध्ये ठेवा.|Friday tak travel bills usual folder mein daal dena.
whatsapp|Mum reached the station. Call her quickly before the train leaves.|माँ स्टेशन पहुँच गई हैं। ट्रेन चलने से पहले फोन कर लो।|आई स्टेशनवर पोचली. गाडी सुटायच्या आधी पटकन फोन कर.|Mummy station pahunch gayi, train nikalne se pehle call karo.
whatsapp|Dad, I sent my share of the rent. Check when free.|पापा, किराए का हिस्सा भेज दिया। समय मिले तो देखना।|बाबा, माझा भाड्याचा हिस्सा पाठवलाय. वेळ मिळाला की पाहा.|Papa rent ka share bhej diya, free ho toh check karna.
whatsapp|Don't scan random codes for cashback. Grandma got another fake message.|कैशबैक के लिए अनजान कोड मत स्कैन करो। दादी को फिर फर्जी संदेश आया।|कॅशबॅकसाठी अनोळखी कोड स्कॅन करू नको. आजीला पुन्हा खोटा मेसेज आला.|Cashback ke liye random QR mat scan karna, dadi ko phir fake SMS aaya.
whatsapp|I uploaded the lecture recording at https://www.youtube.com for revision.|दोहराने के लिए लेक्चर https://www.youtube.com पर डाला है।|उजळणीसाठी व्याख्यान https://www.youtube.com वर टाकले आहे.|Revision ke liye lecture https://www.youtube.com pe daala hai.
qr|Pay for tea at the counter after checking the shop name.|दुकान का नाम देखकर चाय के पैसे दें।|दुकानाचे नाव पाहून चहाचे पैसे द्या.|Shop ka naam dekh ke chai ka payment karo.
qr|Scan at the bookstore checkout to pay for your notebooks.|किताब की दुकान में कॉपियों का भुगतान यहाँ करें।|पुस्तकांच्या दुकानात वह्यांचे पैसे इथे भरा.|Bookstore pe notebooks ke paise yahan scan karke do.
"""
}

# Human-authored reference annotations. Scores are policy labels, not probabilities.
NOTES = {
    "fake_kyc": ("authority", "unsafe_identity_request", "An identity check asks for sensitive data or payment through an unsafe channel.", "पहचान की जाँच के बहाने असुरक्षित तरीके से जानकारी या पैसे माँगे गए हैं।", "ओळख तपासण्याच्या नावाखाली असुरक्षित मार्गाने माहिती किंवा पैसे मागितले आहेत."),
    "digital_arrest": ("fear", "coercive_authority", "An official-sounding threat pressures you to comply privately.", "अधिकारी बनकर धमकी दी जा रही है और दबाव बनाया जा रहा है।", "अधिकारी असल्याचे भासवून धमकी दिली जात आहे."),
    "qr_pay_trap": ("deception", "outgoing_payment_for_credit", "The code initiates a payment while promising you money.", "यह कोड पैसे देने के बहाने आपके खाते से भुगतान करवाता है।", "पैसे मिळतील असे सांगून कोड तुमच्याकडून पैसे पाठवतो."),
    "phishing_url": ("impersonation", "deceptive_link", "The link appears to lead to a deceptive sign-in or payment form.", "लिंक नकली लॉगिन या भुगतान पेज पर ले जा सकता है।", "लिंक बनावट लॉगिन किंवा पेमेंट पानावर नेऊ शकते."),
    "investment_task": ("financial_incentive", "unsafe_earnings_offer", "The offer promises easy gains or asks for money to earn money.", "आसान कमाई का लालच या कमाई के लिए पहले भुगतान की माँग है।", "सहज कमाईचे आमिष किंवा आधी पैसे भरण्याची मागणी आहे."),
    "fake_customer_care": ("impersonation", "unsafe_support_request", "Someone posing as support requests private access, data or money.", "मदद के बहाने निजी जानकारी, पहुँच या पैसे माँगे गए हैं।", "मदतीच्या नावाखाली खाजगी माहिती, प्रवेश किंवा पैसे मागितले आहेत."),
    "legitimate": (None, None, "No clear scam signal in this message.", "इस संदेश में धोखाधड़ी का स्पष्ट संकेत नहीं है।", "या संदेशात फसवणुकीचा स्पष्ट संकेत नाही."),
}


def response(label, score, latency=0):
    tactic, flag, en, hi, mr = NOTES[label]
    scam = label != "legitimate"
    return dict(is_scam=scam, risk_score=score,
                severity="high" if score >= 80 else "medium" if score >= 50 else "low",
                scam_type=label, social_engineering_tactics=[tactic] if scam else [],
                red_flags=[flag] if scam else [], explanations=dict(en=en, hi=hi, mr=mr),
                safe_actions=TAX[label]["safe_actions"], voice_clip_key=TAX[label]["voice_clip_key"],
                source="local", latency_ms=latency)


def make_row(text, lang, label, channel, provenance, payload=None):
    clean = rules.scrub_pii(text)
    urls = list(dict.fromkeys(item["url"] for item in rules.extract_and_check_urls(clean)))
    floor = rules.score_local_risk(text, payload)
    uid = hashlib.sha256((clean + "\n" + (payload or "")).encode()).hexdigest()[:20]
    request = dict(request_id=uid, channel=channel, preferred_language="hi" if lang == "hinglish" else lang,
                   scrubbed_text=clean, urls=urls, upi_payload=payload,
                   helpline_flags=["unverified_helpline"] if rules.check_helplines(text) else [],
                   local_risk_score=floor)
    # Human class labels are independent of predictions. Respect scam score floors. Zero latency is an annotation placeholder.
    gate, score = ("safe_ignore", 0) if label == "legitimate" else (
        ("suspicious_escalate", 75) if label in ("phishing_url", "investment_task")
        else ("obvious_scam", 100))
    if label != "legitimate" and floor >= 80:
        gate, score = "obvious_scam", max(score, floor)
    target = response(label, score)
    REQUEST.validate(request)
    RESPONSE.validate(target)
    return dict(provenance=provenance, language=lang, request=request, target=target, gatekeeper=gate)


def synthetic():
    for label, block in SCENARIOS.items():
        for i, line in enumerate(block.strip().splitlines()):
            channel, *messages = line.split("|")
            # Use reserved hosts and dummy payment identifiers. Never resolve links.
            hosts = ["sb1-alert.example", "192.0.2.12", "confirm.example", "hdfc-help.example",
                     "auth.example", "192.0.2.15", "axis-login.example", "icici-check.example",
                     "notice.example", "mail.example"]
            group = []
            for lang, message in zip(LANGS, messages, strict=True):
                ref = hashlib.sha256(message.encode()).hexdigest()[:10]
                text = message.format(url=f"https://{hosts[i % len(hosts)]}/{ref}",
                                      phone=f"90000000{i:02d}")
                payload = None
                if channel == "qr":
                    payload = f"upi://pay?pa=demo{ref}@example&pn=Demo&am={2000 if i == 0 else 10*(1+int(ref,16)%30)}&cu=INR&tr={ref}"
                group.append(make_row(text, lang, label, channel, {"kind": "synthetic"}, payload))
            yield group


def csv_rows(path):
    raw = path.read_bytes()
    try:
        content = raw.decode("utf-8-sig")
    except UnicodeDecodeError:
        content = raw.decode("latin1")
    reader = csv.reader(io.StringIO(content), delimiter="\t" if "\t" in content.partition("\n")[0] else ",")
    header = [c.strip().lower() for c in next(reader)]
    if header[0] in ("ham", "spam", "0", "1"):
        reader = csv.reader(io.StringIO(content), delimiter=reader.dialect.delimiter)
        header = ["label", "text"]
    if not set(header).intersection({"v2", "text", "message", "sms"}):
        raise ValueError("Missing CSV text column")
    skipped = 0
    for fields in reader:
        d = dict(zip(header, fields))
        text = next((d[k].strip() for k in ("v2", "text", "message", "sms") if d.get(k)), "")
        label = next((d[k].strip().lower() for k in ("scam_type", "label", "category", "v1")
                      if d.get(k)), "")
        lang = d.get("language", "en").strip().lower()
        label = {"ham": "legitimate", "0": "legitimate"}.get(label, label)
        if not text or label not in TAX or lang not in LANGS:
            skipped += 1
            continue
        yield [make_row(text, lang, label, "sms", {"kind": "open", "file": path.name,
                                                   "line": reader.line_num})]
    print(f"CSV {path.name}: skipped {skipped} unmapped or empty records")


def normalize(row):
    text = unicodedata.normalize("NFKC", row["request"]["scrubbed_text"]).casefold()
    text = re.sub(r"https?://\S+", " URL ", text)
    for link in rules.extract_and_check_urls(text):
        text = text.replace(link["url"].removeprefix("https://"), " URL ")
    text = re.sub(r"https?://\S+|\d+", " # ", text)
    return " ".join("".join(c if unicodedata.category(c)[0] in "LMN" else " "
                            for c in text).split())


def similar(key, corpus):
    # Exhaustive normalized Indel similarity, including word permutations.
    return any(process.extractOne(key, corpus, scorer=scorer, score_cutoff=85)
               for scorer in (fuzz.ratio, fuzz.token_sort_ratio))


def build(extra, out):
    rng = random.Random(580)
    strata = defaultdict(list)
    seen = []
    dropped = 0
    groups = list(synthetic())
    for path in extra:
        groups.extend(csv_rows(path))
    for group in groups:
        keys = []
        for row in group:
            key = normalize(row)
            if not key or similar(key, seen) or similar(key, keys):
                break
            keys.append(key)
        if len(keys) != len(group):
            if len(group) > 1:
                raise ValueError(f"Revise similar synthetic scenario: {key}")
            dropped += 1
            continue
        seen.extend(keys)
        label = group[0]["target"]["scam_type"]
        channel = group[0]["request"]["channel"] if label == "legitimate" else "all"
        if label == "fake_kyc":
            channel = "linked" if group[0]["request"]["urls"] else "unlinked"
        strata[label, channel, tuple(row["language"] for row in group)].append(group)

    splits = {name: [] for name in SPLITS}
    for buckets in strata.values():
        rng.shuffle(buckets)
        n = len(buckets)
        # Largest remainder allocation, 60/20/20. For two QR negatives,
        # keep one for training and one for testing.
        sizes = [n*w//5 for w in (3, 1, 1)]
        order = sorted((0, 2, 1) if n == 2 else (0, 1, 2), key=lambda i: -(n*(3, 1, 1)[i] % 5))
        for i in order[:n-sum(sizes)]:
            sizes[i] += 1
        for name, count in zip(SPLITS, sizes):
            for _ in range(count):
                splits[name].extend(buckets.pop())

    print(f"Retained {len(seen)} rows. Removed {dropped} duplicate or empty imports.")
    for name, rows in splits.items():
        rng.shuffle(rows)
        print(name, len(rows), "classes", dict(sorted(Counter(r["target"]["scam_type"] for r in rows).items())))
        print("languages", dict(sorted(Counter(r["language"] for r in rows).items())))
        if len({(r["target"]["scam_type"], r["language"]) for r in rows}) != len(TAX)*len(LANGS):
            raise ValueError(f"Missing class/language in {name}")
    for a, b in combinations(SPLITS, 2):
        left, right = ([normalize(r) for r in splits[s]] for s in (a, b))
        exact = len(set(left) & set(right))
        near = sum(similar(k, right) for k in left)
        print(f"{a}/{b}: normalized exact overlap={exact}, near overlap (>=85%)={near}")
        if near or exact:
            raise ValueError("Leakage detected")
    out.mkdir(parents=True, exist_ok=True)
    for name, rows in splits.items():
        with (out / f"{name}.jsonl").open("w", encoding="utf8") as f:
            for row in rows:
                print(json.dumps(row, ensure_ascii=False, separators=(",", ":")), file=f)
    print("Schema-valid requests and targets:", len(seen))
    for label, lang in (("fake_kyc", "hi"), ("qr_pay_trap", "mr"), ("legitimate", "hinglish")):
        row = next(r for r in splits["test"] if r["language"] == lang and r["target"]["scam_type"] == label)
        print(json.dumps(row, ensure_ascii=False, separators=(",", ":")))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--extra-csv", action="append", type=Path, default=[])
    parser.add_argument("--out", type=Path, default=DATA)
    args = parser.parse_args()
    build(args.extra_csv, args.out)
