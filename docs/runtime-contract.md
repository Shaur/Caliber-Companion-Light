# CWNG runtime contract

Verified client contract:

- `GET /api/v1/auth/csrf`
- `POST /api/v1/auth/login` with `X-CSRFToken` and JSON `{username,password,remember}`
- `GET /api/v1/auth/me`
- `POST /api/v1/auth/logout`
- `GET /api/v1/books?page=…&per_page=…&sort=…&search=…&filter=…`
- `GET /api/v1/books/<book_id>`
- `GET formats[].download_url` for a book file
- `GET cover_url` for the cover

The catalog collection uses `items`, `page`, `per_page`, and `total`. The detail response is a book object without an envelope. Relative URLs are resolved through `HttpUrl.resolve` so that reverse-proxy paths are preserved when the server returns a relative path.

A PDF is accepted only when it has the `%PDF-` signature. An EPUB must have a ZIP header and contain a `mimetype` entry whose value is `application/epub+zip`. HTML login/error responses and invalid archives are not saved as books. Downloads are written to temporary `.part` files in the destination directory and then renamed. Local files are scoped by account, book ID, and format extension.

Verified KOSync contract:

- all requests send Basic Auth and `Accept: application/vnd.koreader.v1+json`; PUT uses `Content-Type: application/json`;
- `GET /kosync/users/auth`; a successful response contains `authorized:"OK"`;
- `GET /kosync/syncs/progress/<document>?position_kinds=locator,percentage`;
- a missing document on the pinned CWNG version returns HTTP 200 with `{}`;
- `PUT /kosync/syncs/progress` with `document`, one-based `progress`, `percentage`, `device`, `device_id`, and `timestamp`;
- a successful write must return `accepted:true`; `accepted:false` is handled as a conflict: another GET returns the surviving position, which is saved to Room and clears `pendingSync`;
- shared KOSync is used with `device_id` in the body, without switching the device to a private per-device journal;
- the document ID uses KOReader `util.partialMD5()` with 12 exponential 1 KiB samples;
- the local position is saved to Room before attempting the network write, and WorkManager performs retries.

EPUB positions are stored locally as Readium Locator JSON records in the `locator` column. Room uses `account_key + book_id + format` as its primary key; migration from schema 1 marks every existing record as PDF and preserves its page-based fields.

EPUB sync reuses the KOSync contract above: the document ID is the KOReader `partialMD5()` of the `.epub` file, the PUT carries the exact fraction in `percentage`, and the WorkManager pipeline, timestamp conflict rules, and `accepted:false` reconciliation are identical to PDF. The `progress` string carries a CCL JSON record with the exact Readium Locator — `{"ccl":1,"pct":34.5,"loc":{…}}` — stored verbatim by the server; a bare percentage (`34.5`) from an older CCL is accepted on read, and KOReader compatibility stays percentage-level because KOReader EPUB XPointers depend on its own layout engine.

Verified against the pinned CWNG image: a progress string of ~220 bytes carrying the locator is stored and returned verbatim.

Contract tests and runtime checks must be repeated after updating the pinned CWNG image.
