# Аудит хранилищ данных

Дата: 2026-12-25 (актуальное состояние после миграции на JSON/SQLite).
Разделы §0–§4 — аудит от 2026-12-23 до миграции; оставлены как история и для описания
найденных проблем. Актуальная раскладка хранилищ описана ниже.

См. также `docs/STORAGE-MODEL.md` — предлагаемая модель данных (`VideoRef`/`VideoCard`/`WatchState`) до выбора SQLite/MapDB/JSON.

## Актуальное состояние (после миграции)

Миграция на JSON/SQLite выполнена. Старые хранилища (`files/app_prefs`,
`files/global_prefs`, `files/yt_service_prefs`, `databases/video_history.db`,
`feed_snapshots`, `*.tsv`, `shared_prefs`) больше не читаются; миграция старых данных не
выполняется.

- `files/userdata/settings/*.json` — пользовательские настройки: `GeneralData`,
  `PlayerData`, `PlayerTweaksData`, `MainUIData`, `SearchData`, `SponsorBlockData`,
  `DataSaverBase`/`DeArrowData`, `SidebarService`, `GlobalPreferences` (`global.json`),
  `MediaServiceData` (`media_service.json`), `VotData` (`vot.json`), `CastPrefs`,
  `SabrSourcePreference`, `FontMode`, `ThemeMode`, `PlayerGesturePrefs`.
  Формат — Gson с `@Expose`/`@SerializedName`/`@Keep`, запись атомарная (`.tmp` → rename),
  битый/несовместимый JSON сбрасывается в значения по умолчанию.
- `files/userdata/db/*.db` — SQLite пользовательских данных: `library.db`
  (`LibraryDatabase`: поисковые теги, заблокированные каналы, группы каналов и плейлистов;
  name-only блокировки хранятся под синтетическим ключом `name-only:<имя>` и читаются как
  `channelId = null`) и `video_history.db` (`VideoStateDatabase`). Все базы создаются через
  `SqliteStore` и регистрируются в `DatabaseRegistry`; при смене версии схема
  пересоздаётся без миграций.
- `files/secure/accounts.json` — единственный файл секретов. Конверт
  `{schema, is_encrypted, data:{passwords, youtubeAccounts, oauth2Accounts, authToken, vot}}`.
  `SecureJson` пишет атомарно и зеркалит успешную запись в `accounts.json.bak`; при битом
  основном файле чтение и следующая запись идут из `.bak` (main восстанавливается), битые
  копии сохраняются как `*.corrupt`. Если биты обе копии — создаётся свежий пустой конверт,
  приложение остаётся работоспособным (пользователь перелогинивается). Пока файл хранится
  в открытом виде (`is_encrypted: false`), шифрование не реализовано.
