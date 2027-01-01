# Cover Mode recovery authentication / Аутентификация восстановления Cover Mode

## English

All four Cover Modes share a lifecycle-bound recovery flow. The system prompt alone is not authorization: the application must complete an encryption operation on a fresh authentication-bound AES-256-GCM key in Android Keystore, using a one-shot random challenge. On the biometric path the returned cipher must match the pending operation. A missing, substituted, failed or stale operation must not enable the separate reset confirmation.

- **Android 11+ (API 30+):** auth-per-use key, strong biometric or device credential, supplied as a CryptoObject to the system prompt. No timed key fallback.
- **Android 8–10 (API 26–29):** strong biometric with a per-operation key, or explicit system PIN/pattern/password confirmation with a separate five-second credential-bound key. Prior to launching credential confirmation the key must be unusable; a recent device unlock may require waiting briefly before attempting recovery again. The legacy API cannot bind a PIN operation to an individual CryptoObject. The explicit system result, prior unauthorized state and subsequent Keystore operation are required together. Weak biometrics are not accepted as a standalone method.
- **All versions:** no application-owned PIN prompt, unprotected key, callback-only success, or automatic fallback to weak authentication. An error, cancellation, unavailable authentication, invalidated key, missing proof or Activity destruction fails closed. Ephemeral keys are deleted on completion; stale keys in this dedicated namespace are swept on the next process's first attempt.
- The existing user confirmation and mode-specific recovery manager remain necessary; no change to stored user data or regular Cover Mode access secrets.

This hardens local authentication against callback-only spoofing; it does not claim resistance to arbitrary code execution inside a fully compromised process or device. Android Keystore enforcement and authenticator availability depend on the device. The legacy credential path has the platform's unavoidable short authorization window, not per-operation PIN binding.

### Verification

Automated tests cover one-shot challenge consumption, invalid/missing/substituted ciphers, cancellation, invalid output, SDK authenticator routing, and rejection of unauthenticated per-use encryption. On a device without enrolled credentials the instrumentation negative test may fail closed at key creation. Existing recovery manager tests retain cancellation, stale attempt, mode change and separate confirmation checks.

Before release, manually verify on secure test devices: API 26–29 (strong fingerprint if available and PIN/pattern/password, cancellation, expired or already-authorized credential window) and API 30+ (strong biometric and credential with CryptoObject, cancellation, key invalidation and background/recreation), for each Cover Mode. Verify that success shows reset confirmation once, cancellation preserves the cover and data, no-auth devices cannot reset, and repeated attempts do not reuse keys. Run CodeQL and full Android CI; a green build alone does not demonstrate positive system-authentication behavior.

## Русский

Все четыре режима используют общий механизм аварийного восстановления. Результат системного диалога сам по себе не даёт разрешения: обязательно успешное шифрование одноразового случайного значения новым ключом AES-256-GCM из Android Keystore, требующим аутентификации. При биометрии проверяется соответствие возвращённого Cipher начатой операции.

- **Android 11 и новее:** одноразовая криптографическая операция со строгой биометрией или системным PIN/графическим ключом/паролем через CryptoObject; без резервного механизма с временным ключом.
- **Android 8–10:** строгая биометрия с ключом для отдельной операции или отдельное системное подтверждение учётных данных с ключом, действующим пять секунд. Перед диалогом ключ обязан быть недоступен. Если устройство только что разблокировано, может потребоваться немного подождать. Старый API не поддерживает привязку PIN к отдельному CryptoObject. Требуются результат системного диалога, исходная недоступность ключа и успешная криптографическая операция после подтверждения. Слабая биометрия не используется как самостоятельный способ.
- **Все версии:** нет собственного диалога PIN, незащищённого ключа, разрешения только по callback или автоматического перехода к слабой аутентификации. Отмена, ошибки, закрытие Activity, недействительный ключ либо отсутствие доказательства запрещают восстановление. Временный ключ удаляется после попытки; оставшиеся ключи этого отдельного пространства имён очищаются при первой попытке в новом процессе.
- Отдельное подтверждение сброса и контроль состояния режима остаются обязательными; обычные секреты доступа и пользовательские данные не изменяются.

Это усиливает локальную аутентификацию, но не гарантирует защиту при полном компрометировании устройства или процесса. Старый способ через системный PIN использует неизбежное короткое окно авторизации Android, а не криптографическую привязку PIN к одной операции.

Автотесты проверяют одноразовость, ошибочные результаты, отмену, выбор механизмов по API и невозможность шифрования без аутентификации. До релиза нужны ручные положительные тесты обоих сценариев на защищённых устройствах Android 8–10 и 11+, во всех четырёх Cover Mode, а также CodeQL и полная матрица CI. Зелёная сборка сама по себе не подтверждает успешную системную аутентификацию на реальном устройстве.
