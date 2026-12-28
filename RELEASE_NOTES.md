# Caliber Companion Light 1.5.0

EPUB reader fixes and settings, verified on an unfolded Fold, a tablet, and a phone.

## Fixed

- **Text disappearing on rotation.** The reader is no longer recreated on rotations, folds, or dark/light switches; the navigator stays alive and re-paginates on resize. A forced recreation (for example a language change) restores the navigator from the live publication.
- **Page margins changing with the font size.** Readium centres the text in a column measured in `rem`, which grew and shrank with the font. The cap is lifted, and margins now come only from the margin presets, in pixels.
- **No second column on an unfolded Fold.** Readium honours a column preference only above a `60em` threshold and clamps the count by a wide minimum column width, so a Fold (~850 CSS px) always fell back to one column. Columns are now applied through the navigator's layout properties and work on any screen.
- **Controls flashing on page turns.** Edge taps turn pages without toggling the controls; only a tap in the centre of the page toggles them.

## Added

- Page margin presets — Narrow / Normal / Wide — with a fine-grained stepper.
- Line spacing presets — Compact / Normal / Relaxed — or the publisher's value; a custom value overrides the publisher's text styles and the setting says so.
- Font size extended to 50–300% with S / M / L / XL presets.
- Columns setting — Auto / One / Two. Auto renders two columns whenever the window is at least 700×500 dp, regardless of orientation, so an unfolded Fold reads like an open book.
- Font setting: the publisher's typography (default) or Bionic Reading, where the first half of each word is bolded. Bionic is applied to the book's resources before Readium paginates, so page turns stay consistent.

## Notes

- EPUB reading positions keep syncing by percentage; PDF reading and KOSync are unchanged.
- Existing EPUB settings are migrated; EPUB positions saved by earlier versions are kept.

**Full changelog**: https://github.com/Shaur/Caliber-Companion-Light/compare/v1.4.0...v1.5.0
