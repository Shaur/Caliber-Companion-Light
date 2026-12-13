# Caliber Companion Light 1.0.1

## EPUB reading progress sync (percentage-based)

- EPUB reading progress now syncs through the shared KOSync server using the same pipeline as PDF: Room first, then a WorkManager PUT with retry and backoff, and `accepted:false` conflict reconciliation through GET.
- The KOSync document ID for an EPUB is KOReader's `partialMD5()` over the `.epub` file; the `progress` field carries the percent value (for example `34.5`) and the exact fraction is sent in `percentage`.
- Cross-device conflict resolution follows the same timestamp rules as PDF, with monotonic local timestamps per book and format.
- When a remote revision wins on open, the reader restores the Readium position closest to the synced percentage; a stored local Locator is used directly when the local revision wins.
- The EPUB reader shows the sync status icon (resolving / synced / pending / unavailable) next to the progress bar.

## Notes

- KOReader compatibility is percentage-level: KOReader restores the nearest position rather than an identical text location, because its EPUB XPointer format depends on its own layout engine.
- PDF KOSync behavior is unchanged.

**Full changelog**: https://github.com/Shaur/Caliber-Companion-Light/compare/v1.0.0...v1.0.1
