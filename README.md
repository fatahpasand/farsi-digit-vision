<div align="center">
  <img src="docs/logo.png" alt="Persian Digit AI Logo" width="140" />

  # تشخیص اعداد دست‌نویس سه‌رقمی فارسی
  **اپلیکیشن اندروید (Kotlin + Jetpack Compose) با انیمیشن زنده‌ی مسیر شبکه عصبی CNN روی دستگاه**

  [![Download Latest APK](https://img.shields.io/badge/Download-Latest%20APK-34D399?style=for-the-badge&logo=android&logoColor=white)](https://github.com/fatahpasand/farsi-digit-vision/releases)
</div>

---

این پروژه برای تمرین **تشخیص اعداد دست‌نویس سه‌رقمی** طراحی شده و به‌صورت یک اپلیکیشن کاملاً فارسی (RTL) اندروید پیاده‌سازی شده است. کاربر عدد سه‌رقمی خود را مستقیماً روی بوم لمسی می‌کشد و برنامه تمام مراحل **پیش‌پردازش تصویر**، **جداسازی ارقام** و **عبور سیگنال از لایه‌های شبکه عصبی CNN** را به‌صورت **انیمیشن زنده و واقعی** (مبتنی بر خروجی لایه‌های میانی مدل TFLite) نمایش می‌دهد.

---

## دانلود و نصب نسخه اندروید (APK)
فایل نصبی آماده در بخش **GitHub Releases** منتشر می‌شود:
1. وارد صفحه [Releases](https://github.com/fatahpasand/farsi-digit-vision/releases) شوید.
2. فایل **`persian-digit-ai.apk`** را مستقیماً روی گوشی اندروید دانلود و نصب کنید.

*(هر بار که تغییری روی شاخه `main` پوش شود، ورک‌فلو [build-apk.yml](.github/workflows/build-apk.yml) در GitHub Actions به‌صورت خودکار APK جدید را می‌سازد و در Releases و Artifacts قرار می‌دهد.)*

---

## پوشش کامل موارد تمرین
1. **رابط گرافیکی کامل (GUI) و کاملاً فارسی:**
   - بوم نقاشی لمسی برای نوشتن مستقیم عدد سه‌رقمی از چپ به راست، همراه با دکمه‌های **بازگشت خط** و **پاک کردن بوم**.
   - کنترل‌های پخش انیمیشن: **پخش / توقف**، **مرحله قبل / بعد**، **پخش مجدد** و **حالت فوری**.
2. **پیش‌پردازش تصویر روی دستگاه (`ImagePreprocessor.kt`):**
   - تبدیل به خاکستری و نرمال‌سازی قطبیت تصویر
   - فیلتر گوسی `3×3` برای حذف نویز و هموارسازی لبه‌ها
   - آستانه‌گذاری خودکار **اوتسو (Otsu Thresholding)**
   - عملیات مورفولوژی بستن (**Morphological Closing**) برای اتصال شکستگی خطوط
3. **جداسازی سه رقم (`Segmentation`):**
   - یافتن مؤلفه‌های همبند (BFS Connected Components) و مرتب‌سازی از چپ به راست
   - تفکیک ارقام چسبیده با پروفیل تصویر عمودی (Vertical Projection)
   - نرمال‌سازی هر رقم با حفظ نسبت ابعاد و مرکزدهی در قاب `28×28`
4. **مدل یادگیری عمیق + Data Augmentation (`ml/train_hoda.py`):**
   - آموزش شبکه **CNN** روی ۶۰٬۰۰۰ نمونه از دیتاست **هدی (Hoda)** (۵۰٬۰۰۰ آموزش / ۵٬۰۰۰ اعتبارسنجی / ۵٬۰۰۰ آزمون)
   - اعمال **Data Augmentation** حین آموزش: چرخش تصادفی (±۱۵ درجه)، جابه‌جایی (±۱۰٪) و بزرگ‌نمایی (±۱۲٪)
   - **دقت مدل:** **۹۹.۳۸٪** روی داده‌های آزمون Keras (و **۹۹.۶۰٪** تاییدشده روی ۵۰۰ نمونه با مفسر TFLite)
   - خروجی چندلایه (`persian_digit_cnn.tflite` با حجم حدود ۳۷۵ کیلوبایت) برای استخراج نقشه‌های ویژگی واقعی روی گوشی
5. **انیمیشن ۴ مرحله‌ای مسیر تشخیص:**
   - **مرحله ۱ (پیش‌پردازش):** اسکنر متحرک از تصویر ورودی ← فیلتر گوسی ← باینری اوتسو
   - **مرحله ۲ (جداسازی):** کادرهای نئونی دور هر رقم و استخراج ۳ تصویر نرمال‌شده‌ی `28×28`
   - **مرحله ۳ (شبکه عصبی):** عبور پالس سیگنال از لایه‌های `Conv1 (14×14)`، `Conv2 (7×7)`، نورون‌های لایه پنهان `Dense 32` و نمودار احتمال ارقام `۰` تا `۹`
   - **مرحله ۴ (نتیجه نهایی):** نمایش عدد سه‌رقمی ترکیب‌شده همراه با درصد اطمینان هر رقم

---

## نمودار آموزش مدل روی دیتاست هدی
<div align="center">
  <img src="ml/training_history.png" alt="Hoda CNN Training History" width="760" />
</div>

---

## آموزش مجدد مدل (اختیاری)
مدل آموزش‌دیده هم‌اکنون در `android/app/src/main/assets/persian_digit_cnn.tflite` قرار دارد. در صورت نیاز به آموزش مجدد:

```bash
python -m venv .venv
# Windows: .venv\Scripts\activate
pip install -r ml/requirements.txt
python ml/train_hoda.py
```

---

## ساختار پروژه
- `ml/train_hoda.py` — دانلود دیتاست هدی، پیش‌پردازش، Data Augmentation، آموزش CNN و خروجی TFLite چندلایه
- `android/app/src/main/java/ir/cvh/persiandigit/MainActivity.kt` — صفحه اصلی، بوم نقاشی و هماهنگی استنتاج روی دستگاه
- `android/app/src/main/java/ir/cvh/persiandigit/ml/ImagePreprocessor.kt` — پردازش تصویر و جداسازی سه رقم به زبان کاتلین
- `android/app/src/main/java/ir/cvh/persiandigit/ml/PersianDigitClassifier.kt` — اجرای مدل TFLite و استخراج نقشه‌های ویژگی لایه‌های میانی
- `android/app/src/main/java/ir/cvh/persiandigit/ui/PipelineAnimationView.kt` — نمایش انیمیشن ۴ مرحله‌ای شبکه عصبی
- `.github/workflows/build-apk.yml` — ساخت خودکار APK و انتشار در GitHub Releases
