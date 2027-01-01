# Changelog / История изменений

All notable changes to Bluetooth Disable are documented in this file. Releases are listed in reverse chronological order. Publication dates are specified in UTC.

Все значимые изменения Bluetooth Disable документируются в данном файле. Версии перечислены в обратном хронологическом порядке. Даты публикации указаны по UTC.

This changelog includes publicly released stable and preview versions. Unpublished drafts are excluded.

История включает опубликованные стабильные и предварительные версии. Неопубликованные черновики не включены.

[GitHub Releases / Все релизы](<https://github.com/alcovaibe/Bluetooth-disabler/releases>)

---

## \[Unreleased / Не выпущено\]

**Planned version / Планируемая версия: 1.7.1 (53)**

### English

- Hardened Cover Mode recovery authentication using Android Keystore-bound cryptographic verification (PR #227).
- Moved Troubleshooting to About, preserving the existing server-side authorization and hardware attestation.
- Removed Device Owner setup from the bottom navigation menu in both ownership states; the unmanaged home screen retains its setup link.

### Русский

- Усилена аутентификация восстановления Cover Mode с криптографической проверкой, привязанной к Android Keystore (PR №227).
- Раздел «Решение проблем» перенесён в «О приложении» с сохранением серверной авторизации и аппаратной аттестации.
- Пункт «Настройка ДО» удалён из нижнего меню в обоих состояниях назначения; ссылка на главном экране без ДО сохранена.

---

## [1.7.0](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.7.0>) — 2027-01-01

**Build / Сборка: 52**

### English

#### Calendar Cover Mode

- Redesigned the calendar and note editor.
- Increased the maximum note length from 120 to 4,096 characters.
- Added titles, categories, tags and time ranges.
- Added text formatting and hyperlinks.
- Added an undo history of up to 50 editor changes.
- Added search across all calendar dates.
- Added note pinning, moving, duplication, copying and sharing.
- Added recurring events and local reminders.
- Improved encrypted draft storage and recovery.
- Improved user data preservation during application updates.

#### Voice input

- Prepared infrastructure for local speech recognition.
- Implemented model downloading, storage and integrity verification mechanisms.
- Prepared integration with the calendar editor.
- Added a voice input button.

Voice input remains unavailable because a speech recognition model has not yet been selected.

#### Cover Mode

- Redesigned configuration screens for all four cover modes.
- Unified configuration and confirmation dialogs.
- Restored the previous Cover Mode selection dialog style.
- Removed drag handles from bottom sheets.
- Improved setup, cancellation and emergency access recovery.
- Updated adaptive and themed icons.
- Added animated splash screens for the application and all cover modes.

#### Microphone protection

- Redesigned the Quick Settings tile addition dialog.
- Added tile state tracking.
- Prevented repeated prompts for an already installed tile.
- Improved microphone mode selection.
- Added a warning about temporary access ending when switching modes.

#### Device Owner

- Redesigned Device Owner verification navigation.
- Added access to verification from the About screen.
- Added a dedicated Device Owner setup option.
- Removed redundant navigation elements.
- Added dynamic loading and integrity verification of the latest stable provisioning QR code.

#### Compatibility and development

- Improved dark-theme contrast and small-screen layouts.
- Updated Android 17 compatibility diagnostics.
- Retained support for Android 8.0 and later.
- Release notes report successful automated checks across Android API 26–37.2.
- Removed legacy Bluetooth Disable Internal infrastructure.
- Updated dependencies, build infrastructure and release automation.
- Expanded automated tests and technical documentation.

**Known limitation:** Downgrading may truncate long calendar notes.

### Русский

#### Режим «Календарь»

- Переработаны календарь и редактор заметок.
- Максимальный объём заметки увеличен со 120 до 4096 символов.
- Добавлены заголовки, категории, теги и интервалы времени.
- Добавлены форматирование текста и гиперссылки.
- Добавлена отмена последних 50 изменений.
- Реализован поиск по всем датам календаря.
- Добавлены закрепление, перенос, дублирование, копирование и отправка заметок.
- Добавлены повторяющиеся события и локальные напоминания.
- Улучшено хранение и восстановление зашифрованных черновиков.
- Улучшена сохранность данных при обновлении приложения.

#### Голосовой ввод

- Подготовлена инфраструктура локального распознавания речи.
- Реализованы механизмы загрузки, хранения и проверки целостности моделей.
- Подготовлена интеграция с редактором календаря.
- Добавлена кнопка голосового ввода.

Голосовой ввод недоступен, поскольку модель распознавания речи пока не выбрана.

#### Cover Mode

- Переработаны экраны настройки всех четырёх режимов маскировки.
- Унифицированы диалоги настройки и подтверждения.
- Возвращён прежний стиль диалога выбора Cover Mode.
- Убраны полоски перетаскивания нижних диалогов.
- Улучшены настройка, отмена и аварийное восстановление доступа.
- Обновлены адаптивные и тематические иконки.
- Добавлены анимированные экраны запуска приложения и режимов маскировки.

#### Блокировка микрофона

- Обновлён диалог добавления плитки быстрых настроек.
- Добавлено отслеживание состояния плитки.
- Исключён повторный показ предложения об установке добавленной плитки.
- Улучшен выбор режима блокировки микрофона.
- Добавлено предупреждение о завершении временного разрешения при смене режима.

#### Device Owner

- Переработана навигация экрана проверки назначения.
- Добавлен переход к проверке из раздела «О приложении».
- Добавлен отдельный пункт настройки Device Owner.
- Удалены избыточные элементы навигации.
- Добавлена динамическая загрузка QR-кода последнего стабильного релиза с проверкой целостности.

#### Совместимость и разработка

- Улучшены контрастность тёмной темы и отображение на небольших экранах.
- Обновлена диагностика совместимости с Android 17.
- Сохранена поддержка Android 8.0 и новее.
- Согласно примечаниям к релизу, пройдены автоматические проверки Android API 26–37.2.
- Удалена устаревшая инфраструктура Bluetooth Disable Internal.
- Обновлены зависимости, сборочная инфраструктура и автоматизация релизов.
- Расширены автоматизированные тесты и техническая документация.

**Известное ограничение:** при откате на старые версии возможно сокращение длинных календарных заметок.

---

## [1.6.3](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.6.3>) — 2026-12-22

### English

- Improved the user interface.
- Improved application navigation.

### Русский

- Улучшен пользовательский интерфейс.
- Улучшена навигация приложения.

---

## [1.6.2](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.6.2>) — 2026-12-22

**Build / Сборка: 45**

### English

- Redesigned the microphone blocking settings dialog.
- Added a Device Owner status verification screen.
- Prepared the Troubleshooting screen.
- Updated the main screen in both modes.

### Русский

- Обновлён диалог настроек блокировки микрофона.
- Добавлен экран проверки назначения Device Owner.
- Подготовлен экран «Решение проблем».
- Обновлён главный экран в обоих режимах.

---

## [1.6.1](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.6.1>) — 2026-12-18

**Build / Сборка: 44**

### English

- Added independent device-wide microphone blocking in Device Owner mode.
- Added four microphone control modes.
- Added temporary microphone access and call-related prompts requiring user confirmation.
- Added timer options for 30 seconds, 1, 5, 10 and 15 minutes.
- Added a dedicated microphone Quick Settings tile.
- Updated camera and microphone icons.

### Русский

- Добавлена независимая общесистемная блокировка микрофона в режиме Device Owner.
- Добавлены четыре режима управления микрофоном.
- Добавлены временные разрешения и подсказки для звонков с подтверждением пользователя.
- Добавлены интервалы таймера: 30 секунд, 1, 5, 10 и 15 минут.
- Добавлена отдельная плитка микрофона.
- Обновлены иконки камеры и микрофона.

---

## [1.6](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.6>) — 2026-12-13

### English

- Added independent device-wide camera blocking through Device Owner.
- Redesigned the protection screen.
- Sorted protection cards alphabetically.
- Updated the Bluetooth card icon.
- Unified menus with and without Device Owner privileges.
- Updated the bilingual privacy policy to edition 4.0.
- Made the privacy policy available offline from the first launch.

### Русский

- Добавлена независимая общесистемная блокировка камер через Device Owner.
- Переработан экран защиты.
- Карточки защиты расположены по алфавиту.
- Обновлена иконка карточки Bluetooth.
- Унифицировано меню для режимов с Device Owner и без него.
- Двуязычная политика конфиденциальности обновлена до редакции 4.0.
- Политика конфиденциальности доступна офлайн с первого запуска.

---

## [1.5.3](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.5.3>) — 2026-12-11

**Build / Сборка: 42**

### English

- Redesigned the Device Owner home screen.
- Added a Bluetooth tile and blocking switch.
- Improved theme, localization and large-text support.
- Removed the navigation sheet drag handle in Device Owner mode.

### Русский

- Переработан главный экран Device Owner.
- Добавлена плитка Bluetooth с переключателем блокировки.
- Улучшена поддержка тем, языков и крупного текста.
- Удалён маркер перетаскивания нижнего меню в режиме Device Owner.

---

## [1.5.2](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.5.2>) — 2026-12-10

### English

- Fixed update discovery when website and GitHub release information is out of sync.
- Updated bilingual theme and language selection titles.
- Added automatic website deployment triggering after release verification.

### Русский

- Исправлена проверка обновлений при рассинхронизации сайта и GitHub.
- Обновлены двуязычные заголовки выбора темы и языка.
- Добавлен автоматический запуск обновления сайта после проверки релиза.

---

## [1.5.1](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.5.1>) — 2026-12-09

**Build / Сборка: 40**

### English

- Replaced floating bottom navigation with an upper-right menu.
- Updated version and build information on the About screen.
- Reduced the back button size in the privacy policy viewer.
- Improved the main screen without Device Owner privileges.
- Updated onboarding.
- Improved automated testing reliability.

### Русский

- Плавающая нижняя навигация заменена меню в правом верхнем углу.
- Обновлено отображение версии и номера сборки в разделе «О приложении».
- Уменьшена кнопка возврата в просмотрщике политики конфиденциальности.
- Улучшен главный экран без прав Device Owner.
- Обновлено пошаговое обучение.
- Повышена стабильность автоматизированного тестирования.

---

## [1.5.0](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.5.0>) — 2026-12-06

### English

- Updated the privacy policy to edition 2.0.
- Added a redesigned PDF viewer with zoom and offline access.
- Added GitHub fallback for update checks.
- Improved navigation and the About screen.
- Fixed photo viewer gestures.

### Русский

- Политика конфиденциальности обновлена до редакции 2.0.
- Добавлен новый PDF-просмотрщик с масштабированием и офлайн-доступом.
- Добавлена резервная проверка обновлений через GitHub.
- Улучшены навигация и раздел «О приложении».
- Исправлены жесты просмотра фотографий.

---

## [1.4.3](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.4.3>) — 2026-11-09

**Reissued build / Повторно выпущенная сборка: 37**

### English

- Added floating bottom navigation with five items.
- Reduced bottom navigation height to 64 dp.
- Removed visible navigation labels while retaining accessibility labels.
- Added animated transitions and active-item highlighting.
- Updated the Cover Mode icon.
- Moved launcher icon selection to the navigation menu.
- Removed the navigation drawer.
- Updated onboarding.
- Reissued the signed APK as build 37.

### Русский

- Добавлена плавающая нижняя навигация из пяти пунктов.
- Высота панели уменьшена до 64 dp.
- Удалены видимые подписи с сохранением подписей для средств доступности.
- Добавлены анимированные переходы и выделение активного пункта.
- Обновлена иконка Cover Mode.
- Выбор значка приложения перенесён в меню навигации.
- Удалено боковое меню.
- Обновлено обучение.
- Повторно выпущен подписанный APK сборки 37.

---

## [1.4.2](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.4.2>) — 2026-11-08

**Reissued build / Повторно выпущенная сборка: 35**

### English

- Added a navigation drawer for theme, language and application information.
- Added a dedicated About screen.
- Added offline application and third-party license information.
- Moved privacy policy and repository links to the About screen.
- Improved accessibility with increased system font sizes.
- Reissued build 35, replacing build 34.

### Русский

- Добавлено боковое меню настроек темы, языка и сведений о приложении.
- Добавлен отдельный экран «О приложении».
- Добавлены офлайн-разделы лицензий приложения и сторонних компонентов.
- Ссылки на политику конфиденциальности и GitHub перенесены в раздел «О приложении».
- Улучшена доступность при увеличенном системном размере текста.
- Повторно выпущена сборка 35 вместо сборки 34.

---

## [1.4.1](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.4.1>) — 2026-11-04

### English

- Updated internal components and dependencies.
- Updated Android build tooling, Kotlin Compose tooling, Gradle and OkHttp.
- Updated Windows App SDK and Windows SDK BuildTools in the repository.
- Improved CI execution and download counter verification.
- Added and refined the public APK download counter.

### Русский

- Выполнено техническое обновление компонентов и зависимостей.
- Обновлены инструменты сборки Android, Kotlin Compose, Gradle и OkHttp.
- Обновлены Windows App SDK и Windows SDK BuildTools в репозитории.
- Улучшена работа CI и проверка счётчика скачиваний.
- Добавлен и доработан публичный счётчик скачиваний APK.

[Git comparison / Сравнение изменений](<https://github.com/alcovaibe/Bluetooth-disabler/compare/v1.4.0...v1.4.1>)

---

## [1.4.0](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.4.0>) — 2026-10-18

### English

- Added the All Photos album without duplicates, videos or recently deleted items.
- Added tap-controlled action menus in Notes and Gallery.
- Added multiple-note selection and batch deletion.
- Redesigned note deletion, calculator history clearing and emergency recovery dialogs.
- Moved hidden-entry note deletion warnings to settings.
- Added access to GitHub from the Device Owner screen.
- Simplified update-check messages.

### Русский

- Добавлен альбом «Все фото» без повторов, видео и недавно удалённых файлов.
- Добавлено управление отображением меню действий нажатием в заметках и галерее.
- Добавлены множественный выбор заметок и массовое удаление.
- Обновлены диалоги удаления заметок, очистки истории калькулятора и аварийного восстановления.
- Предупреждение об удалении заметки скрытого входа перенесено в настройки.
- Добавлена кнопка перехода на GitHub в режиме Device Owner.
- Упрощены сообщения о проверке обновлений.

---

## [1.3.0](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.3.0>) — 2026-10-17

### English

- Redesigned the Gallery interface and icons.
- Added album creation and improved photo navigation performance.
- Added video support and an automatic Videos album.
- Added a Recently Deleted album with 29-day retention and recovery.
- Improved favorite management.
- Added collapsible action menus and a file information button.
- Improved deletion dialogs and emergency access recovery.
- Replaced the update button text with an icon.
- Added updated onboarding.

### Русский

- Переработаны интерфейс и иконки галереи.
- Добавлено создание альбомов и ускорено перелистывание фотографий.
- Добавлена поддержка видео и автоматический альбом «Видео».
- Добавлен альбом «Недавно удалённые» с хранением файлов 29 дней и восстановлением.
- Улучшено управление избранным.
- Добавлены сворачиваемое меню действий и кнопка информации о файле.
- Улучшены диалоги удаления и аварийное восстановление доступа.
- Текст кнопки проверки обновлений заменён значком.
- Добавлено обновлённое обучение.

---

## [1.2.3](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.2.3>) — 2026-10-17

### English

- Added an in-app installation guide viewer when the GitHub app is unavailable.
- Preserved opening instructions in the GitHub app when installed.
- Fixed Russian and English installation section links.
- Disabled JavaScript and unrelated navigation in the embedded viewer.

### Русский

- Добавлен встроенный просмотр инструкции установки при отсутствии приложения GitHub.
- Сохранено открытие инструкции через GitHub при его наличии.
- Исправлены ссылки на разделы установки в русской и английской документации.
- JavaScript и посторонние переходы отключены во встроенном просмотрщике.

---

## [1.2.2](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.2.2>) — 2026-10-16

**Build / Сборка: 29**

### English

- Improved the update system.
- Added in-app update downloading and installation functionality.
- Fixed processing of releases without optional localized change summaries.
- Expanded update-related automated tests.

### Русский

- Улучшена система обновлений.
- Добавлены загрузка и установка обновлений непосредственно из приложения.
- Исправлена обработка релизов без необязательного локализованного описания изменений.
- Расширены автоматизированные тесты системы обновлений.

[Git comparison / Сравнение изменений](<https://github.com/alcovaibe/Bluetooth-disabler/compare/v1.2.1...v1.2.2>)

---

## [1.2.1](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.2.1>) — 2026-10-16

### English

- Fixed issues found after release 1.2.0.
- Added blue highlighting for the selected language and theme labels.
- Improved website header navigation.
- Updated provisioning documentation and repository branch management instructions.

### Русский

- Исправлены проблемы, обнаруженные после выпуска 1.2.0.
- Добавлено выделение выбранного языка и темы синим цветом.
- Улучшена навигация верхней панели сайта.
- Обновлены документация подготовки устройств и правила работы с ветками.

[Git comparison / Сравнение изменений](<https://github.com/alcovaibe/Bluetooth-disabler/compare/v1.2.0...v1.2.1>)

---

## [1.2.0](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.2.0>) — 2026-10-15

### English

- Added automatic and manual update checks.
- Limited automatic update checks to once every 24 hours.
- Added a bilingual in-app privacy policy viewer.
- Disabled dynamic system interface colors.
- Improved dark-theme colors.
- Added separate navigation between notes and tasks.
- Redesigned note cards.
- Fixed photo import and image swiping in Gallery.

At the time of this release, updates were not downloaded or installed automatically.

### Русский

- Добавлены автоматическая и ручная проверки обновлений.
- Автоматическая проверка ограничена одним запуском в сутки.
- Добавлен двуязычный встроенный просмотрщик политики конфиденциальности.
- Отключены динамические системные цвета интерфейса.
- Улучшены цвета тёмной темы.
- Добавлена отдельная навигация между заметками и задачами.
- Переработаны карточки заметок.
- Исправлены импорт фотографий и перелистывание изображений в галерее.

На момент выпуска этой версии автоматические загрузка и установка обновлений не выполнялись.

---

## [1.1.0](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.1.0>) — 2026-10-05

### English

#### Cover Mode

- Added fully functional Notes, Calendar and Gallery cover modes.
- Improved cover mode configuration and state recovery.
- Improved launcher icon switching and application startup screens.
- Improved emergency access recovery across cover modes.

#### Notes

- Added note and checklist management.
- Added rich text formatting, favorites and image attachments.
- Added encrypted local storage.
- Added automatic saving and local note generation.
- Redesigned note cards and creation date display.
- Improved attachment cleanup and hidden-entry state validation.

#### Calendar

- Added month navigation, date selection and calendar notes.
- Added note validation and duplicate detection.
- Added encrypted persistent drafts.
- Added limits of 25 notes per date and 120 UTF-16 code units per note.
- Improved date handling and lifecycle stability.

#### Calculator and Gallery

- Improved calculator expression handling, history and localization.
- Added confirmation before clearing calculator history.
- Improved Gallery storage handling and recovery mechanisms.

#### Security and development

- Moved Bluetooth policy operations off the UI thread.
- Improved synchronization and cancellation of outdated operations.
- Added GPL licensing information.
- Added Dependabot, CodeQL and dependency license checks.
- Expanded automated compatibility and regression tests.
- Improved release infrastructure, website and technical documentation.

### Русский

#### Cover Mode

- Добавлены полноценные режимы «Заметки», «Календарь» и «Галерея».
- Улучшены настройка режимов и восстановление состояния.
- Улучшены переключение значков и экраны запуска.
- Доработано аварийное восстановление доступа во всех режимах.

#### Заметки

- Добавлено управление заметками и списками задач.
- Добавлены форматирование, избранное и вложения изображений.
- Добавлено зашифрованное локальное хранение.
- Реализованы автосохранение и локальная генерация заметок.
- Переработаны карточки и отображение даты создания.
- Улучшены очистка вложений и проверка состояния скрытого входа.

#### Календарь

- Добавлены переключение месяцев, выбор дат и календарные заметки.
- Добавлена проверка заметок и повторяющихся записей.
- Добавлены зашифрованные сохраняемые черновики.
- Установлены ограничения: 25 заметок на дату и 120 единиц UTF-16 на заметку.
- Улучшены обработка дат и стабильность жизненного цикла.

#### Калькулятор и галерея

- Улучшены обработка выражений, история и локализация калькулятора.
- Добавлено подтверждение очистки истории.
- Улучшены хранение данных галереи и механизмы восстановления.

#### Безопасность и разработка

- Операции политики Bluetooth перенесены с потока интерфейса.
- Улучшены синхронизация и отмена устаревших операций.
- Добавлены сведения о лицензировании GPL.
- Добавлены Dependabot, CodeQL и проверки лицензий зависимостей.
- Расширены автоматизированные тесты совместимости и регрессии.
- Улучшены инфраструктура выпуска, сайт и техническая документация.

[Git comparison / Сравнение изменений](<https://github.com/alcovaibe/Bluetooth-disabler/compare/1.0.6...v1.1.0>)

---

## [1.0.6](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/1.0.6>) — 2026-09-29

**Build / Сборка: 7**

### English

- Added the first fully functional Calculator Cover Mode.
- Added locally configured access authentication.
- Added a custom BigDecimal calculation engine with DECIMAL128 precision where applicable.
- Added arithmetic operations, percentages, parentheses and negative numbers.
- Added calculation error handling.
- Added history of up to 50 calculations.
- Redesigned the calculator keyboard and display.
- Added adaptive calculator icons.
- Added HMAC-SHA256 access code verification using Android Keystore.
- Added access configuration reset when transferred application state is detected.
- Prepared the Cover Mode architecture for Notes, Calendar and Gallery.
- Added Russian and English localization.
- Expanded calculation, authentication and navigation tests.
- Standardized APK filenames based on the application version.

### Русский

- Добавлен первый полноценный режим маскировки «Калькулятор».
- Добавлена локальная настройка аутентификации доступа.
- Реализован собственный вычислительный движок BigDecimal с точностью DECIMAL128 в соответствующих случаях.
- Добавлены арифметические операции, проценты, скобки и отрицательные числа.
- Добавлена обработка ошибок вычислений.
- Добавлена история до 50 вычислений.
- Переработаны клавиатура и экран калькулятора.
- Добавлены адаптивные иконки калькулятора.
- Реализована проверка кода доступа посредством HMAC-SHA256 и Android Keystore.
- Добавлен сброс настроек доступа при обнаружении перенесённого состояния приложения.
- Подготовлена архитектура для режимов «Заметки», «Календарь» и «Галерея».
- Добавлена русская и английская локализация.
- Расширены тесты вычислений, аутентификации и навигации.
- Унифицировано именование APK на основе версии приложения.

---

## [1.0.5](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/1.0.5>) — 2026-09-29

### English

- Added five launcher appearance options: Default, Calculator, Notes, Calendar and Gallery.
- Added application icon and name selection.
- Redesigned the Bluetooth Quick Settings tile.
- Added tile installation state tracking.
- Added support for the Android 13+ tile addition request.
- Added bilingual Device Owner setup instructions.
- Added automatic display of the current application version.
- Excluded application data from standard Android backup and device transfer.
- Added Android Keystore-based detection of transferred application state.
- Added local state cleanup when an invalid transferred state is detected.
- Improved the interface and removed unused resources.
- Added a bilingual GitHub bug report form.

### Русский

- Добавлены пять вариантов оформления значка: стандартный, калькулятор, заметки, календарь и галерея.
- Добавлена смена значка и названия приложения.
- Переработана плитка быстрых настроек Bluetooth.
- Добавлено отслеживание состояния установки плитки.
- Добавлена поддержка системного запроса добавления плитки на Android 13 и новее.
- Добавлены двуязычные инструкции по настройке Device Owner.
- Добавлено автоматическое отображение актуальной версии приложения.
- Данные исключены из стандартного резервного копирования и переноса Android.
- Добавлено обнаружение перенесённого состояния приложения через Android Keystore.
- Добавлена очистка локального состояния при обнаружении некорректного переноса.
- Улучшен интерфейс и удалены неиспользуемые ресурсы.
- Добавлена двуязычная форма сообщения об ошибках в GitHub.

---

## [1.0.4](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/1.0.4>) — 2026-09-28

### English

- Added light and dark theme selection.
- Added system theme detection by default.
- Improved Russian and English language switching.
- Updated the main interface and text alignment.
- Restricted the interface to portrait orientation.
- Improved compatibility with Android three-button navigation.
- Improved system navigation bar styling.
- Updated Russian and English README files.

### Русский

- Добавлен выбор светлой и тёмной темы.
- Добавлено определение системной темы по умолчанию.
- Улучшено переключение русского и английского языков.
- Обновлены главный интерфейс и выравнивание текста.
- Интерфейс закреплён в вертикальной ориентации.
- Улучшена совместимость с трёхкнопочной навигацией Android.
- Улучшено оформление системной панели навигации.
- Обновлены русская и английская версии README.

---

## [1.0.0](<https://github.com/alcovaibe/Bluetooth-disabler/releases/tag/v1.0.0>) — 2026-09-28

**Initial preview release / Первый предварительный релиз**

**Original name / Первоначальное название: NoBluetooth**

### English

- Introduced system-level Bluetooth blocking through Android Device Policy.
- Prevented Bluetooth activation while the restriction was active.
- Preserved the restriction after device restarts.
- Added manual restriction removal.
- Added application icon hiding.
- Added Quick Settings tile access.
- Established support for Android 8.0 and later.
- Required Device Owner privileges for full functionality.
- Did not require root, Magisk, Shizuku or Accessibility Service.
- Released for testing installation, Device Owner and QR provisioning.

### Русский

- Реализована системная блокировка Bluetooth посредством Android Device Policy.
- Добавлен запрет включения Bluetooth при активном ограничении.
- Реализовано сохранение ограничения после перезагрузки.
- Добавлено ручное снятие ограничения.
- Добавлена возможность скрытия значка приложения.
- Добавлен запуск через плитку быстрых настроек.
- Установлена поддержка Android 8.0 и новее.
- Для полноценной работы требовалось назначение Device Owner.
- Root, Magisk, Shizuku и Accessibility Service не требовались.
- Выпуск предназначался для тестирования установки, Device Owner и QR provisioning.

---

## Historical Information / Историческая информация

Early releases used the names NoBluetooth and Bluetooth Disabler before the project adopted the name Bluetooth Disable.

Versions are documented using their original published version numbers. Intermediate builds, internal development versions and unpublished release drafts are not treated as public releases.

Ранние версии использовали названия NoBluetooth и Bluetooth Disabler до перехода на название Bluetooth Disable.

Номера версий сохранены в исходном опубликованном виде. Промежуточные сборки, внутренние версии разработки и неопубликованные черновики не считаются публичными релизами.

## Sources / Источники

- [GitHub Releases](<https://github.com/alcovaibe/Bluetooth-disabler/releases>)
- [Commit History / История коммитов](<https://github.com/alcovaibe/Bluetooth-disabler/commits/main>)
- [Pull Requests](<https://github.com/alcovaibe/Bluetooth-disabler/pulls?q=is%3Apr>)
- [Project repository / Репозиторий проекта](<https://github.com/alcovaibe/Bluetooth-disabler>)
