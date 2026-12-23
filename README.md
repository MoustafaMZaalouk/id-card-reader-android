# Card Reader — Egyptian national ID (Android)

An Android app that reads an Egyptian national ID card on the phone itself: the
14-digit number is parsed exactly, and the printed fields are read by an on-device
Arabic OCR engine and presented as editable fields you check before using.

No server, no account, and **no internet permission in the manifest at all** — the
app cannot send anything anywhere, by construction.

Arabic is the default language; English follows the device language.

---

## Read this first: what is reliable and what is not

| Layer | How it works | Status |
| --- | --- | --- |
| The 14-digit number | Parsed arithmetically: century, birth date, governorate, sex, check digit | **Exact.** No OCR involved. |
| Name, address, job, marital status, religion, spouse, issuing office | Tesseract 4 + Arabic LSTM model, on device | **Unreliable.** Suggestions, flagged for review. |

Every OCR-derived field carries a visible state:

- **yellow field, yellow "راجعها" chip** — the app is not confident: the value is
  short, or it contains Latin letters or digits where Arabic text belongs, or the
  same label appeared twice with different values.
- **grey "مقروءة" chip** — nothing suspicious in the content, but it is still OCR
  output, not a fact.

The yellow state is deliberately loud: it is a background tint plus a coloured
border on the field itself, not a small icon.

### What was measured, and what was not

**Measured (runs on every push, in CI):**
- the number parser: 12 unit tests — valid structure, Arabic-Indic digits,
  century handling, sex digit, impossible dates, future dates, unknown
  governorate codes, check-digit mismatch as a warning, candidate search.
- the field extractor: 7 unit tests — label-then-value and value-then-label
  (right-to-left) line orders, value on the next line, a near-miss label that must
  not create a field, short values rejected, Latin text inside an Arabic name
  flagged for review.

**Not measured: how accurately the OCR reads a real card.** There is no Android
device or emulator in the environment this was built in, so the APK has been
compiled and unit-tested but never run. I will not quote an accuracy number I did
not produce. The app is built so that a wrong read is visible and editable rather
than silent — that is the honest guarantee it can make.

