# Third-party assets

## Nagayama Kai font

The app bundles `nagayama_kai08.otf` (Nagayama Kai, by Norio Nagayama) for the **Classical handwritten** notation setting. The font was supplied in `media/` for this integration.

The creator's distribution page describes the font as free for non-commercial use and asks users to contact the creator for commercial use: [Nagayama Sensei font](https://www.bokushin.org/en/nagayama-sensei-font/). This app's distribution is confirmed as non-commercial. Obtain permission from the creator before any commercial distribution.

## Bundled printed-score OCR

The app bundles the `jpn_vert` Tesseract traineddata model from the [`tessdata_fast` 4.1.0 release](https://github.com/tesseract-ocr/tessdata_fast/tree/4.1.0), licensed under Apache License 2.0. Its SHA-256 is `bf1e2640954691797e2dc14f38533e601b59ee37958698ae0f0b81dc6f09c71b`.

The Android recognizer uses [Tesseract4Android 4.9.0](https://github.com/adaptech-cz/Tesseract4Android), licensed under Apache License 2.0; its bundled Tesseract 5.5.1 is Apache License 2.0 and Leptonica 1.85.0 is BSD-2-Clause. Desktop uses [JavaCPP Presets for Tesseract 5.5.0](https://github.com/bytedeco/javacpp-presets), licensed under Apache License 2.0, with the bundled Tesseract and Leptonica native libraries carrying their respective Apache 2.0 and BSD-2-Clause licenses. The app currently uses this backend narrowly for printed vertical Kinko-kana text; it does not claim Western staff or broad edition recognition.
