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
- хранение пароля через Android Keystore (AES/GCM).

KOSync и Room подключаются следующими этапами. Текущая позиция PDF живёт только в reader session и **ещё не синхронизируется**. EPUB — после PDF.

## Технологии

Kotlin, Jetpack Compose Material 3, Retrofit/OkHttp, kotlinx.serialization, DataStore, Coil, coroutines. Рендеринг PDF — `android.graphics.pdf.PdfRenderer`; PDFBox-Android используется только для document outline. Один Gradle-модуль `:app`; разделение по `core`, `data`, `domain` и `feature`.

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

## PDF reader

Reader открывает уже скачанный локальный файл. Paged-режим вписывает страницу в доступную область (`ContentScale.Fit`), continuous заполняет ширину экрана. Обрезка белых полей вычисляется и кэшируется отдельно для каждой страницы; если probe не удался, используется исходная страница. Все обращения к не-thread-safe `PdfRenderer` сериализуются одной блокировкой, включая закрытие документа.

В continuous начальная прокрутка завершается до подписки на visible-page callbacks, а первый echo пропускается. Это условие нужно сохранить при подключении KOSync: открытие книги не должно отправлять page 1 поверх сохранённой серверной позиции.

## Лицензия

Apache-2.0. См. `LICENSE` и `NOTICE`.
