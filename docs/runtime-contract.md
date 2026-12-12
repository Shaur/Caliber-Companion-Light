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

Проверенный KOSync contract:

- во всех запросах передаются Basic Auth и `Accept: application/vnd.koreader.v1+json`; PUT использует `Content-Type: application/json`;
- `GET /kosync/users/auth`; успешный ответ содержит `authorized:"OK"`;
- `GET /kosync/syncs/progress/<document>?position_kinds=locator,percentage`;
- отсутствующий document на pinned CWNG возвращает HTTP 200 с `{}`;
- `PUT /kosync/syncs/progress` с `document`, one-based `progress`, `percentage`, `device`, `device_id`, `timestamp`;
- успешная запись должна вернуть `accepted:true`; `accepted:false` обрабатывается как конфликт: повторный GET возвращает surviving position, она сохраняется в Room и снимает `pendingSync`;
- используется shared KOSync с `device_id` в body, без переключения устройства в private per-device journal;
- document ID — KOReader `util.partialMD5()` с 12 экспоненциальными 1 KiB samples;
- локальная позиция сохраняется в Room до попытки сетевой записи, retry выполняет WorkManager.

Следующий contract slice: EPUB formats/download и reader.

При обновлении pinned CWNG image contract tests и runtime-проверки должны быть повторены.
