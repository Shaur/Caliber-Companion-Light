# Caliber Companion Light 1.5.3

A home-screen widget for the book you are reading.

## Added

- **Book widget (1×1).** Shows a downloaded book's cover — scaled to the full height, rounded corners, transparent around it so the wallpaper shows — with an optional title strip. Tapping it opens the book: an EPUB goes straight to the reader, a PDF opens in the app. When adding the widget, a picker lists the account's downloaded books with their covers; the cover is loaded through the app's image cache, so it still shows offline, and a generated book icon stands in when a book has no cover.

## Notes

- The widget opens the book file it was configured with; if the file is gone (another account, deleted download) it opens the app instead.
- No data migration; existing settings and positions are kept.

**Full changelog**: https://github.com/Shaur/Caliber-Companion-Light/compare/v1.5.2...v1.5.3