The web version of this idea (same parser, same field logic, Tesseract in the
browser) was measured on 8 synthetic card images: the 14-digit number came out of
OCR 0/8 times, the name 4/8, the address 0/8. Tesseract 4 on Android uses the same
engine family, so expect the same order of result: the number is something you
type or correct, and the printed fields come with a review step. See
[MoustafaMZaalouk/egyptian-id-card-reader](https://github.com/MoustafaMZaalouk/egyptian-id-card-reader)
for that benchmark.

### Why Tesseract and not ML Kit

Google ML Kit's Text Recognition v2 supports Latin, Chinese, Devanagari, Japanese
and Korean scripts — **there is no Arabic model**, and no Arabic artifact exists on
Google's Maven. ([docs](https://developers.google.com/ml-kit/vision/text-recognition/v2))
So the app uses Tesseract 4 through
[Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android) (Apache-2.0)
with the `ara` LSTM model (~1.4 MB) bundled in the APK. The OCR engine sits behind
`OcrEngine`, so it can be replaced without touching the UI or the parser.

---

## What the app does

1. **Number.** Type or paste the 14 digits, or let a scan fill it when a
   structurally valid candidate is found. The panel below shows date of birth, age,
   sex, governorate, serial and check digit, and names the exact problem when the
   number does not validate.
2. **Front scan.** Camera or gallery. Name, address, place of birth, sex, religion,
   marital status, job.
3. **Back scan.** A separate scan with its own field set and its own layout
   handling: job/employer, marital status, religion, spouse name, issuing office,
   issue date, expiry.
4. **Review.** Every field is editable. Editing a field clears its yellow state,
   because you have looked at it.
5. **Raw text** for each side, collapsed, so nothing the engine read is hidden.
6. **Export.** Share the result as JSON (number, parsed fields, front fields, back
   fields).

## Install

Download the APK from the [Releases](../../releases) page (or from the latest
Actions run's artifact), copy it to the phone, open it, and allow installing from
this source when Android asks. It is a debug build, signed with the debug key —
fine for personal use, not for distribution on Play.

Requires Android 7.0 (API 24) or newer. The debug APK is about 45 MB because a
debug build carries all four CPU architectures and no code shrinking; a release
build with R8 would be a fraction of that.

## Build it yourself

```bash
git clone https://github.com/MoustafaMZaalouk/id-card-reader-android.git
cd id-card-reader-android
gradle assembleDebug        # or open in Android Studio
```

CI (`.github/workflows/android.yml`) runs the unit tests, builds the debug APK on
every push, uploads it as an artifact, and attaches it to a release when a `v*` tag
is pushed.

## Structure

```
app/src/main/java/com/moustafazaalouk/idreader/
  IdNumber.kt       the 14-digit parser (pure Kotlin, unit-tested)
  FieldExtractor.kt label matching, value/before-after splitting, review flags
  OcrEngine.kt      Tesseract 4 wrapper; model copied from assets on first use
  Preprocess.kt     grayscale, contrast, downscale before OCR
  App.kt            Compose UI: number panel, front card, back card, raw text
  Theme.kt          colour scheme and type scale
app/src/main/assets/tessdata/ara.traineddata
```

## Known limits

- **No authenticity check.** A printed or edited fake reads like a real card.
- **The back-side field set is a template.** It covers the fields the brief asked
  for; the exact printed layout of the back of the card was not verified against a
  real card, so a field that is not found is simply absent rather than guessed.
- **Arabic OCR is weak on small printed text**, as the benchmark above shows.
- **No batch mode**, no PDF, no database. One card at a time, export as JSON.
- **The app has never been run on a device.** It compiles and its tests pass; the
  first real run is on your phone.

## Privacy

- No `INTERNET` permission: the app cannot make a network request.
- The photo is processed in memory and the temp capture file is deleted with the
  app's cache. Nothing is written to shared storage.
- No analytics, no crash reporting, no third-party SDK beyond Tesseract.

## Licence and credits

MIT (see `LICENSE`). Dependencies: Tesseract4Android (Apache-2.0), the `ara`
traineddata from [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast)
(Apache-2.0), AndroidX and Compose (Apache-2.0).

Governorate table and the check-digit scheme follow the same public sources as the
web version: the table from
[baselprof2020/egyptian-national-id](https://github.com/baselprof2020/egyptian-national-id)
(MIT), and the community mod-11 check-digit scheme, which is **unofficial** and
therefore only ever reported as a warning. It disagrees with numbers in
circulation (for example `30101010123458`), which is why it must never reject a
number on its own.

## بالعربي

تطبيق أندرويد بيقرا البطاقة على الموبايل نفسه، من غير إنترنت خالص (التطبيق أصلاً
مفيهوش صلاحية إنترنت).

- **الرقم القومي** بيتفك بالحساب: تاريخ الميلاد، السن، النوع، المحافظة، وخانة
  التحقق. النتيجة دقيقة لو الرقم مكتوب صح.
- **الاسم والعنوان والمهنة والحالة الاجتماعية والديانة** بيتقروا بالـOCR، والقراءة
  ضعيفة على النصوص الصغيرة. أي خانة مش متأكد منها بتظهر **باللون الأصفر** ومكتوب
  جنبها «راجعها»، وتقدر تعدّلها على طول.
- **الوش والضهر** كل واحد ليه قراءة لوحده وحقوله الخاصة.
- مفيش أي صورة أو بيانات بتطلع من الموبايل.
- التطبيق **ما اتشغّلش على جهاز** لسه: اتبنى واختباراته نجحت، وأول تشغيل حقيقي
  هيبقى عندك.
