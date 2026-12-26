# Family Connect (Android, Kotlin + Jetpack Compose + WebRTC)

পরিবারের সদস্যদের মধ্যে অ্যাপ-টু-অ্যাপ যোগাযোগের অ্যাপ: মেসেজিং, অডিও/ভিডিও কল, স্ক্রিন শেয়ার, লাইভ লোকেশন।

## ফিচার
- **মেসেজিং** — Firestore-ভিত্তিক রিয়েল-টাইম চ্যাট (টেক্সট + ছবি)
- **অডিও/ভিডিও কল** — WebRTC দিয়ে পিয়ার-টু-পিয়ার, Firestore দিয়ে সিগন্যালিং
- **স্ক্রিন শেয়ার** — কলের মধ্যে থেকেই নিজের স্ক্রিন শেয়ার করা যায় (Android MediaProjection API)
- **লাইভ লোকেশন** — Realtime Database-এ অবস্থান শেয়ার, সবসময় দৃশ্যমান নোটিফিকেশনসহ
- **ইনকামিং কল ডিটেকশন** — অন্য কেউ কল করলে স্বয়ংক্রিয়ভাবে কল স্ক্রিন খোলে
- **ফ্যামিলি সার্কেল / ইনভাইট কোড** — একজন একটা সার্কেল বানিয়ে ৬-ডিজিটের কোড শেয়ার করে, বাকিরা সেই কোড দিয়ে জয়েন করলে স্বয়ংক্রিয়ভাবে সবার সাথে ১:১ চ্যাট ও একটা গ্রুপ চ্যাট তৈরি হয়ে যায় (এখন আর হার্ডকোড করা UID লাগবে না)
- **পুশ নোটিফিকেশন** — Cloud Functions (`functions/index.js`) নতুন মেসেজ ও ইনকামিং কলের জন্য FCM push পাঠায়, অ্যাপ ব্যাকগ্রাউন্ডে থাকলেও

## আর্কিটেকচার সংক্ষেপে
- **Chat**: Firestore `chats/{chatId}/messages/{messageId}`
- **Calls/Signaling**: Firestore `calls/{callId}` + উপ-কালেকশন `signals/{autoId}` (offer/answer/ICE)
- **Location**: Realtime Database `locations/{uid}` — সার্ভিস বন্ধ হলে এন্ট্রি মুছে যায়
- **Push**: FCM স্টাব দেওয়া আছে (`FamilyConnectFcmService`) — অ্যাপ ব্যাকগ্রাউন্ডে থাকলে push notification পাঠাতে একটা ছোট Cloud Function লিখতে হবে (নিচে দেখুন)

## সেটআপ

1. GitHub-এ পুশ করুন:
   ```bash
   cd family-connect-android
   git init && git add . && git commit -m "Initial Family Connect app"
   git remote add origin https://github.com/<your-username>/family-connect-android.git
   git push -u origin main
   ```
2. Firebase Console-এ প্রজেক্ট বানিয়ে চালু করুন: **Firestore**, **Realtime Database**, **Anonymous Auth**, **Cloud Messaging**।
   `google-services.json` ডাউনলোড করে `app/` ফোল্ডারে রাখুন (গিটে কমিট করবেন না)।
3. Firestore সিকিউরিটি রুলস আপলোড করুন — প্রজেক্টে `firestore.rules` ফাইলে প্রস্তুত করা আছে (ইউজার প্রোফাইল, ফ্যামিলি গ্রুপ, চ্যাট, কল — সব কভার করে):
   ```bash
   firebase deploy --only firestore:rules
   ```
3a. **Cloud Functions দিয়ে পুশ নোটিফিকেশন চালু করুন** (নতুন মেসেজ/কলের জন্য):
   ```bash
   cd functions && npm install
   firebase deploy --only functions
   ```
   এটা স্বয়ংক্রিয়ভাবে `onNewMessage` ও `onNewCall` ফাংশন ডিপ্লয় করবে যা `users/{uid}.fcmToken` থেকে টোকেন নিয়ে push পাঠাবে। অ্যাপ নিজে থেকেই সাইন-ইনের সময় টোকেন সেভ করে।
4. Google Maps API key নিয়ে `AndroidManifest.xml`-এ `com.google.android.geo.API_KEY` মেটাডেটা যোগ করুন (ম্যাপ স্ক্রিনের জন্য)।
5. **TURN সার্ভার (গুরুত্বপূর্ণ):** `WebRtcClient.kt`-তে শুধু Google-এর পাবলিক STUN সার্ভার দেওয়া আছে। মোবাইল ডেটা/কড়া NAT-এর পেছনের নেটওয়ার্কে কল কানেক্ট নাও হতে পারে। নিজের TURN সার্ভার চালাতে [coturn](https://github.com/coturn/coturn) ব্যবহার করতে পারেন (ছোট VPS-এ সহজে সেটআপ হয়), অথবা Twilio/Xirsys-এর মতো managed TURN সার্ভিস ব্যবহার করুন। সার্ভার তথ্য `WebRtcClient.iceServers`-এ যোগ করুন।
6. Android Studio দিয়ে ওপেন করে Gradle sync ও রান করুন। দুটো ডিভাইসে (বা দুটো ইমুলেটর) ইনস্টল করে টেস্ট করুন।

## এখনো যা বাকি (নিজে যোগ করতে হবে)
- **গ্রুপ কল** (এখন শুধু ১:১ অডিও/ভিডিও কল সাপোর্ট করা আছে; গ্রুপ কলের জন্য হয় মেশ-নেটওয়ার্ক — প্রতিটা অংশগ্রহণকারীর সাথে আলাদা PeerConnection — অথবা একটা SFU সার্ভার, যেমন [LiveKit](https://livekit.io) বা [mediasoup](https://mediasoup.org), লাগবে)
- মেসেজ এনক্রিপশন (এন্ড-টু-এন্ড চাইলে libsignal বা অনুরূপ লাইব্রেরি যোগ করতে হবে — এখন মেসেজ Firestore-এ transit/at-rest এনক্রিপটেড থাকে কিন্তু end-to-end নয়)
- প্রোফাইল ছবি, টাইপিং ইন্ডিকেটর, রিড-রিসিট ইত্যাদি পলিশ ফিচার
- Firebase Storage-এর জন্যও সিকিউরিটি রুলস যোগ করা উচিত (শুধু চ্যাটের সদস্যরাই সেই চ্যাটের ছবি পড়তে/লিখতে পারবে)

## আইনি/নীতিগত নোট
যেহেতু এটা দ্বিপাক্ষিক যোগাযোগের অ্যাপ (উভয় পক্ষ সক্রিয়ভাবে ব্যবহার করে), এটা কোনো গোপন নজরদারি টুল নয়। তবে Google Play-তে পাবলিশ করতে চাইলে ক্যামেরা/মাইক্রোফোন/লোকেশন পারমিশনের জন্য Play Console-এ স্পষ্ট ব্যাখ্যা দিতে হবে (Data Safety ফর্ম পূরণ করুন)।
