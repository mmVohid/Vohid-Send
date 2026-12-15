# Vohid Send

Android telefon va kompyuter o'rtasida fayl, rasm, video, papka va matn yuborish.
Kompyuterga hech narsa o'rnatilmaydi: brauzer yetarli. Internet kerak emas.

*Send files, folders and text between an Android phone and a computer over your local network.
Nothing to install on the computer: a browser is enough.*

![Kompyuter brauzeridagi sahifa](docs/kompyuter.png)

## Ishlatish
1. Telefon va kompyuterni bitta Wi-Fi'ga ulang (telefon yoki kompyuter hotspot'i ham bo'ladi).
2. Telefonda **Yoqish**ni bosing.
3. Kompyuter brauzerida ko'rsatilgan `https://...` manzilni oching. Kamerali qurilmada **QR kod** ham bor.
4. Brauzer ogohlantirsa, **Qo'shimcha → O'tish**. Sertifikat izini telefondagi bilan solishtirish mumkin.
5. 6 xonali kodni kiriting, ikkala ekrandagi son bir xilligini tekshirib, telefonda ruxsat bering.

## Imkoniyatlar
- Ikki tomonga yuborish, foiz, tezlik va qolgan vaqt (bildirishnomada ham)
- Kompyuterdan telefonga yuklash uzilsa, o'sha joydan davom etadi (telefondan yuklab olish boshidan boshlanadi); telefonda **Bekor qilish**
- Sahifa yangilansa (F5) ulanish saqlanadi
- Boshqa ilovadan **Ulashish** bosilsa, rejim o'zi yonadi
- Yuborilgan va kelgan fayllar tarixi
- Tezkor tugma (yuqori panel), bildirishnoma va titrash
- O'zbek va ingliz tili, yorug' va qorong'i rejim

## Himoya
- HTTPS, faqat lokal tarmoq (mobil internet va VPN orqali ulanib bo'lmaydi)
- Kod har 45 soniyada almashadi; xato urinishlar bloklanadi
- Telefonda tasdiqlash; bir vaqtda faqat bitta kompyuter
- Ishonchli kompyuter shu manzilda 7 kun eslab qolinadi (kod baribir so'raladi; ulanganda telefon xabar beradi)
- Ishlatilmasa, o'zi o'chadi. Port Sozlamalardan o'zgartiriladi (standart 1428)

### Muhim: umumiy Wi-Fi
Ikkala ekrandagi 2 xonali son so'rov sizniki ekanini bildiradi, lekin tarmoqda o'rtaga suqilgan hujumchini aniqlamaydi.
Notanish tarmoqda brauzerdagi sertifikatning SHA-256 izini telefondagi 8 juftlik bilan solishtiring.

## Yig'ish
**Actions → Build** tugagach, `VohidSend-Android` faylini yuklab oling.

Doimiy imzo uchun repo **Settings → Secrets and variables → Actions** bo'limida
`SIGNING_KEYSTORE_BASE64` va `SIGNING_PASSWORD` qo'shing (PKCS12, alias `vohid`).

## Sinovlar
Har bir o'zgarishda GitHub Actions'ning `test` ishi `test/` papkasidagi sinovlarni bajaradi.
