# ZERO Browser — A ZERO DEV PRODUCT

متصفح أندرويد (Kotlin + Jetpack Compose + Android System WebView/Chromium) بتصميم Liquid Glass، يدعم العربية (RTL) والإنجليزية.

## الميزات في الإصدار 1.0
| الوحدة | الحالة |
|---|---|
| تصفح، تبويبات (عادية/خاصة)، استعادة الجلسة، ذاكرة متوازنة | متاح |
| 9 محركات بحث + محرك مخصص + اقتراحات + بحث صور/فيديو/أخبار + بحث صوتي + QR | متاح |
| ZERO AdBlock (3 مستويات، قوائم قابلة للتحديث، قواعد مخصصة، استثناء مواقع، سجل) | متاح ضمن حدود WebView |
| ZERO Security (فحص روابط محلي، قوائم URLhaus، Safe Browsing، شهادات SSL، تحذير APK، سجل تهديدات) | متاح |
| ZERO Privacy (GPC/DNT، حظر كوكيز، مسح تلقائي، حذف بيانات موقع، أذونات المواقع، تبويب خاص + FLAG_SECURE) | متاح |
| ZERO Downloads (إيقاف/استكمال، إعادة محاولة، تنظيم حسب النوع، اختيار المجلد، إشعارات، خدمة أمامية) | متاح |
| ZERO Passwords (AES-GCM + Keystore، بصمة، مولّد، ملء تلقائي، ضعيفة/مكررة، CSV) | متاح |
| ZERO Sync | جزئي نسخ احتياطي مشفّر يدوي (لا خوادم سحابية) |
| ZERO Offline (MHTML) + قارئ + PDF (طباعة/عرض) + ترجمة | متاح |
| ZERO Extensions (سكربتات WebView + SDK بسيط) | متاح ليست إضافات Chrome |
| ZERO AI (يتطلب مفتاح API وموافقة) | متاح اختياري |
| Notes / Vault / QR / Cast (إعدادات النظام) / Desktop mode / Dashboard | متاح |
| قائمة كبيرة بملء الشاشة (تبويبات/صفحة/مكتبة/أدوات) + أيقونات محلية مضمّنة بلا أي إيموجي | متاح |
| بحث في الصفحة مع عدّاد، نسخ الرابط، فتح في تطبيق آخر، إضافة للشاشة الرئيسية، حجم الخط، وضع الصفحة الداكن، ملء الشاشة، إعادة فتح تبويب مغلق، تكرار التبويب | متاح |
| ZERO VPN | غير متاح مؤجّل حسب الوثيقة (يحتاج خوادم وVpnService) |

## البناء
انظر `docs/BUILD.md`. باختصار: ارفع المشروع إلى GitHub وسيعمل **GitHub Actions** تلقائياً وينتج APK. عند إنشاء وسم `v*` يُنشَر تلقائياً في **Releases**. التوزيع عبر GitHub فقط (بدون Google Play).

## الوثائق
`docs/ARCHITECTURE.md` · `docs/BUILD.md` · `docs/USER_GUIDE.md` · `docs/PERMISSIONS.md` · `PRIVACY_POLICY.md` · `TERMS_OF_USE.md` · `SECURITY.md` · `CHANGELOG.md`
