# Caliber Companion Light 1.5.1

EPUB reader polish on the inner and cover displays of a foldable.

## Fixed

- **A band of empty space above the text in paginated mode.** Readium pads a paginated page with 40dp of its own (20dp in landscape) on top of the camera cutout, but pads nothing in scrolled mode, so the two modes started the text at different heights. The library padding is removed; the only space above the text is now the cutout, and the reader adds the same padding in both modes — none on covers and phones, 8dp on screens from 600dp wide. The padding and the cutout area take the appearance's background, so sepia and dark fill the whole screen.
- **Two columns on a portrait tablet.** Auto renders two columns only when the window is landscape or nearly square; portrait windows keep one column. An unfolded Fold (~850×880dp) still counts as nearly square, so it reads like an open book.
- **System bars coming back on a fold.** The reader hides the bars again whenever the window regains focus, moves to another display, or changes configuration, and the top bar keeps the cover display's camera cutout clear.
- **Columns resolved from a stale screen size.** The effective column count comes from the window's actual size, so it is right in multi-window and while a fold is in motion.

## Added

- The display stays on while a book is open, PDF or EPUB, instead of following the system screen-off timeout.

## Notes

- No data or settings migration; existing EPUB settings and positions are kept.

**Full changelog**: https://github.com/Shaur/Caliber-Companion-Light/compare/v1.5.0...v1.5.1
