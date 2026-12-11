# AppPulse Cloud Web Sync Portal (Vercel + PWA)

এই `web-portal` ফোল্ডারটি সরাসরি **Vercel**-এ হোস্ট করা এবং **PWABuilder** (`https://www.pwabuilder.com/`) দিয়ে PWA বা অ্যাপ প্যাকেজ তৈরি করার জন্য সম্পূর্ণ প্রস্তুত।

## ১. Vercel-এ ডিপ্লয় করার নিয়ম
1. প্রজেক্টটি **GitHub**-এ পুশ করুন।
2. **vercel.com**-এ গিয়ে আপনার প্রজেক্টের **Settings → General → Root Directory** অপশনে `web-portal` সেট করুন (কোনো Build Command লাগবে না)।
3. ডিপ্লয় সম্পন্ন হলে আপনার সাইট (`https://megacloud-sync-sdk.vercel.app/`) লাইভ হবে।

## ২. Firebase Web App ও ডোমেইন সংযোগ
1. [Firebase Console](https://console.firebase.google.com/)-এ `gen-lang-client-0558514707` প্রজেক্ট ওপেন করুন।
2. **Authentication → Settings → Authorized domains**-এ গিয়ে `megacloud-sync-sdk.vercel.app` যোগ করুন।
3. **Project Settings → Your Apps → Add App (Web `</>`)** থেকে পাওয়া `firebaseConfig`-এর `apiKey` ও `appId` ওয়েবসাইটের **Firebase Config** বাটনে ক্লিক করে পেস্ট করুন।

## ৩. PWABuilder দিয়ে প্যাকেজ তৈরি
1. সাইটটি Vercel-এ লাইভ হওয়ার পর [pwabuilder.com](https://www.pwabuilder.com/)-এ যান।
2. `https://megacloud-sync-sdk.vercel.app/` লিখে **Start** দিন—`manifest.json`, `sw.js` এবং PNG আইকন স্বয়ংক্রিয়ভাবে ভেরিফাই হয়ে যাবে।
