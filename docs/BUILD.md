# دليل البناء

## على GitHub Actions (الطريقة الأساسية)
1. أنشئ مستودعاً خاصاً على GitHub وارفع محتوى هذا المجلد كما هو.
2. ادخل تبويب **Actions** ← سيعمل workflow باسم *ZERO Browser CI* تلقائياً عند أول push (أو شغّله يدوياً Run workflow).
3. بعد النجاح: افتح التشغيل ← **Artifacts** ← `ZERO-Browser-N` ويحتوي:
   - `ZERO-Browser-debug.apk` للتجربة
   - `ZERO-Browser-release.apk`
   - `ZERO-Browser-release.aab` للنشر
4. لإصدار رسمي: أنشئ وسماً `git tag v1.0.0 && git push --tags` وسيُنشر Release بالملفات.

## التوقيع للنشر (مهم لمتجر Google Play)
بدون Secrets يُوقَّع الـ release بمفتاح debug (للتجربة فقط ولا يُقبل في Play). لإنشاء مفتاحك:
```
keytool -genkeypair -v -keystore zero.jks -alias zero -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 zero.jks   # انسخ الناتج
```
ثم في GitHub: Settings ← Secrets and variables ← Actions وأضف:
`ZERO_KEYSTORE_BASE64` ، `ZERO_KEYSTORE_PASSWORD` ، `ZERO_KEY_ALIAS` ، `ZERO_KEY_PASSWORD`.
احتفظ بنسخة من `zero.jks` وكلمة مروره في مكان آمن: ضياعها يعني عدم القدرة على تحديث التطبيق.

## محلياً
JDK 17 + Android SDK 34 ثم: `gradle :app:assembleDebug` (أو `gradle wrapper` مرة واحدة لتوليد gradlew).

## الإصدارات المثبّتة
Gradle 8.7 · AGP 8.5.2 · Kotlin 1.9.24 · Compose BOM 2024.06.00 · Room 2.6.1 · WorkManager 2.9.0 · OkHttp 4.12.0 · androidx.webkit 1.12.1 · minSdk 26 · targetSdk 34.
