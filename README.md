# Vohid Send

Android va Windows o'rtasida fayl, rasm, video, papka va matnni bitta Wi-Fi orqali yuborish.

## Yig'ish
1. Kodni GitHub'dagi yangi repoga yuklang.
2. **Actions** bo'limida "Build" tugashini kuting.
3. `VohidSend-Android` (APK) va `VohidSend-Windows` (MSI) fayllarini yuklab oling.

## Ishlatish
1. Kompyuterda dasturni oching. Windows firewall so'rasa, **xususiy tarmoqqa** ruxsat bering.
2. Telefonda "QR kod bilan ulash"ni bosib, kompyuterdagi kodni skanerlang.
3. Yuboring. Fayllar `Downloads/VohidSend` papkasiga tushadi.

## Brauzer rejimi (kompyuterga o'rnatmasdan)
1. Telefonda "Brauzer rejimini yoqish"ni bosing.
2. Kompyuter brauzerida ko'rsatilgan `https://...` manzilni oching.
3. Sertifikat ogohlantirishida SHA-256 izini telefondagi bilan solishtiring.
4. Kodni kiriting va telefonda ruxsat bering.

Himoya: HTTPS, bir martalik kod, 5 urinishdan keyin bloklash, telefonda tasdiqlash, bitta kompyuter, 10 daqiqadan keyin o'chish.

## 1-bosqich cheklovlari
- Qabul qilish uchun ikkala dastur ham ochiq turishi kerak.
- Bir vaqtda bitta juftlik.
- Internet va Bluetooth hali yo'q.

## Xavfsizlik
Ma'lumot AES-256-GCM bilan shifrlanadi, kalit faqat QR kod orqali beriladi. QR kodni begonaga ko'rsatmang.
