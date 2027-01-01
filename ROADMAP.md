# Bluetooth Disable Roadmap / План развития

**Language / Язык:** [English](#english) | [Русский](#русский)

## English

### 1. Project Vision

Bluetooth Disable is an open-source project focused on device management, system-level restrictions, privacy and local data protection.

The long-term goal is to develop Bluetooth Disable into a cross-platform application providing device protection, privacy management, alternative application environments and locally executed intelligent features.

### 2. Android Development

#### 2.1. Local Artificial Intelligence

- Integrate locally executed artificial intelligence models.
- Implement offline speech recognition.
- Develop intelligent text processing tools.
- Integrate AI-assisted features into Notes and Calendar Cover Modes.
- Optimize model execution for low-performance devices.
- Implement model downloading, integrity verification and resource management.
- Ensure that local AI features do not require sending user content to external services.

**Status:** Infrastructure partially prepared.

#### 2.2. Gallery Cover Mode Redesign

- Redesign the Gallery Cover Mode interface.
- Improve photo and video management.
- Improve album management, navigation and search.
- Improve local data storage and protection.
- Optimize performance and memory consumption.
- Improve accessibility and compatibility with different Android versions.

**Status:** Planned.

#### 2.3. Clock Cover Mode

- Develop a functional Clock Cover Mode.
- Support alarms, timers, stopwatch and world clock functionality.
- Implement local settings storage.
- Integrate authorized access and emergency recovery mechanisms.
- Add adaptive and themed application icons.

**Status:** Planned.

#### 2.4. Domain Blocking

- Implement domain-based access restrictions.
- Develop domain blocklist and allowlist management.
- Investigate supported system and browser-level restriction mechanisms.
- Provide transparent information about restriction coverage and limitations.
- Develop configuration import and export.
- Implement automated security and compatibility tests.

**Status:** Planned.

#### 2.5. Application Installation Blocking

- Implement restrictions on application installation using supported device management mechanisms.
- Develop configurable installation policies.
- Investigate restrictions for different installation sources.
- Provide authorized exceptions and recovery mechanisms.
- Verify compatibility across supported Android versions.

**Status:** Planned.

#### 2.6. Location and GPS Blocking

- Research supported location restriction mechanisms.
- Implement configurable restrictions on location services where technically supported.
- Provide clear information about the scope and limitations of each restriction.
- Preserve authorized emergency access and recovery functionality.

**Status:** Research required.

#### 2.7. Location Simulation

- Investigate supported Android mock-location mechanisms.
- Develop configurable location simulation for authorized use and testing.
- Provide clear indications when simulated location is active.
- Implement safe restoration of normal location behavior.
- Evaluate compatibility and applicable platform restrictions.

**Status:** Research required.

#### 2.8. Wi-Fi Blocking

- Implement supported system-level Wi-Fi restrictions.
- Develop independent Wi-Fi control.
- Investigate persistence across device restarts.
- Implement authorized exceptions and recovery mechanisms.
- Verify device and operating system compatibility.

**Status:** Planned; feasibility depends on platform capabilities.

#### 2.9. NFC Blocking

- Investigate system-level NFC restriction mechanisms.
- Develop independent NFC controls where supported.
- Evaluate interactions with payment and authentication services.
- Implement authorized recovery and compatibility checks.

**Status:** Research required.

#### 2.10. Second Space — Local Environment

- Develop a separate local environment based on application-level data isolation principles.
- Investigate reuse of Gallery Cover Mode architecture.
- Implement independent data organization and access management.
- Develop a dedicated interface.
- Define the functional purpose and detailed security requirements before implementation.

This component is distinct from a system-level Android managed profile.

**Status:** Concept and architecture research.

#### 2.11. Music Player Cover Mode

- Develop a functional local music player.
- Support compatible local audio formats.
- Implement playback controls, playlists and media navigation.
- Support background playback and media notifications where appropriate.
- Develop local media library organization.
- Integrate authorized access and emergency recovery mechanisms.

**Status:** Planned.

#### 2.12. Second Space — System-Level Environment

- Investigate Android managed profiles and other supported isolation mechanisms.
- Develop a separate environment for applications and user data, inspired by the functional concept of Shelter.
- Implement profile lifecycle management.
- Investigate application installation, isolation and data separation.
- Define interactions between Device Owner functionality and managed profiles.
- Develop authorized recovery and privacy protection mechanisms.
- Verify compatibility with Android versions and device manufacturers.

This feature does not imply a separate operating system or virtual machine. Its final architecture will depend on supported Android platform capabilities.

**Status:** Architecture and feasibility research.

### 3. Windows Development

#### 3.1. First Public Windows Release

- Complete the Windows application based on C#, .NET and WinUI.
- Develop and validate Bluetooth adapter management.
- Implement supported Bluetooth restrictions and state restoration.
- Investigate restriction persistence across system restarts and user account changes.
- Develop secure, authorized recovery mechanisms.
- Complete installation, updating and uninstallation functionality.
- Prepare signed distribution packages where applicable.
- Expand automated testing and physical-device verification.
- Complete user and developer documentation.
- Publish the first stable Windows release.

The initial Windows compatibility target is Windows 10 version 2004 and later, including Windows 11.

Support for older Windows versions may be investigated separately.

**Status:** Active development.

### 4. Additional Platforms

#### 4.1. Linux

- Research supported Linux device management and restriction mechanisms.
- Select an appropriate application architecture and graphical toolkit.
- Implement Bluetooth management and other feasible functionality.
- Investigate authorized privilege management.
- Prepare installation packages and compatibility documentation.
- Publish a Linux release after validation.

**Status:** Planned.

#### 4.2. macOS

- Investigate macOS device management, system permissions and restriction capabilities.
- Develop a native or platform-appropriate application architecture.
- Implement permitted Bluetooth and privacy management functionality.
- Develop installation, updating and recovery mechanisms.
- Prepare a macOS release after compatibility and security testing.

**Status:** Planned; feasibility research required.

#### 4.3. iOS

- Investigate supported iOS and device management capabilities.
- Develop an application architecture compliant with platform requirements.
- Determine which Bluetooth Disable features can be supported on iPhone.
- Implement available privacy and device management functionality.
- Evaluate permitted Cover Mode concepts.
- Prepare distribution and compatibility documentation.
- Publish an iOS release if technically feasible.

Feature parity with Android is not guaranteed.

**Status:** Planned; feasibility research required.

### 5. Development Priorities

| ID | Development direction | Platform | Priority |
| --- | --- | --- | --- |
| BD-01 | Local artificial intelligence | Android | High |
| BD-02 | Gallery Cover Mode redesign | Android | High |
| BD-03 | Clock Cover Mode | Android | Medium |
| BD-04 | Domain blocking | Android | High |
| BD-05 | Application installation blocking | Android | High |
| BD-06 | GPS and location blocking | Android | High |
| BD-07 | Location simulation | Android | Research |
| BD-08 | Wi-Fi blocking | Android | High |
| BD-09 | NFC blocking | Android | Research |
| BD-10 | Local Second Space | Android | Medium |
| BD-11 | Music Player Cover Mode | Android | Medium |
| BD-12 | System-level Second Space | Android | Research |
| BD-13 | Windows release | Windows | High |
| BD-14 | Linux release | Linux | Long-term |
| BD-15 | macOS release | macOS | Long-term |
| BD-16 | iOS release | iOS | Long-term |

### 6. General Development Requirements

All development directions should follow these principles:

- Open-source development.
- Privacy by design.
- Local data processing whenever practical.
- No unauthorized data collection or advertising SDKs.
- Secure and authorized device management.
- Transparent documentation of capabilities and limitations.
- Backward compatibility where technically feasible.
- Support for resource-constrained devices where practical.
- Russian and English localization.
- Automated testing and physical-device verification where required.
- Responsible dependency management.
- Secure distribution and update mechanisms.
- Compliance with operating system security models and applicable licensing requirements.

### 7. Roadmap Status and Changes

This roadmap describes planned development directions rather than guaranteed release commitments.

Feature availability, implementation details, priorities and release dates may change following technical research, security reviews, testing and community feedback.

Features will only be included in stable releases after appropriate validation.

### 8. Related Resources

- [Changelog](CHANGELOG.md)
- [Contribution Guidelines](CONTRIBUTING.md)
- [Security Policy](SECURITY.md)
- [Code of Conduct](CODE_OF_CONDUCT.md)
- [GitHub Issues](https://github.com/alcovaibe/Bluetooth-disabler/issues)
- [GitHub Releases](https://github.com/alcovaibe/Bluetooth-disabler/releases)

---

## Русский

### 1. Концепция проекта

Bluetooth Disable — проект с открытым исходным кодом, направленный на управление устройствами, применение системных ограничений, обеспечение конфиденциальности и защиту локальных данных.

Долгосрочная цель — развитие Bluetooth Disable в кроссплатформенное приложение, объединяющее функции защиты устройства, управления конфиденциальностью, альтернативных пользовательских пространств и локальных интеллектуальных инструментов.

### 2. Развитие Android-версии

#### 2.1. Локальный искусственный интеллект

- Внедрение локально исполняемых моделей искусственного интеллекта.
- Реализация автономного распознавания речи.
- Разработка интеллектуальных инструментов обработки текста.
- Интеграция ИИ в режимы маскировки «Заметки» и «Календарь».
- Оптимизация выполнения моделей для маломощных устройств.
- Реализация управления загрузкой моделей, проверки целостности и потребления ресурсов.
- Работа локальных ИИ-функций без обязательной передачи пользовательского содержимого на внешние серверы.

**Статус:** инфраструктура частично подготовлена.

#### 2.2. Обновление Cover Mode «Галерея»

- Переработка пользовательского интерфейса галереи.
- Улучшение управления фотографиями и видео.
- Совершенствование альбомов, навигации и поиска.
- Улучшение хранения и защиты локальных данных.
- Оптимизация производительности и потребления памяти.
- Улучшение доступности и совместимости с различными версиями Android.

**Статус:** запланировано.

#### 2.3. Cover Mode «Часы»

- Разработка полноценного режима маскировки «Часы».
- Реализация будильников, таймеров, секундомера и мирового времени.
- Локальное хранение настроек.
- Интеграция механизмов авторизованного доступа и аварийного восстановления.
- Разработка адаптивных и тематических иконок.

**Статус:** запланировано.

#### 2.4. Блокировка доменов

- Реализация ограничений доступа к доменам.
- Разработка управления списками запрещённых и разрешённых доменов.
- Исследование доступных системных и браузерных механизмов ограничения.
- Информирование пользователя об области действия и ограничениях блокировки.
- Реализация импорта и экспорта конфигурации.
- Разработка автоматизированных проверок безопасности и совместимости.

**Статус:** запланировано.

#### 2.5. Блокировка установки приложений

- Реализация запрета установки приложений посредством поддерживаемых механизмов управления устройством.
- Разработка настраиваемых политик установки.
- Исследование ограничений для различных источников установки.
- Реализация авторизованных исключений и восстановления доступа.
- Проверка совместимости с поддерживаемыми версиями Android.

**Статус:** запланировано.

#### 2.6. Блокировка GPS и геолокации

- Исследование доступных механизмов ограничения геолокации.
- Реализация настраиваемых ограничений служб определения местоположения там, где это технически возможно.
- Информирование пользователей об области действия и ограничениях соответствующих функций.
- Обеспечение авторизованного восстановления и аварийного доступа.

**Статус:** требуется исследование.

#### 2.7. Подмена геолокации

- Исследование поддерживаемых механизмов имитации местоположения Android.
- Разработка настраиваемой подмены геолокации для разрешённых сценариев использования и тестирования.
- Информирование пользователя об активной имитации местоположения.
- Реализация безопасного возврата к обычному определению геолокации.
- Исследование совместимости и ограничений платформы.

**Статус:** требуется исследование.

#### 2.8. Блокировка Wi-Fi

- Реализация поддерживаемых системных ограничений Wi-Fi.
- Разработка независимого управления Wi-Fi.
- Исследование сохранения ограничений после перезагрузки устройства.
- Реализация авторизованных исключений и восстановления доступа.
- Проверка совместимости с версиями операционной системы и устройствами.

**Статус:** запланировано; реализуемость зависит от возможностей платформы.

#### 2.9. Блокировка NFC

- Исследование механизмов системного ограничения NFC.
- Разработка независимого управления NFC на поддерживаемых устройствах.
- Исследование взаимодействия с платёжными приложениями и механизмами аутентификации.
- Реализация авторизованного восстановления и проверок совместимости.

**Статус:** требуется исследование.

#### 2.10. «Второе пространство» — локальная среда

- Разработка отдельного локального пространства на основе принципов изоляции данных внутри приложения.
- Исследование возможности повторного использования архитектуры Cover Mode «Галерея».
- Реализация независимой организации данных и управления доступом.
- Разработка отдельного интерфейса.
- Определение функционального назначения и подробных требований безопасности до начала реализации.

Данный компонент является самостоятельным направлением и отличается от системного управляемого профиля Android.

**Статус:** разработка концепции и исследование архитектуры.

#### 2.11. Cover Mode «Музыкальный проигрыватель»

- Разработка полноценного локального музыкального проигрывателя.
- Поддержка совместимых форматов локальных аудиофайлов.
- Реализация управления воспроизведением, плейлистов и навигации.
- Поддержка фонового воспроизведения и мультимедийных уведомлений, где это применимо.
- Организация локальной музыкальной библиотеки.
- Интеграция механизмов авторизованного доступа и аварийного восстановления.

**Статус:** запланировано.

#### 2.12. «Второе пространство» — системная среда

- Исследование управляемых профилей Android и других поддерживаемых механизмов изоляции.
- Разработка отдельного пространства для приложений и пользовательских данных по функциональной концепции Shelter.
- Управление жизненным циклом профиля.
- Исследование установки приложений, изоляции и разделения данных.
- Проработка взаимодействия Device Owner и управляемых профилей.
- Разработка механизмов авторизованного восстановления доступа и защиты конфиденциальности.
- Проверка совместимости с версиями Android и устройствами различных производителей.

Данная функция не подразумевает создание отдельной операционной системы или виртуальной машины. Итоговая архитектура будет определена с учётом доступных механизмов Android.

**Статус:** исследование архитектуры и технической реализуемости.

### 3. Развитие Windows-версии

#### 3.1. Первый публичный выпуск Bluetooth Disable для Windows

- Завершение разработки приложения на C#, .NET и WinUI.
- Разработка и проверка управления Bluetooth-адаптерами.
- Реализация поддерживаемых ограничений Bluetooth и восстановления состояния.
- Исследование сохранения ограничений при перезагрузке компьютера и смене учётных записей.
- Разработка защищённых механизмов авторизованного восстановления доступа.
- Завершение реализации установки, обновления и удаления приложения.
- Подготовка подписанных установочных пакетов, где это применимо.
- Расширение автоматизированного тестирования и проверок на физических устройствах.
- Подготовка пользовательской и технической документации.
- Выпуск первой стабильной Windows-версии.

Первоначальная цель совместимости — Windows 10 версии 2004 и новее, включая Windows 11.

Возможность поддержки более ранних версий Windows может быть исследована отдельно.

**Статус:** активная разработка.

### 4. Дополнительные платформы

#### 4.1. Linux

- Исследование доступных механизмов управления устройствами и системных ограничений Linux.
- Выбор архитектуры приложения и графического инструментария.
- Реализация управления Bluetooth и других технически доступных функций.
- Исследование механизмов авторизованного управления привилегиями.
- Подготовка установочных пакетов и документации совместимости.
- Выпуск Linux-версии после проведения проверок.

**Статус:** запланировано.

#### 4.2. macOS

- Исследование механизмов управления устройствами, системных разрешений и ограничений macOS.
- Разработка собственной архитектуры приложения с учётом особенностей платформы.
- Реализация разрешённых функций управления Bluetooth и конфиденциальностью.
- Разработка механизмов установки, обновления и восстановления.
- Подготовка версии для macOS после проверки безопасности и совместимости.

**Статус:** запланировано; требуется исследование технической реализуемости.

#### 4.3. iOS

- Исследование поддерживаемых возможностей iOS и механизмов управления устройствами.
- Разработка архитектуры приложения, соответствующей требованиям платформы.
- Определение функций Bluetooth Disable, доступных на iPhone.
- Реализация доступных механизмов конфиденциальности и управления устройством.
- Исследование допустимых концепций Cover Mode.
- Подготовка документации распространения и совместимости.
- Выпуск iOS-версии при подтверждении технической реализуемости.

Полное соответствие функциональности Android-версии не гарантируется.

**Статус:** запланировано; требуется исследование технической реализуемости.

### 5. Приоритеты разработки

| ID | Направление разработки | Платформа | Приоритет |
| --- | --- | --- | --- |
| BD-01 | Локальный искусственный интеллект | Android | Высокий |
| BD-02 | Обновление Cover Mode «Галерея» | Android | Высокий |
| BD-03 | Cover Mode «Часы» | Android | Средний |
| BD-04 | Блокировка доменов | Android | Высокий |
| BD-05 | Блокировка установки приложений | Android | Высокий |
| BD-06 | Блокировка GPS и геолокации | Android | Высокий |
| BD-07 | Подмена геолокации | Android | Исследование |
| BD-08 | Блокировка Wi-Fi | Android | Высокий |
| BD-09 | Блокировка NFC | Android | Исследование |
| BD-10 | Локальное второе пространство | Android | Средний |
| BD-11 | Cover Mode «Музыкальный проигрыватель» | Android | Средний |
| BD-12 | Системное второе пространство | Android | Исследование |
| BD-13 | Выпуск Windows-версии | Windows | Высокий |
| BD-14 | Выпуск Linux-версии | Linux | Долгосрочный |
| BD-15 | Выпуск macOS-версии | macOS | Долгосрочный |
| BD-16 | Выпуск iOS-версии | iOS | Долгосрочный |

### 6. Общие требования к разработке

Все направления развития должны соответствовать следующим принципам:

- Разработка с открытым исходным кодом.
- Конфиденциальность на этапе проектирования.
- Локальная обработка данных по возможности.
- Отсутствие несанкционированного сбора данных и рекламных SDK.
- Защищённое и авторизованное управление устройствами.
- Прозрачная документация возможностей и ограничений.
- Сохранение обратной совместимости при технической возможности.
- Поддержка маломощных устройств по возможности.
- Русская и английская локализация.
- Автоматизированное тестирование и проверки на физических устройствах при необходимости.
- Ответственное управление зависимостями.
- Защищённые механизмы распространения и обновления.
- Соблюдение моделей безопасности операционных систем и применимых лицензионных требований.

### 7. Статус и изменение плана развития

Настоящий документ определяет запланированные направления развития, а не гарантированные обязательства по выпуску функций.

Доступность функций, особенности реализации, приоритеты и сроки выпуска могут изменяться по результатам технических исследований, проверок безопасности, тестирования и обратной связи сообщества.

Функции включаются в стабильные релизы после проведения соответствующих проверок.

### 8. Связанные ресурсы

- [История изменений](CHANGELOG.md)
- [Правила участия в разработке](CONTRIBUTING.md)
- [Политика безопасности](SECURITY.md)
- [Кодекс поведения](CODE_OF_CONDUCT.md)
- [GitHub Issues](https://github.com/alcovaibe/Bluetooth-disabler/issues)
- [GitHub Releases](https://github.com/alcovaibe/Bluetooth-disabler/releases)
