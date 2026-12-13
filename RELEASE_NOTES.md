# Caliber Companion Light 1.3.0

## Library read-status filters

- The Library tab gains server-side filter chips: All / Reading now / Unread / Finished (`GET /api/v1/books?filter=in_progress|unread|read`). The selection persists across app restarts.
- The Discover tab is removed. Its unique value (a random unread sample) is covered by the Unread filter; the random-roulette view remains available in the CWNG web interface, where its source (whole library / shelf / smart shelf) is configurable. Search and sorting were ignored by the server in that mode anyway.
- Navigation is now Library / Shelves / Profile.

**Full changelog**: https://github.com/Shaur/Caliber-Companion-Light/compare/v1.2.0...v1.3.0
