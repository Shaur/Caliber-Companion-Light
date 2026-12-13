# Caliber Companion Light

Нативный Android-клиент для **Calibre-Web NextGen (CWNG)**. Каталог вдохновлён Calibre Web Companion, PDF reader адаптирован из Inkita. Kavita, OPDS и сторонние серверы не поддерживаются.

## Текущий vertical slice

- server URL, логин и пароль;
- CWNG `/api/v1` auth с CSRF и session cookies;
- автоматический повторный вход после перезапуска или истечения сессии;
- библиотека, Discover, поиск, сортировка и серверная пагинация;
- grid/list и адаптивное число колонок;
- NavigationBar на компактном экране, NavigationRail на широком;
- двухпанельный catalog/details на разложенном Fold;
- карточка книги и потоковое скачивание PDF с проверкой `%PDF-`;
- PDF reader: paged/continuous, LTR/RTL, per-page crop и оглавление;
- локальная позиция в Room и обязательная KOSync-синхронизация;
- русский и английский интерфейс, включая ошибки и accessibility-тексты;
- offline queue через WorkManager и разрешение конфликтов по timestamp;
- хранение пароля через Android Keystore (AES/GCM).

EPUB reader — следующий этап.

## Технологии

Kotlin, Jetpack Compose Material 3, Retrofit/OkHttp, kotlinx.serialization, Room, DataStore, WorkManager, Coil, coroutines. Рендеринг PDF — `android.graphics.pdf.PdfRenderer`; PDFBox-Android используется только для document outline. Один Gradle-модуль `:app`; разделение по `core`, `data`, `domain` и `feature`.

- `minSdk 28`
- `targetSdk / compileSdk 37`
- JDK 17+ (сборка проверяется на JDK 21)

## Сборка и тесты

```bash
./gradlew assembleDebug testDebugUnitTest
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.

Установка на подключенный эмулятор:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## HTTP и секреты

Приложение разрешает HTTP для локальных установок CWNG. Учётные данные не вносятся в репозиторий. Пароль шифруется ключом Android Keystore; cookie живут в памяти процесса и восстанавливаются повторным входом. При использовании HTTP трафик не шифруется транспортом.

## Экраны и Fold

Порог expanded layout — `840dp`. На широком экране слева остаётся панель каталога шириной `380dp`, справа открывается карточка. На компактном экране карточка занимает экран и закрывается системным Back. Внутри карточки при ширине от `640dp` обложка и заголовок располагаются рядом.

## Локализация

Английский язык находится в базовых `values`-ресурсах и служит fallback, русский — в `values-ru`. Язык следует системным настройкам; на Android 13+ доступен per-app выбор через `localeConfig`. Отдельного переключателя внутри приложения нет.

## PDF reader

Reader открывает уже скачанный локальный файл. Paged-режим вписывает страницу в доступную область (`ContentScale.Fit`), continuous заполняет ширину экрана. Обрезка белых полей вычисляется и кэшируется отдельно для каждой страницы; если probe не удался, используется исходная страница. Все обращения к не-thread-safe `PdfRenderer` сериализуются одной блокировкой, включая закрытие документа.

В continuous начальная прокрутка завершается до подписки на visible-page callbacks, а первый echo пропускается. До показа viewer разрешается local/remote позиция; начальный render только завершает позиционирование и не создаёт KOSync update.

## KOSync

Document ID — актуальный KOReader `util.partialMD5()`: до 12 сэмплов по 1024 байта на offsets `0, 1024, 4096, …, 1024·4^i`. PDF locator на сервере one-based, локально Room хранит zero-based page index; процент передаётся отдельно в диапазоне `0..1`.

При открытии выбирается более новая local/remote revision. Pending local выигрывает равный timestamp, а локальные timestamp монотонны для каждой книги, поэтому быстрые переходы внутри одной секунды не теряются. Изменения сначала сохраняются в Room, затем WorkManager с Connectivity constraint и exponential backoff выполняет PUT. `accepted:false` считается конфликтом, даже если HTTP status 200.

Пароль для Basic Auth читается из Keystore только на время запроса. Используется shared KOSync без private per-device journal. CWNG может отклонить cross-device update с меньшим процентом; при `accepted:false` surviving server position становится локальной. Статус в reader показывает synced/pending/unavailable; сетевая ошибка не мешает открыть локальный PDF.

## Лицензия

Apache-2.0. См. `LICENSE` и `NOTICE`.
