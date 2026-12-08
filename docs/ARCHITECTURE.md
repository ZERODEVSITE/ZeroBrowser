# البنية التقنية
الحزمة الأساسية `com.zerodev.zerobrowser` — وحدة `app` واحدة مقسّمة حسب المسؤولية (يمكن فصلها لاحقاً إلى وحدات Gradle كما في الوثيقة):

| الحزمة | المحتوى |
|---|---|
| `core` | أدوات عامة، Crypto (Keystore)، Auth (بصمة)، Stats، SitePerms، محركات البحث |
| `data` | Room (8 جداول) + DataStore للإعدادات |
| `web` | `TabManager`/`Tab`، عملاء WebView، AdBlock، FilterLists، UrlSecurity، Downloads، Offline، Reader، AI، Extensions، Backup، Vault |
| `ui` | Liquid Glass design system (Theme/Components)، شاشة المتصفح، الشاشات الفرعية |

## قرارات مهمة
- **WebView**: UA بدون `wv` لتوافق أفضل؛ كل تبويب WebView مستقل مع `MutableContextWrapper`؛ تُحرَّر التبويبات الخلفية عند ضغط الذاكرة وتُعاد عند الاختيار.
- **AdBlock**: `shouldInterceptRequest` (نطاقات/قواعد) + حقن CSS للإخفاء التجميلي + منع `onCreateWindow` بلا لمسة مستخدم.
- **Security**: فحص محلي (heuristics + قوائم) قبل التنقل، SSL يُرفض افتراضياً مع تحذير، Safe Browsing عبر WebView.
- **Passwords/Vault**: AES-256-GCM بمفتاح Android Keystore؛ لا نص عادي على القرص.
- **Downloads**: WorkManager + OkHttp + `Range` للاستكمال + خدمة أمامية `dataSync`؛ النشر إلى MediaStore أو مجلد SAF.
- **Private tabs**: ملف WebView شخصي منفصل (Profile API) عند توفره، ويُحذف عند إغلاق آخر تبويب خاص.
- **VPN**: خارج 1.0 (يتطلب `VpnService` + خوادم WireGuard).
