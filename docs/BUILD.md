# دليل البناء

## على GitHub Actions (الطريقة الأساسية)
1. أنشئ مستودعاً خاصاً على GitHub وارفع محتوى هذا المجلد كما هو.
2. ادخل تبويب **Actions** ← سيعمل workflow باسم *ZERO Browser CI* تلقائياً عند أول push (أو شغّله يدوياً Run workflow).
3. بعد النجاح: افتح التشغيل ← **Artifacts** ← `ZERO-Browser-N` ويحتوي:
   - `ZERO-Browser-<الإصدار>.apk` (النسخة النهائية)
   - `ZERO-Browser-debug.apk` للتجربة
   - `SHA256SUMS.txt`
4. لإصدار رسمي: أنشئ وسماً `git tag v1.0.0 && git push --tags` وسيُنشر Release بالملفات.

## التوقيع (مهم للتوزيع على GitHub)
أندرويد يرفض تحديث تطبيق إذا تغيّر مفتاح التوقيع، لذلك **أنشئ مفتاحاً واحداً الآن واستخدمه في كل الإصدارات**:
```
keytool -genkeypair -v -keystore zero.jks -alias zero -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 zero.jks   # انسخ الناتج
```
في GitHub: Settings ← Secrets and variables ← Actions وأضف:
`ZERO_KEYSTORE_BASE64` ، `ZERO_KEYSTORE_PASSWORD` ، `ZERO_KEY_ALIAS` ، `ZERO_KEY_PASSWORD`.
احتفظ بنسخة من `zero.jks` وكلمة مروره خارج GitHub. بدون الأسرار يُوقَّع الـ APK بمفتاح debug (مناسب للتجربة فقط، ولن يُحدَّث فوقه لاحقاً بمفتاحك الحقيقي).

## نشر إصدار على GitHub
```
git tag v1.0.0
git push origin v1.0.0
```
سيبني الـ workflow ويُنشئ **Release** فيه `ZERO-Browser-v1.0.0.apk` و `SHA256SUMS.txt`. المستخدم ينزّل الـ APK من صفحة Releases ويفعّل «التثبيت من مصدر غير معروف» للمتصفح/الملفات التي نزّل منها.
ملاحظة: لا حاجة لملف AAB لأنك لا تنشر على Google Play.

## محلياً
JDK 17 + Android SDK 34 ثم: `gradle :app:assembleDebug` (أو `gradle wrapper` مرة واحدة لتوليد gradlew).

## الإصدارات المثبّتة
Gradle 8.7 · AGP 8.5.2 · Kotlin 1.9.24 · Compose BOM 2024.06.00 · Room 2.6.1 · WorkManager 2.9.0 · OkHttp 4.12.0 · androidx.webkit 1.12.1 · minSdk 26 · targetSdk 34.
