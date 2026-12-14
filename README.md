# Vohid Send

Android telefon va kompyuter o'rtasida fayl, rasm, video, papka va matn yuborish.
Kompyuterga hech narsa o'rnatilmaydi: brauzer yetarli. Internet kerak emas.

## Ishlatish
1. Telefonda "Yoqish"ni bosing.
2. Kompyuter brauzerida ko'rsatilgan `https://...` manzilni oching.
3. Sertifikat ogohlantirishida SHA-256 izini telefondagi bilan solishtiring.
4. Kodni kiriting va telefonda ruxsat bering.

Himoya: HTTPS, bir martalik kod, xato urinishlarni bloklash, ikkala ekranda bir xil son bilan telefonda tasdiqlash,
faqat lokal tarmoqdagi bitta kompyuter, avtomatik o'chish. Port Sozlamalardan o'zgartiriladi (standart 1428).

## Yig'ish
**Actions → Build** tugagach, `VohidSend-Android` faylini yuklab oling.

Doimiy imzo uchun repo **Settings → Secrets and variables → Actions** bo'limida
`SIGNING_KEYSTORE_BASE64` va `SIGNING_PASSWORD` qo'shing (PKCS12, alias `vohid`).
