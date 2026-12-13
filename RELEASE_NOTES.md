# Caliber Companion Light 1.0.2

## Mark as read

- Book details now include a "Mark as read" button. It sets the CWNG reading status to `finished` through `POST /api/v1/books/{id}/read-status` (session + CSRF), reloads the book from the server, shows a confirmation, and hides itself for books that are already finished.
- The button is disabled while downloads, deletions, or the status update itself are in progress.

## Release signing

- Releases are now signed with a stable release key configured through the `RELEASE_KEYSTORE_*` repository secrets. Releases from this version on update each other without uninstalling; installs of earlier builds still need a one-time uninstall because they were signed with different keys.

**Full changelog**: https://github.com/Shaur/Caliber-Companion-Light/compare/v1.0.1...v1.0.2
