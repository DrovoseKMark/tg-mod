# Сборка TG Mod (exteraGram 13.2.2 + AyuGram + раздел TG)

## Что изменено
- **База:** свежий `exteraGram 13.2.2` (`APP_VERSION_CODE=7303`) с полной поддержкой плагинов eTG (`full` + `plugins-pysdk`, пакеты `com.exteragram.messenger.plugins.*`).
- **Package ID:** `com.tgmod.messenger` (устанавливается рядом с официальным Telegram и exteraGram, не затирая их).
- **Настройки:**
  - В корне настроек и профиля объединены **«Сторонние настройки»** (`MainPreferencesActivity`): внутри собраны категории exteraGram (`Основные`, `Внешний вид`, `Чаты`, `Плагины`, `Другое`) и новый раздел **AyuGram** (`AyuPreferencesActivity`).
  - Ниже добавлен отдельный раздел **«TG»** (`TgPreferencesActivity` + `TgConfig`) под ваши собственные опции.
- **Функции AyuGram (`com.radolyn.ayugram.*`):**
  - Режим призрака (отключение статуса прочтения, онлайн-статуса, индикатора набора, отложенная отправка, чтение до выбранного сообщения).
  - Локальное сохранение удалённых сообщений, медиа и истории правок (Room `ayu-data` + `Saved Attachments` + экран `AyuMessageHistory`).
  - Отключение рекламы (`disableAds`), локальный Telegram Premium (`localPremium`), обход `noforwards` + локальная пересылка `AyuForwarder`, regex-фильтры чатов, keep-alive сервис, пункты призрака и перезапуска в боковом меню.

## Облачная сборка APK через GitHub Actions
1. Инициализируйте/отправьте проект `tg-mod` в свой **приватный или публичный GitHub-репозиторий**.
2. Откройте `Settings -> Secrets and variables -> Actions` в репозитории и добавьте 2 обязательных секрета (получить на https://my.telegram.org):
   - `APP_ID`
   - `APP_HASH`
   *(Опционально можно также задать `SIGNING_KEYSTORE_BASE64`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`, `SIGNING_KEY_STORE_PASSWORD` — если их не указывать, workflow автоматически сгенерирует release-ключ при сборке.)*
3. Запустите workflow **`Build TG Mod APK`** во вкладке **Actions** (доступны `arm64` и универсальный `afat`).
4. После сборки скачайте готовый APK из раздела **Artifacts**.
