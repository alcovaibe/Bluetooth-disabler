# Contributing to Bluetooth Disable / Участие в разработке

**Language / Язык:** [English](<#english>) | [Русский](<#русский>)

## English

Thank you for your interest in contributing to Bluetooth Disable. Contributions from developers, testers, translators, security researchers and other members of the open-source community are welcome.

### 1\. Ways to Contribute

You can contribute to the project by:

- Fixing bugs.
- Developing new features.
- Improving security and privacy.
- Improving performance and compatibility.
- Developing Android and Windows components.
- Writing and improving automated tests.
- Improving documentation.
- Translating and proofreading the application interface.
- Improving accessibility.
- Reporting compatibility issues.
- Improving build infrastructure and dependency management.

### 2\. Reporting Issues

Before creating an issue, search existing open and closed issues to avoid duplicates.

Submit bug reports through [GitHub Issues](<https://github.com/alcovaibe/Bluetooth-disabler/issues>).

A bug report should include:

- Application version and build number.
- Operating system version.
- Device model and manufacturer, where applicable.
- Device Owner status for Android, if relevant.
- Steps to reproduce the issue.
- Expected and actual behavior.
- Relevant logs or screenshots, with personal information removed.

Security vulnerabilities must be reported privately according to the [Security Policy](<SECURITY.md>).

### 3\. Proposing New Features

Before implementing significant changes, open a GitHub issue describing:

- The problem or limitation.
- The proposed solution.
- Expected benefits.
- Affected platforms and components.
- Potential compatibility, security and privacy implications.

Discuss major architectural changes and new dependencies with the maintainer before implementation.

### 4\. Development Environment

#### Android

The Android application uses:

- Kotlin.
- Jetpack Compose and Material 3.
- Android Device Policy.
- Android Keystore.
- Gradle Kotlin DSL.
- JDK 17.
- Android SDK.

The minimum supported Android version is Android 8.0 (API 26).

Use the Android SDK and dependency versions specified in the repository configuration.

Build the debug application:

``` bash
./gradlew assembleDebug
```

Run unit tests:

``` bash
./gradlew testDebugUnitTest
```

Run Android Lint:

``` bash
./gradlew lintDebug
```

On Windows, use `gradlew.bat` instead of `./gradlew`.

Release builds require valid signing configuration. Contributors must never include private signing keys, credentials or passwords in their commits.

#### Windows

The Windows application uses:

- C#.
- .NET 10.
- WinUI 3.
- Windows App SDK.
- Windows SDK.
- xUnit.

The current minimum supported Windows version is Windows 10 version 2004 (build 19041).

Follow the instructions in the [Windows development documentation](<windows/README.md>).

The Windows implementation is under active development. Do not assume that features available on Android are already implemented on Windows.

### 5\. Repository Structure

| Directory | Purpose |
| --- | --- |
| `app/` | Android application and tests |
| `windows/` | Windows application and tests |
| `docs/` | Project documentation |
| `gradle/` | Gradle configuration and version catalog |
| `scripts/` | Build and verification scripts |
| `config/` | Project configuration |
| `cloudflare/` | Related Cloudflare infrastructure |
| `.github/` | GitHub Actions and repository configuration |

### 6\. Branch Management

The repository maintains the following long-lived branches:

- `main`
- `future/windows-version`

These branches must not be deleted during branch cleanup.

Contributors should:

1. Fork the repository or create an appropriate working branch if authorized.
2. Use the branch agreed upon with the maintainer as the starting point.
3. Keep changes focused on a single task.
4. Use descriptive branch names.

Example branch names:

- `feature/android-improvement`
- `fix/bluetooth-state`
- `docs/update-installation-guide`
- `test/device-owner`

Follow additional repository instructions defined in [AGENTS.md](<AGENTS.md>).

### 7\. Coding Standards

All contributions should:

- Follow the existing project architecture and coding conventions.
- Use clear and maintainable code.
- Avoid unnecessary dependencies and code duplication.
- Preserve backward compatibility where possible.
- Handle errors and edge cases appropriately.
- Include relevant automated tests.
- Update technical documentation when necessary.
- Preserve Russian and English localization.
- Support applicable accessibility requirements.
- Avoid unrelated formatting changes.

Android dependency versions should be managed through the existing Gradle version catalog whenever applicable.

### 8\. Security and Privacy Requirements

Bluetooth Disable applies system-level restrictions. Changes affecting device management and authentication require particular care.

Contributions must not:

- Introduce undocumented authentication bypasses or hidden access mechanisms.
- Add unauthorized data collection, analytics or advertising SDKs.
- Transmit sensitive user information without appropriate authorization.
- Weaken existing authentication, encryption or recovery mechanisms without review.
- Expose credentials, private signing keys or access tokens.
- Disable security checks to make builds or tests pass.
- Introduce undocumented network requests.

Changes to permissions, network access, authentication, Device Owner functionality, Cover Mode or emergency recovery must be documented and reviewed.

Perform potentially disruptive tests only on authorized test devices or environments.

### 9\. Testing Requirements

Before submitting a pull request:

- Build the affected components.
- Run relevant unit tests and static analysis.
- Add regression tests for fixed bugs where applicable.
- Verify existing functionality.
- Test relevant supported operating system versions where possible.
- Document untested configurations and known limitations.

Changes affecting Android Device Owner functionality should also be tested on appropriately provisioned test devices or supported emulator configurations.

Do not claim successful physical-device testing unless it has actually been performed.

### 10\. Pull Requests

A pull request should include:

- A clear and descriptive title.
- A summary of the problem and proposed solution.
- References to related issues, where applicable.
- A description of affected components.
- Test results and verification methods.
- Screenshots for visible interface changes, where applicable.
- Known limitations and outstanding work.
- Updated documentation where necessary.

Use meaningful commit messages.

Examples:

- `fix(android): restore Bluetooth state reporting`
- `feat(windows): improve adapter discovery`
- `docs: update Device Owner instructions`
- `test: add authentication regression tests`

Avoid including unrelated changes in the same pull request.

### 11\. Continuous Integration

The project uses GitHub Actions for automated verification, including:

- Android builds and tests.
- Windows builds and tests.
- Compatibility checks.
- Static analysis and linting.
- CodeQL security analysis.
- License verification.
- Dependency and version checks.
- Release and update verification.

Applicable CI checks must pass before merging.

Do not weaken or remove checks solely to obtain a successful CI result.

### 12\. Releases and Versioning

Official releases are managed by the project maintainer.

Unless explicitly agreed upon, contributors should not:

- Change application version numbers.
- Change release channels.
- Modify signing configurations.
- Publish releases or tags.
- Modify production update infrastructure.

### 13\. Licensing

Bluetooth Disable is distributed under the GNU General Public License, version 3 or later (GPL-3.0-or-later).

By submitting a contribution, you agree to distribute your contribution under the project's applicable license and confirm that you have the right to submit it.

Do not include proprietary code, assets or incompatible third-party components without appropriate authorization.

See [LICENSE](<LICENSE>) and [LICENSE-NOTICE](<LICENSE-NOTICE>).

### 14\. Use of Artificial Intelligence

AI-assisted contributions are permitted.

Contributors remain responsible for:

- Correctness and security of submitted changes.
- Reviewing generated code.
- Compliance with licensing requirements.
- Actual testing and verification.
- Providing accurate technical documentation.

AI-generated code must meet the same requirements as manually written code.

### 15\. Communication and Conduct

Maintain respectful, constructive and professional communication.

Harassment, discrimination, personal attacks, spam and malicious contributions are unacceptable.

The maintainer may request changes or decline contributions that conflict with the project's architecture, security requirements, licensing obligations or development priorities.

### 16\. Contacts

- Website: https://bluetoothdisable.app
- Repository: https://github.com/alcovaibe/Bluetooth-disabler
- GitHub Issues: https://github.com/alcovaibe/Bluetooth-disabler/issues
- Email: support@bluetoothdisable.app

---

## Русский

Благодарим за интерес к разработке Bluetooth Disable. Мы приветствуем участие разработчиков, тестировщиков, переводчиков, исследователей безопасности и других участников сообщества открытого программного обеспечения.

### 1\. Способы участия

Вы можете внести вклад в развитие проекта посредством:

- Исправления ошибок.
- Разработки новых функций.
- Повышения безопасности и конфиденциальности.
- Улучшения производительности и совместимости.
- Разработки компонентов Android и Windows.
- Создания и совершенствования автоматизированных тестов.
- Улучшения документации.
- Перевода и проверки локализации интерфейса.
- Повышения доступности приложения.
- Выявления проблем совместимости.
- Совершенствования инфраструктуры сборки и управления зависимостями.

### 2\. Сообщения об ошибках

Перед созданием обращения проверьте существующие открытые и закрытые обращения, чтобы избежать дублирования.

Сообщения об ошибках принимаются через [GitHub Issues](<https://github.com/alcovaibe/Bluetooth-disabler/issues>).

В обращении рекомендуется указать:

- Версию приложения и номер сборки.
- Версию операционной системы.
- Модель и производителя устройства, если применимо.
- Статус Device Owner для Android, если это относится к проблеме.
- Порядок воспроизведения ошибки.
- Ожидаемое и фактическое поведение.
- Соответствующие журналы или снимки экрана без персональной информации.

Об уязвимостях безопасности необходимо сообщать конфиденциально в соответствии с [политикой безопасности](<SECURITY.md>).

### 3\. Предложения новых функций

Перед реализацией значительных изменений создайте обращение в GitHub, содержащее:

- Описание проблемы или ограничения.
- Предлагаемое решение.
- Ожидаемые преимущества.
- Затрагиваемые платформы и компоненты.
- Возможное влияние на совместимость, безопасность и конфиденциальность.

Существенные архитектурные изменения и добавление новых зависимостей необходимо предварительно обсуждать с сопровождающим проекта.

### 4\. Среда разработки

#### Android

Android-приложение использует:

- Kotlin.
- Jetpack Compose и Material 3.
- Android Device Policy.
- Android Keystore.
- Gradle Kotlin DSL.
- JDK 17.
- Android SDK.

Минимальная поддерживаемая версия — Android 8.0 (API 26).

Используйте версии Android SDK и зависимостей, указанные в конфигурации репозитория.

Сборка отладочной версии:

``` bash
./gradlew assembleDebug
```

Запуск модульных тестов:

``` bash
./gradlew testDebugUnitTest
```

Запуск Android Lint:

``` bash
./gradlew lintDebug
```

В Windows вместо `./gradlew` используйте `gradlew.bat`.

Для сборки release-версии требуется действующая конфигурация подписи. Запрещается включать закрытые ключи подписи, учётные данные и пароли в коммиты.

#### Windows

Windows-приложение использует:

- C#.
- .NET 10.
- WinUI 3.
- Windows App SDK.
- Windows SDK.
- xUnit.

Текущая минимальная поддерживаемая версия Windows — Windows 10 версии 2004 (сборка 19041).

Следуйте инструкциям, приведённым в [документации по разработке Windows-версии](<windows/README.md>).

Реализация Windows находится в активной разработке. Наличие функции в Android-версии не означает её наличие в Windows-версии.

### 5\. Структура репозитория

| Каталог | Назначение |
| --- | --- |
| `app/` | Android-приложение и тесты |
| `windows/` | Windows-приложение и тесты |
| `docs/` | Документация проекта |
| `gradle/` | Конфигурация Gradle и каталог версий |
| `scripts/` | Сценарии сборки и проверок |
| `config/` | Конфигурация проекта |
| `cloudflare/` | Связанная инфраструктура Cloudflare |
| `.github/` | GitHub Actions и настройки репозитория |

### 6\. Правила работы с ветками

В репозитории предусмотрены следующие долгоживущие ветки:

- `main`
- `future/windows-version`

Удаление этих веток при очистке репозитория запрещено.

Участникам следует:

1. Создать форк репозитория либо рабочую ветку при наличии соответствующих полномочий.
2. Использовать в качестве исходной ветку, согласованную с сопровождающим проекта.
3. Ограничивать изменения одной конкретной задачей.
4. Использовать информативные названия веток.

Примеры названий:

- `feature/android-improvement`
- `fix/bluetooth-state`
- `docs/update-installation-guide`
- `test/device-owner`

Дополнительно необходимо соблюдать правила, установленные в [AGENTS.md](<AGENTS.md>).

### 7\. Требования к исходному коду

Все изменения должны:

- Соответствовать существующей архитектуре и стилю проекта.
- Обеспечивать читаемость и сопровождаемость кода.
- Исключать необоснованное добавление зависимостей и дублирование кода.
- По возможности сохранять обратную совместимость.
- Корректно обрабатывать ошибки и граничные случаи.
- Сопровождаться соответствующими автоматизированными тестами.
- Предусматривать обновление технической документации при необходимости.
- Сохранять русскую и английскую локализацию.
- Учитывать применимые требования доступности.
- Не включать несвязанные изменения форматирования.

Версии зависимостей Android необходимо по возможности управлять через существующий каталог версий Gradle.

### 8\. Требования безопасности и конфиденциальности

Bluetooth Disable применяет системные ограничения устройства. Изменения механизмов управления устройством и аутентификации требуют особого внимания.

Запрещается:

- Добавлять недокументированные обходы аутентификации или скрытые механизмы получения доступа.
- Внедрять несанкционированный сбор данных, аналитические и рекламные SDK.
- Передавать конфиденциальную информацию пользователей без соответствующего разрешения.
- Ослаблять существующие механизмы аутентификации, шифрования и восстановления доступа без рассмотрения.
- Публиковать учётные данные, закрытые ключи подписи и токены доступа.
- Отключать проверки безопасности ради успешного прохождения сборки или тестов.
- Добавлять недокументированные сетевые запросы.

Изменения разрешений, сетевого доступа, механизмов аутентификации, Device Owner, Cover Mode и аварийного восстановления должны документироваться и проходить проверку.

Потенциально опасные для нормальной работы устройства проверки следует проводить исключительно в разрешённых тестовых средах или на тестовых устройствах.

### 9\. Требования к тестированию

Перед созданием Pull Request необходимо:

- Собрать затрагиваемые компоненты.
- Выполнить соответствующие модульные тесты и статический анализ.
- По возможности добавить регрессионные тесты для исправляемых ошибок.
- Проверить сохранение работоспособности существующих функций.
- По возможности выполнить проверки на соответствующих поддерживаемых версиях операционных систем.
- Указать непроверенные конфигурации и известные ограничения.

Изменения функциональности Android Device Owner необходимо дополнительно проверять на соответствующим образом подготовленных тестовых устройствах или поддерживаемых конфигурациях эмуляторов.

Запрещается заявлять об успешном прохождении тестирования на физических устройствах, если такие проверки фактически не выполнялись.

### 10\. Pull Requests

Каждый Pull Request должен содержать:

- Понятный и информативный заголовок.
- Описание проблемы и предлагаемого решения.
- Ссылки на связанные обращения при наличии.
- Описание затрагиваемых компонентов.
- Результаты тестирования и методы проверки.
- Снимки экрана при существенных визуальных изменениях, если применимо.
- Известные ограничения и незавершённые работы.
- Обновлённую документацию при необходимости.

Используйте информативные сообщения коммитов.

Примеры:

- `fix(android): restore Bluetooth state reporting`
- `feat(windows): improve adapter discovery`
- `docs: update Device Owner instructions`
- `test: add authentication regression tests`

Не объединяйте несвязанные изменения в одном Pull Request.

### 11\. Непрерывная интеграция

Проект использует GitHub Actions для автоматизированных проверок, включая:

- Сборку и тестирование Android.
- Сборку и тестирование Windows.
- Проверки совместимости.
- Статический анализ и Lint.
- Анализ безопасности CodeQL.
- Проверку лицензий.
- Проверку зависимостей и версий.
- Проверку релизов и обновлений.

Перед слиянием изменений соответствующие проверки CI должны быть успешно пройдены.

Запрещается ослаблять или удалять проверки исключительно ради получения успешного результата CI.

### 12\. Релизы и версионирование

Официальные релизы управляются сопровождающим проекта.

Без предварительного согласования запрещается:

- Изменять номера версий приложения.
- Изменять каналы распространения.
- Изменять конфигурации подписи.
- Публиковать релизы и теги.
- Изменять рабочую инфраструктуру обновлений.

### 13\. Лицензирование

Bluetooth Disable распространяется на условиях GNU General Public License версии 3 или более поздней (GPL-3.0-or-later).

Отправляя изменения, участник соглашается распространять свой вклад на условиях применимой лицензии проекта и подтверждает наличие права на его предоставление.

Запрещается включать закрытый исходный код, защищённые материалы или несовместимые сторонние компоненты без соответствующего разрешения.

Подробнее: [LICENSE](<LICENSE>) и [LICENSE-NOTICE](<LICENSE-NOTICE>).

### 14\. Использование искусственного интеллекта

Использование инструментов искусственного интеллекта при разработке допускается.

Участник сохраняет ответственность за:

- Корректность и безопасность предоставляемых изменений.
- Проверку сгенерированного исходного кода.
- Соблюдение лицензионных требований.
- Фактическое выполнение тестирования и проверок.
- Достоверность технической документации.

Код, созданный с помощью искусственного интеллекта, должен соответствовать тем же требованиям, что и код, написанный вручную.

### 15\. Общение и правила поведения

Участникам необходимо придерживаться уважительного, конструктивного и профессионального общения.

Домогательства, дискриминация, личные оскорбления, спам и вредоносные изменения недопустимы.

Сопровождающий проекта вправе запросить доработку или отклонить изменения, противоречащие архитектуре проекта, требованиям безопасности, лицензионным обязательствам или приоритетам разработки.

### 16\. Контакты

- Сайт: https://bluetoothdisable.app
- Репозиторий: https://github.com/alcovaibe/Bluetooth-disabler
- GitHub Issues: https://github.com/alcovaibe/Bluetooth-disabler/issues
- Электронная почта: support@bluetoothdisable.app
