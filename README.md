<div align="center">

<img src="docs/images/hero-banner.jpg" alt="AppPulse Cloud Storage & Security Vault Banner" width="100%" />

# 🛡️ AppPulse — MEGA Cloud Sync SDK & Security Vault

**অত্যাধুনিক অ্যান্ড্রয়েড ক্লাউড স্টোরেজ ভল্ট, রিয়েল-টাইম মোবাইল-টু-ওয়েব ফাইল সিঙ্ক এবং Gemini AI সিকিউরিটি স্ক্যানার**

[![Android](https://img.shields.io/badge/Android-API%2024%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2%20%2B%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Firebase](https://img.shields.io/badge/Firebase-Auth%20%7C%20Firestore%20%7C%20AI-FFCA28?style=for-the-badge&logo=firebase&logoColor=black)](https://firebase.google.com)
[![Vercel PWA](https://img.shields.io/badge/Vercel%20Web%20Portal-PWA%20Ready-000000?style=for-the-badge&logo=vercel&logoColor=white)](https://megacloud-sync-sdk.vercel.app/)

[ওয়েব পোর্টাল ওপেন করুন](https://megacloud-sync-sdk.vercel.app/) • [প্রধান ফিচারসমূহ](#-অ্যাপের-প্রধান-ফিচারসমূহ) • [MEGA SDK সেটআপ](#-mega-cloud-sdk-ইনিশিয়ালাইজেশন-ও-সিকিউরিটি) • [APK ডাউনলোড](#-সরাসরি-apk-ডাউনলোড-করার-নিয়ম-download-apk)

</div>

---

## 🌟 পরিচিতি (Overview)

**AppPulse** হলো একটি সম্পূর্ণ **Jetpack Compose (Material Design 3)** ভিত্তিক অ্যান্ড্রয়েড অ্যাপ্লিকেশন এবং **Vercel PWA ওয়েব পোর্টাল** সিস্টেম। এটি আপনার ফোনের ফাইল, APK প্যাকেজ, অডিও মেমো এবং থ্রেট অডিট রিপোর্টগুলোকে **Firebase Firestore**, **Firebase Storage** এবং **MEGA Cloud SDK**-এর মাধ্যমে নিরাপদে এনক্রিপ্ট করে ক্লাউডে সিঙ্ক করে—যাতে আপনি যেকোনো কম্পিউটার বা ব্রাউজার থেকেও রিয়েল-টাইমে আপনার ফোনের ডেটা অ্যাক্সেস করতে পারেন।

---

## ✨ অ্যাপের প্রধান ফিচারসমূহ

| মডিউল | বিবরণ | প্রযুক্তি |
| :--- | :--- | :--- |
| ☁️ **MEGA Drive & SDK Setup** | ক্রেডেনশিয়াল, এন্ডপয়েন্ট ও AES-256 সিঙ্ক পলিসি কনফিগারেশন | OkHttp • DataStore Preferences |
| 🌐 **Real-Time Phone-to-Web Sync** | ফোনের ফোল্ডার ইনডেক্স করে সরাসরি Vercel ওয়েব পোর্টাল থেকে ফাইল অ্যাক্সেস | Firestore • Cloud Storage • PWA |
| 🛡️ **APK Threat & Permission Audit** | ইনস্টলকৃত অ্যাপের ঝুঁকিপূর্ণ পারমিশন ও সিকিউরিটি স্কোর বিশ্লেষণ | PackageManager • Threat Engine |
| 🤖 **Gemini AI Security Analyst** | স্ট্রিমিং AI চ্যাট, স্ট্রাকচার্ড অ্যাপ অডিট ও সিস্টেম পোস্টার রিপোর্ট | Firebase AI Logic (`Firebase.ai`) |
| 🔐 **Offline PIN Vault & Voice Memo** | ৪-ডিজিটের পিন-লকড অফলাইন ভল্ট ও ইন-অ্যাপ অডিও রেকর্ডার/প্লেয়ার | FileProvider • MediaRecorder |
| 🎨 **Cyber Dark & OLED Theme** | ডায়নামিক অ্যাকসেন্ট কালার প্যালেট ও AMOLED OLED পিওর-ব্ল্যাক মোড | Jetpack Compose Material 3 |

---

## 🌐 রিয়েল-টাইম ফোন-টু-ওয়েব সিঙ্ক ও Vercel PWA পোর্টাল

<div align="center">
<img src="docs/images/cloud-sync.jpg" alt="Real-Time Mobile to Web Cloud Sync Architecture" width="100%" />
</div>

একই Google অ্যাকাউন্ট দিয়ে মোবাইল অ্যাপ ও ওয়েবসাইটে লগইন করলে আপনার ফোনের ফাইল ও সিকিউরিটি রিপোর্ট তাৎক্ষণিকভাবে সিঙ্ক হয়ে যায়:

- **লাইভ ওয়েব ড্যাশবোর্ড:** [`https://megacloud-sync-sdk.vercel.app/`](https://megacloud-sync-sdk.vercel.app/)
- **মোবাইল থেকে সরাসরি আপলোড ও রিকোয়েস্ট:** ওয়েব পোর্টাল থেকে কোনো ফাইল **Request / Download** করলে ফোন অ্যাপ ব্যাকগ্রাউন্ডে তা Firebase Storage-এ আপলোড করে ডাউনলোড লিংক পাঠিয়ে দেয়।
- **PWABuilder রেডি:** `web-portal/` ডিরেক্টরিতে সম্পূর্ণ `manifest.json`, Service Worker (`sw.js`) এবং PWA আইকন যুক্ত আছে, যা সরাসরি ডেস্কটপ বা মোবাইল অ্যাপ হিসেবে ইনস্টল করা যায়।

---

## 🔐 MEGA Cloud SDK ইনিশিয়ালাইজেশন ও সিকিউরিটি

<div align="center">
<img src="docs/images/mega-sdk.jpg" alt="Zero-Knowledge AES-256 Cloud Encryption & SDK" width="100%" />
</div>

অ্যাপের ভেতরে থাকা **MEGA Cloud SDK Setup** স্ক্রিন থেকে আপনি সহজেই ক্লাউড সংযোগ কনফিগার করতে পারবেন:

1. **প্রোভাইডার ও ক্রেডেনশিয়াল সেটআপ:** `MEGA Cloud`, `MEGA S4 / S3` অথবা `Custom WebDAV` নির্বাচন করে ইমেইল, সেশন টোকেন, API Key এবং লাইভ এন্ডপয়েন্ট URL সেট করুন।
2. **লাইভ এন্ডপয়েন্ট হ্যান্ডশেক:** OkHttp-এর মাধ্যমে রিয়েল-টাইম TLS/Host রিচঅ্যাবিলিটি এবং ল্যাটেন্সি যাচাই (অফলাইন স্ট্যান্ডবাই সাপোর্টসহ)।
3. **সিঙ্ক ও এনক্রিপশন প্রিফারেন্স:**
   - 📶 **Sync on Wi-Fi Only:** কেবল Wi-Fi সংযোগে বড় APK বা ফাইল আপলোড।
   - 📊 **Auto-Backup Threat Reports:** প্রতিটি সিকিউরিটি অডিট রিপোর্ট স্বয়ংক্রিয়ভাবে `/Security_Audits` ফোল্ডারে ব্যাকআপ।
   - 📦 **Auto-Backup High-Risk APKs:** উচ্চ-ঝুঁকিপূর্ণ APK ফাইলগুলো `/APK_Vault`-এ সুরক্ষিত সংরক্ষণ।
   - 🔒 **Client-Side AES-256 Encryption:** আপলোডের আগে জিরো-নলেজ ক্লায়েন্ট-সাইড এনক্রিপশন।
4. **স্থায়ী সংরক্ষণ:** সকল ক্রেডেনশিয়াল ও প্রিফারেন্স **Jetpack DataStore Preferences**-এ সংরক্ষিত থাকে।

---

## 🛡️ APK থ্রেট স্ক্যানার ও Gemini AI বিশ্লেষণ

<div align="center">
<img src="docs/images/security-audit.jpg" alt="APK Threat Scanner & Gemini AI Security Analyst" width="100%" />
</div>

- **ডিভাইস অ্যাপ অডিট:** ফোনে ইনস্টল করা প্রতিটি অ্যাপের Target SDK, সিগনেচার এবং বিপজ্জনক পারমিশন (যেমন—লোকেশন, ক্যামেরা, স্টোরেজ, মাইক্রোফোন) স্ক্যান করে `0–100` থ্রেট স্কোর নির্ণয় করে।
- **Gemini AI সিকিউরিটি অ্যাসিস্ট্যান্ট:** যেকোনো সন্দেহজনক অ্যাপ সিলেক্ট করে এক ক্লিকে AI-ভিত্তিক ঝুঁকি বিশ্লেষণ, এক্সপ্লয়টেশন সারসংক্ষেপ এবং করণীয় পরামর্শ পান।

---

## 📥 সরাসরি APK ডাউনলোড করার নিয়ম (Download APK)

### পদ্ধতি ১: GitHub Releases থেকে ডাউনলোড (সরাসরি ইনস্টল)
1. গিটহাব রিপোজিটরির ডানপাশের **Releases** সেকশনে যান।
2. সর্বশেষ রিলিজ (যেমন: `v1.0.0`) নির্বাচন করুন।
3. **Assets** সেকশন থেকে `AppPulse-v1.0.apk` ফাইলটিতে ক্লিক করে সরাসরি ফোনে ডাউনলোড করুন।
4. আপনার অ্যান্ড্রয়েড ফোনে ফাইলটি ওপেন করে **Install** বাটনে চাপুন।

### পদ্ধতি ২: GitHub Actions আর্টফ্যাক্টস থেকে ডাউনলোড
1. গিটহাবের **Actions** ট্যাবে ক্লিক করুন।
2. **Build & Release Android APK** ওয়ার্কফ্লোটি সিলেক্ট করুন।
3. সর্বশেষ সফল বিল্ডে ক্লিক করুন।
4. পেজের নিচে **Artifacts** সেকশনে থাকা `AppPulse-Android-APK` জিপ ফাইলটি ডাউনলোড করে এক্সট্রাক্ট করুন।

---

## 🚀 গিটহাবে নতুন রিলিজ ও এপিকে তৈরি করার নিয়ম (Triggering a New Release)

### গিটহাব Actions দিয়ে ১-ক্লিকে রিলিজ তৈরি:
1. রিপোজিটরির **Actions** ট্যাবে যান।
2. বামপাশে **Build & Release Android APK** সিলেক্ট করুন।
3. ডানপাশে থাকা **Run workflow** বাটনে ক্লিক করুন।
4. রিলিজ ট্যাগ (যেমন: `v1.0.1`) দিয়ে **Run workflow** নিশ্চিত করুন।
5. ২-৩ মিনিটের মধ্যে স্বয়ংক্রিয়ভাবে বিল্ড হয়ে **Releases** পেজে এপিকে ফাইল যুক্ত হয়ে যাবে।

### গিট ট্যাগ দিয়ে রিলিজ তৈরি:
```bash
git tag v1.0.0
git push origin v1.0.0
```
ট্যাগ পুশ করলেই গিটহাব অ্যাকশন স্বয়ংক্রিয়ভাবে APK কম্পাইল করে রিলিজ প্রকাশ করবে।

---

## 🛠️ লোকাল ডিভাইসে বিল্ড করার নিয়ম (Local Build)

যদি নিজের কম্পিউটারে সোর্স কোড থেকে APK তৈরি করতে চান:

```bash
# রিপোজিটরি ক্লোন করুন
git clone <your-repo-url>
cd <repo-folder>

# পরিবেশ প্রস্তুত করুন
chmod +x gradlew
base64 -d debug.keystore.base64 > debug.keystore

# ডিবাগ APK তৈরি করুন
./gradlew assembleDebug
```

বিল্ড সম্পন্ন হলে এপিকে ফাইলটি পাওয়া যাবে:  
`app/build/outputs/apk/debug/app-debug.apk`

---

## 📂 প্রজেক্ট স্ট্রাকচার (Project Structure)

```text
├── app/                     # Kotlin & Jetpack Compose Android অ্যাপ
│   └── src/main/java/com/example/
│       ├── ai/              # Firebase AI Logic (Gemini Security Analyst)
│       ├── auth/            # Google Credential Manager & Firebase Auth
│       ├── data/            # Firestore Repository, Storage & DataStore
│       ├── manager/         # MegaCloudManager, ApkScanner, DeviceFileManager
│       ├── model/           # CloudAccount, CloudSyncSettings, MegaSdkInitState
│       ├── repository/      # AppPulseRepository
│       ├── ui/screens/      # Dashboard, MEGA Drive, SDK Setup, Audit, Settings
│       └── viewmodel/       # AppPulseViewModel
├── web-portal/              # Vercel হোস্টেড PWA ওয়েব ড্যাশবোর্ড
├── docs/images/             # README ব্যানার ও ফিচার শোকেস ইমেজসমূহ
├── firestore.rules          # ইউজার-আইসোলেটেড Firebase Security Rules
└── vercel.json              # Vercel ডিপ্লয়মেন্ট কনফিগারেশন
```
