# Caliber Companion Light 1.5.2

EPUB positions survive folds and move between devices more precisely.

## Fixed

- **Reading position jumping between devices.** EPUB sync now stores the exact Readium Locator in the KOSync progress string (`{"ccl":1,"pct":34.5,"loc":…}`), so another Caliber Companion Light device reopens the book at the same place instead of the nearest position by percentage. The percentage field is still sent, so older versions and other clients keep working, and a bare percentage from them is still accepted.
- **Reading position jumping when folding or unfolding in scrolled mode.** The navigator is no longer rebuilt when the window changes size in scrolled mode; the text stays where it was. Paginated mode is unchanged, as its pages depend on the column count.

## Notes

- Readium locators carry the chapter and the position within it, not a character-level reference; the match between devices is to a fraction of the chapter when fonts or screen sizes differ.
- No data migration; existing settings and positions are kept.

**Full changelog**: https://github.com/Shaur/Caliber-Companion-Light/compare/v1.5.1...v1.5.2
