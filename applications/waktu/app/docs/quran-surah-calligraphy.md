# Quran surah calligraphy assets

## Decision

The app bundles calligraphic surah headings for all 114 surahs from Wikimedia
Commons. The hard gate was satisfied before bundling: every file has the same
free licence, attribution is required, and the set is complete.

## Source set

- Set: `File:Surah 1 of 114.svg` through `File:Surah 114 of 114.svg`
- Source: Wikimedia Commons, `Category:SVG surah headers`
  - https://commons.wikimedia.org/wiki/Category:SVG_surah_headers
- Per-file description example:
  - https://commons.wikimedia.org/wiki/File:Surah_1_of_114.svg
- Artist/author recorded by Commons: **RNRCTG** (`User:Rnrctg`)
- Credit recorded by Commons: own work
- Description recorded by Commons: “SVG Title of Quranic Chapter”
- Original dimensions: 512 × 396 SVG

## Licence

- Licence name: **Creative Commons Attribution-ShareAlike 4.0 International**
  (**CC BY-SA 4.0**)
- Licence URL: https://creativecommons.org/licenses/by-sa/4.0
- Full licence text: bundled at `app/src/main/assets/quran/surah/LICENSE.txt`
- Wikimedia metadata for all 114 files reported:
  - `LicenseShortName = CC BY-SA 4.0`
  - `License = cc-by-sa-4.0`
  - `LicenseUrl = https://creativecommons.org/licenses/by-sa/4.0`
  - `UsageTerms = Creative Commons Attribution-Share Alike 4.0`
  - `AttributionRequired = true`
  - `Artist = RNRCTG`
  - `Credit = Own work`

## Bundled adaptation

- Each SVG was rasterized by Wikimedia's thumbnail service at 960 px wide and
  stored as `app/src/main/assets/quran/surah/NNN.png` (960 × 742, aspect ratio
  preserved, no cropping).
- No glyph, wording or layout was edited.
- The adapted PNG set remains available under CC BY-SA 4.0. Attribution and the
  licence are shown in Settings → Data source → Quran text attribution, and the
  per-file provenance is recorded in `assets/quran/surah/manifest.json`.
- The manifest records the source description URL, source file URL, author,
  licence, licence URL, SHA-256 and bundled dimensions for each of the 114
  files.

## Options evaluated and rejected

- **QUL / Tarteel surah header SVGs**: its resource page states the licence is
  “Not yet confirmed”, and the download contains 113 files (`surah-002` through
  `surah-114`), missing Surah 1. Not complete and not clearly licensed, so not
  bundled.
- **Figma “Quran Surah Names”**: claimed 114 SVGs under CC BY 4.0, but required
  an authenticated Figma download and manual extraction, so provenance could
  not be reproduced reliably from this build environment.
- **Pinterest/blog collections**: no clear licence or complete provenance;
  rejected.
- **Typed Arabic names only**: retained as the runtime fallback if an individual
  asset cannot be decoded, but not used as the bundled complete set because the
  Wikimedia set passed the gate.

## Reproducing the check

`SurahCalligraphyManifestTest` verifies at host-test time that:

- the manifest contains 114 unique images numbered 1 through 114;
- every `NNN.png` exists, is a 960 × 742 PNG, and matches its recorded SHA-256;
- each entry carries CC BY-SA 4.0, its licence URL, an attribution-required
  flag, and a Commons description URL.
