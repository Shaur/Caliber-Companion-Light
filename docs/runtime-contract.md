# CWNG runtime contract

Проверяемый client contract:

- `GET /api/v1/auth/csrf`
- `POST /api/v1/auth/login` с `X-CSRFToken` и JSON `{username,password,remember}`
- `GET /api/v1/auth/me`
- `POST /api/v1/auth/logout`
- `GET /api/v1/books?page=…&per_page=…&sort=…&search=…&filter=…`
- `GET /api/v1/books/<book_id>`
- `GET formats[].download_url` для файла книги
- `GET cover_url` для обложки

Catalog collection использует `items`, `page`, `per_page`, `total`. Detail response — объект книги без envelope. Относительные URL разрешаются через `HttpUrl.resolve`, чтобы не терять reverse-proxy path там, где сервер возвращает относительный путь.

PDF принимается только при наличии сигнатуры `%PDF-`; HTML login/error response не сохраняется как книга. Загрузка идёт во временный `.part` файл в каталоге назначения, затем файл переименовывается.

Следующий contract slice:

- `GET /kosync/users/auth`
- `GET /kosync/syncs/progress/<document>?position_kinds=locator,percentage`
- `PUT /kosync/syncs/progress`
- KOReader-compatible partial MD5 и одно-based PDF page locator.

При обновлении pinned CWNG image contract tests и runtime-проверки должны быть повторены.
