# ساخت کلید امضای انتشار ST USB Boot

> کلید خصوصی را هرگز در مخزن GitHub، پیام‌رسان یا چت قرار ندهید. کلید و رمزها را در محل امن و آفلاین نگه دارید.

## 1) ساخت keystore روی Linux Mint

در ترمینال:

```bash
mkdir -p ~/ST-USB-Boot-Release
chmod 700 ~/ST-USB-Boot-Release

keytool -genkeypair -v \
  -keystore ~/ST-USB-Boot-Release/st-usb-boot.jks \
  -storetype PKCS12 \
  -alias stusbboot \
  -keyalg RSA -keysize 2048 -validity 10000

chmod 600 ~/ST-USB-Boot-Release/st-usb-boot.jks
```

رمز keystore و رمز کلید را خودتان انتخاب و در password manager یا محل امن آفلاین نگه دارید. برای سادگی می‌توانید هر دو را یکسان انتخاب کنید.

## 2) ساخت مقدار Base64

```bash
base64 -w0 ~/ST-USB-Boot-Release/st-usb-boot.jks
```

خروجی طولانی ترمینال را کپی کنید؛ آن را در چت یا فایل عمومی قرار ندهید.

## 3) افزودن GitHub Actions Secrets

در مخزن GitHub به مسیر Settings → Secrets and variables → Actions → New repository secret بروید و این چهار Secret را بسازید:

- `USB_KEYSTORE_BASE64`: خروجی دستور Base64
- `USB_KEYSTORE_PASSWORD`: رمز keystore
- `USB_KEY_ALIAS`: مقدار `stusbboot`
- `USB_KEY_PASSWORD`: رمز کلید

بعد از افزودن هر چهار Secret، در تب Actions گزینه Build Android APK را با Run workflow اجرا کنید. در صورت موفقیت، Artifact با نام `ST-USB-Boot-signed` شامل فایل `ST-USB-Boot-1.0.1.apk` خواهد بود. اگر فقط Artifact نسخه unsigned ساخته شد، یعنی Secretها هنوز تنظیم نشده یا کلید امضا شکست خورده است.

## 4) کنترل امضا

پس از دانلود APK امضاشده:

```bash
apksigner verify --verbose --print-certs ST-USB-Boot-1.0.1.apk
```

اثر انگشت گواهی را در جای امن نگه دارید و با هر نسخه بعدی مقایسه کنید. برای به‌روزرسانی همین برنامه باید همان keystore و alias استفاده شود.

## هشدار

از keystore یک نسخه پشتیبان رمزگذاری‌شده روی یک حافظه جداگانه نگه دارید. اگر کلید گم شود یا رمزها فراموش شوند، انتشار به‌روزرسانی با همان شناسه بسته و امضای قبلی ممکن است غیرممکن شود.


## Release 1.0.1

After the signing workflow completes successfully, download the `ST-USB-Boot-signed` artifact. Do not distribute the unsigned APK or the debug APK as the production release.