- `files/downloads/` — `registry.db` и файлы загрузок; в бэкап не входят.
- `cacheDir/cache.db` — `CacheDatabase` (снапшоты лент, аватары каналов, KV: флаг прогрева,
  seed-оценки битрейта, вердикты `MediaPathRouting`, snapshot'ы bot-wall/identity).
  Ошибки SQLite логируются и не роняют приложение; записи KV с главного потока вынесены
  в общий фоновый writer (`putValueAsync`/`putLongValueAsync`/`removeValueAsync`), парные
  изменения `MediaPathRouting` применяются одной транзакцией.
- Ручной бэкап/восстановление (`BackupAndRestoreManager` / `BackupAndRestoreHelper`):
  копируется только `files/userdata/`, корень zip — `userdata/`. `files/secure`,
  `files/downloads`, кэши и `shared_prefs` исключены. Перед копированием сбрасываются
  отложенные записи (`DatabaseRegistry.flushDeferredWrites`), базы закрываются под
  эксклюзивным gate (`beginExclusiveAccess` → `closeAll`), после — `reopenAll` →
  `endExclusiveAccess`. Бэкап и восстановление выполняются в фоновом потоке. Старые
  zip-раскладки (`data/`, произвольный корень) намеренно не восстанавливаются.
- Android Auto Backup (`backup_rules.xml`, `data_extraction_rules.xml`) описывает ту же
  раскладку `files/userdata/`.

Основные фоновые пути: `SessionWarmup.init` читает флаг прогрева в фоновом потоке и пишет
его через async KV; `Media3SourceFactory.warmUp` подгружает seed-оценки битрейта в фоне;
`BlockedChannelData` и группы каналов/плейлистов пишут в SQLite через
`DatabaseRegistry.executeDeferredWrite`; `Utils.persistDataAsync` используется в
`onTrimMemory(UI_HIDDEN)` вместо синхронного flush на главном потоке.

## 0. Что изменилось после удаления ТВ-кода

- Удалены ТВ-хранилища:
  - `RemoteControlData` (`files/app_prefs/device_link_data` — настройки приёмника пульта, remote history и последнее пультовое видео);
  - `NetworkData` (`files/app_prefs/NetworkData` — переключатель Conscrypt).
  На старых установках эти файлы могут остаться, но код их больше не читает и не пишет.
- Удалён `SharedPreferencesHelper` — мёртвая Java-сериализация (`ObjectOutputStream`/`ObjectInputStream`) для `SharedPreferences`; также удалён неиспользуемый `CacheHelpers` (обёртка над `DiskLruCache`).
- Полностью удалён режим «отдельные настройки для каждого аккаунта» (`multi_profiles`): `AppPrefs.isMultiProfilesEnabled/enableMultiProfiles`, профильные ключи настроек и переключатель в настройках телефона удалены. `GeneralData`, `PlayerData`, `PlayerTweaksData`, `MainUIData`, `BlockedChannelData` теперь всегда хранятся одним комплектом (`files/app_prefs/<key>`); `ProfileChangeListener` у них убран. `SearchData` и раньше был общим. Миграции нет — приложение ещё не релизилось, старые `<account>_*` файлы просто игнорируются.
- В позиционных блобах `GeneralData`, `PlayerData`, `PlayerTweaksData` удалённые ТВ-поля заменены на `null`-заглушки, чтобы не сдвигать индексы остальных слотов:
  - `GeneralData`: screensaver (слоты 26, 36, 44) и alt app icon (38);
  - `PlayerData`: AFR (16–18, 45), double refresh rate (35), skip 24 rate (44);
  - `PlayerTweaksData`: screen-off (32, 33, 37, 38).
- `PhoneOnlyPrefs` на телефоне при старте и смене аккаунта перезаписывает часть ТВ-настроек значениями по умолчанию и очищает пароли (аккаунтов, настроек и мастер-пароль); при чтении этих блобов это надо учитывать.
- Остальные хранилища ниже по-прежнему актуальны; ссылки на строки обновлены под текущий код.

## 1. Локальная история уже переведена на SQLite

Старое хранение истории (`app_prefs/<profile>_state_updater_data`, строка через `&si;`/`&sf;`) удалено. Миграция старых данных не выполняется: старые файлы просто игнорируются.

- Новый класс: `common/src/main/java/com/liskovsoft/smartyoutubetv2/common/app/models/playback/service/VideoStateDatabase.java`
- Файл БД: `/data/user/0/io.github.dimzon.arc/databases/video_history.db`
- Таблицы:
  - `video_states` — `profile`, `ord`, `identity`, поля `Video`, `position_ms`, `duration_ms`, `speed`, `timestamp`;
  - `history_meta` — `profile`, `is_history_broken`.
- Версия схемы: 1. При несовпадении версии таблицы пересоздаются (`DROP` + `CREATE`), без миграций.
- Запись снапшота выполняется одной транзакцией с заменой строк текущего профиля.
- `VideoStateService` читает/пишет только через `VideoStateDatabase`:
  - профиль берётся из `AppPrefs.getProfileName()`, пустой профиль нормализуется в `anonymous`;
  - `timestamp` состояния теперь сохраняется;
  - старые методы `AppPrefs.getStateUpdaterData()` / `setStateUpdaterData()` и константа `STATE_UPDATER_DATA` удалены.
- Добавлены тесты:
  - `VideoStateDatabaseTest` — round-trip полей, изоляция профилей, замена снимка;
  - `VideoStateServiceSqliteTest` — сохранение через сервис и восстановление после пересоздания сервиса.
- Проверка:
  - целевые тесты `common` (`VideoStateDatabaseTest`, `VideoStateServiceSqliteTest`, `VideoStateRestoreTest`, `VideoStateController*Test`, `VideoGroupProgressTest`) — проходят;
  - `:smarttubetv:assembleStmobileDebug` и `:smarttubetv:assembleStmobileRelease` — собираются.

Важно: встроенный Backup & Restore (`BackupAndRestoreManager`) копирует только разрешённые `shared_prefs` (`Utils.BACKUP_PREFS`, без sign-in файлов) и `files/{app_prefs,global_prefs,yt_service_prefs}`; телефонные `newtube_*` prefs в ручной zip не входят. Новый файл в `databases/` в пользовательский zip тоже не попадает (но попадает в Android Auto Backup, так как `allowBackup=true` и базы не исключены). Если история должна входить в пользовательский бэкап, нужно отдельно добавить поддержку `databases` с учётом журналов SQLite.

## 2. Аудит остальных хранилищ

### 2.1. Главная проблема: позиционные блобы через `Helpers.mergeData/splitData`

Формат: `%OB%` между слотами, `%AR%` для массивов, `%PR%` для пар, `&vi;`/`&si;`/`&sgi;`/`&ci;` для вложенных объектов. Реализация — `SharedModules/sharedutils/.../helpers/Helpers.java:1508-1602`.

Проблемы:

- нет экранирования: если строка (название видео, имя канала, пароль, URL, поисковый запрос) содержит разделитель, запись ломается;
- позиционные индексы и пустые слоты-заглушки требуют ручной обратной совместимости;
- любое изменение перезаписывает весь блоб;
- `Helpers.parseStr` превращает строку `"null"` в `null`.

Крупнейшие потребители:

| Файл | Что хранит | Формат |
|---|---|---|
| `common/.../prefs/GeneralData.java:543,629` | ~73 позиционных слота настроек + списки `Video` (`mOldPinnedItems`, `mPendingStreams`, `mSelectedItems`), map `mPlaylistOrder`; удалённые screensaver/alt icon — `null`-заглушки | `%OB%` + вложенные `%AR%`/`%PR%`/`&vi;` |
| `common/.../prefs/PlayerData.java:822,911` | ~63 слота: форматы, субтитры, скорости по каналам, языки; удалённые AFR/double refresh/skip24 — `null`-заглушки | `%OB%` + `%AR%` + `&vi;` |
| `common/.../prefs/PlayerTweaksData.java:668,746` | ~62 слота настроек плеера; удалённые screen-off поля — `null`-заглушки | `%OB%` |
| `common/.../prefs/MainUIData.java:469,536` | ~24 слота UI, порядок меню | `%OB%` + `%AR%` |
| `common/.../prefs/SearchData.java:151,172` | ~12 слотов поиска | `%OB%` |
| `common/.../prefs/SponsorBlockData.java:248,312` | настройки + три вложенных массива | `%OB%` + `%AR%` |
| `common/.../prefs/BlockedChannelData.java:174,205` | список заблокированных каналов | `%OB%` + `&vi;` |
| `common/.../prefs/AccountsData.java:119,135` | пароли аккаунтов в открытом виде (на телефоне очищаются `PhoneOnlyPrefs`) | `%OB%` + `&vi;` |
| `common/.../prefs/common/DataSaverBase.java:94,116` | generic-настройки (`DeArrowData`) как массив по индексам | `%OB%` |
| `common/.../app/presenters/service/SidebarService.java:325,358` | закреплённые `Video`, включённые разделы и порядок для нижней навигации/вкладки «Вы», boot section | `%OB%` + `&vi;` |
| `common/.../prefs/AppPrefs.java:64-87` + `channel_group_data`/`sidebar_data` | `getProfileData` — общие настройки; устаревшие `channel_group_data`/`sidebar_data` тоже общие (привязка к аккаунту удалена) | `%OB%` |

`RemoteControlData` (`device_link_data`) и `NetworkData` удалены вместе с ТВ-кодом (см. §0). Настройки и данные нижней навигации/«You» (`sidebar_data`, `channel_group_data`) больше не профилируются по аккаунту; по аккаунту остаются только `MediaServicePrefs` и история в SQLite.

### 2.2. Профильные данные, аккаунты и токены

`MediaServicePrefs.kt` (`files/yt_service_prefs/<profile>_<key>`) использует те же блобы:

- `ChannelGroupServiceImpl.kt:237,248` — группы каналов (`ItemGroupImpl` → `&sgi;`/`&sga;` → `ItemImpl` → `&ci;`);
- `PlaylistGroupServiceImpl.kt:92,107` — группы плейлистов;
- `SearchTagStorage.kt:55,63` — история поисковых тегов;
- `NotificationStorage.kt` — legacy-поля с однократной конвертацией.

Аккаунты и токены:

- `YouTubeAccount.java:39,74`, `GoogleAccount.java:40,72` — аккаунты и **refresh token’ы** сериализуются `mergeData`/`mergeArray` в `files/global_prefs/media_service_account_data` и `oauth2_account_data`; токены лежат открытым текстом;
- `YouTubeSignInService.java:142,179` — `AuthTokenCache.xml` хранит `Authorization`, время и refresh token строкой через `|-|`;
- `MediaServiceData.java:294,333,347,360` — 26 позиционных слотов + отдельный `MediaServiceCache.xml` ещё на 12 слотов; внутри вложенные самодельные форматы `AppInfoCached` (`%aic%`), `PlayerDataCached` (`%pdc%`), `ClientDataCached` (`%cdc%`), `PoTokenResponse` (`%pot%`), `NSigData` (`%nsd%`), `PlayerExtractorCache` (`%FIELD%`).

### 2.3. Самодельные файлы вместо JSON/SQLite

- `smarttubetv/.../ui/common/FeedCache.java:203,239` — `files/feed_snapshots/<sectionId>.snap`: `Helpers.mergeList(videos)` (`Video.toString` через `%AR%`, внутри `&vi;`-формат из 23 полей, `Video.java:420,523`); запись атомарная (`<id>.tmp` + `rename`), но формат самодельный.
- `smarttubetv/.../ui/common/ChannelAvatars.java:73-74,470-570` — `files/channel_avatars.tsv` и `files/video_channels.tsv`, ручной разбор `split("\t", -1)`, без экранирования, полная перезапись файлов (через `.tmp` + `rename`).
- `smarttubetv/.../downloads/DownloadOptions.java:239-270` — `.id`-сайдкар рядом с аудио-партом; это осознанный crash-safe маркер, не основная проблема.

`SharedPreferencesHelper.java` (Java-сериализация `SharedPreferences`) удалён вместе с ТВ-кодом.

### 2.4. Проблемы `SharedPreferencesBase`

`SharedPreferencesBase.java:146-166`:

- каждый `getData`/`setData` — отдельный файл в `files/<prefsDir>/<key>`;
- запись идёт через `FileHelpers.stringToFile` → `FileOutputStream` без temp+rename: при падении процесса можно получить обрезанный файл;
- при чтении есть ленивая миграция из XML в файл;
- версии формата/валидации нет, `parseStr` превращает строку `"null"` в `null`.

## 3. Что уже сделано нормально

Эти места не требуют срочного вмешательства:

- `VideoStateDatabase` / `VideoStateService` — SQLite `video_history.db`, схема v1, транзакционная замена снапшота (см. §1);
- `DownloadRegistry` / `DownloadItem` — стандартный `org.json.JSONObject` + temp-файл + rename + фоновый writer (`smarttubetv/.../downloads/DownloadRegistry.java:206,245,262`);
- `CacheService` nsigsolver — JSON-конверт с `schema`/`key` + `AtomicFile` (`MediaServiceCore/.../app/nsigsolver/common/CacheService.kt:36,56`);
- `PlaybackIdentityBook`, `EmbedIdentityPersistence`, `PlaybackWallMemory` — JSON через Gson с версией и валидацией;
- `AppUpdates` — JSON в `SharedPreferences`;
- `ThemeMode` / `FontMode` / `SessionWarmup` / сетевые битрейты (`newtube_network.xml`, теперь только оценки битрейта) — мелкие скалярные `SharedPreferences`;
- диагностические логи — обычные текстовые файлы.

## 4. Рекомендуемый порядок изменений

1. **Аккаунты и токены** — убрать открытый текст и `mergeData`; JSON-схема + шифрованное хранилище (или хотя бы `EncryptedSharedPreferences`/Keystore с явной политикой бэкапа).
2. **`GeneralData`, `PlayerData`, `PlayerTweaksData`, `MainUIData`, `SearchData`, `SponsorBlockData`** — Gson DTO с версией схемы и атомарной записью (`temp` + rename). Удалённые вместе с ТВ-кодом поля (AFR, screensaver, screen-off, alt icon) и per-account настройки переносить не нужно — в текущих блобах это `null`-заглушки, нужные только для сохранения индексов.
3. **`MediaServiceData` и extractor-кэши** — стандартный JSON с версией вместо вложенных `%aic%`/`%pdc%`/`%nsd%`/`%pot%`.
4. **Списки/коллекции** (`channel groups`, `playlist groups`, `blocked channels`, `sidebar pinned`, `search tags`) — JSON или SQLite; группы каналов/плейлистов удобнее в SQLite, небольшие списки можно оставить в JSON.
5. **`FeedCache` и `ChannelAvatars`** — кандидаты на SQLite: ключ раздела/канала, строки, LRU/TTL, без перезаписи всего файла и без разделителей.
