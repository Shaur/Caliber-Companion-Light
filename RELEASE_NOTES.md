# Caliber Companion Light 1.4.0

## PDF page-turn tap zones and flicker-free paging

- Paged mode now uses edge tap zones, like comic readers: tap the right edge for the next page, the left edge for the previous one (zones flip for right-to-left books), and the center toggles the reader controls.
- Page turning is now a pager with an animated swipe instead of an instant jump.
- Rendered pages are kept in a bounded LRU bitmap cache and the neighboring pages are pre-rendered ahead of time, so turning a page shows the next page immediately instead of a spinner flash. Continuous mode shares the same cache and prefetches the page below the visible one.
- New instrumented tests cover the tap zones and page reporting; they render a generated three-page PDF and need no account.

**Full changelog**: https://github.com/Shaur/Caliber-Companion-Light/compare/v1.3.0...v1.4.0
