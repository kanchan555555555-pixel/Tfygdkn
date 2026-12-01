# Ultra4K — 4K Video Upscaler & Restorer

Android app built with Jetpack Compose and Media3 Transformer to upscale normal or old videos to 2160p 4K UHD with single-pass GPU background denoising, color restoration, and direct Downloads/Gallery export.

## GitHub Release করার নিয়ম (How to Create a GitHub Release)

1. **AI Studio থেকে GitHub-এ Push করুন:**
   - উপরে/সাইডবারের **Settings** মেনু থেকে **Push to GitHub** ব্যবহার করে কোডটি আপনার GitHub রিপোজিটরিতে Push করুন।
   - `main` বা `master` ব্রাঞ্চে Push করলেই অটোমেটিক **GitHub Actions** চালু হয়ে APK বিল্ড করবে এবং **Releases** সেকশনে `Ultra4K v1.0.x` রিলিজ তৈরি করে দিবে।

2. **ম্যানুয়ালি নির্দিষ্ট ভার্সন রিলিজ করতে চাইলে:**
   - আপনার GitHub রিপোজিটরির **Actions** ট্যাবে যান → **Ultra4K Android CI & GitHub Release** → **Run workflow** বাটনে ক্লিক করুন (যেমন `v1.0.0`), অথবা `git tag v1.0.0 && git push origin v1.0.0` দিন।
   - **গুরুত্বপূর্ণ:** GitHub-এ রিলিজ তৈরি হতে রিপোজিটরির **Settings → Actions → General → Workflow permissions**-এ **Read and write permissions** চালু থাকতে হবে (অথবা ওয়ার্কফ্লো-এর `permissions: contents: write` কাজ করবে)।

3. **(ঐচ্ছিক) Signed Play Store Release APK/AAB এর জন্য:**
   - GitHub Repository **Settings → Secrets and variables → Actions**-এ `KEYSTORE_BASE64`, `STORE_PASSWORD`, এবং `KEY_PASSWORD` যোগ করলে রিলিজ APK ও `.aab` ফাইলও অটোমেটিক তৈরি হবে।
