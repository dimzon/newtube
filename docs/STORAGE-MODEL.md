# Модель данных хранилищ NewTube

Дата: 2026-12-23.

Связанный документ: `docs/STORAGE-AUDIT.md`.

Перед выбором конкретного хранилища (SQLite / MapDB / JSON) и перед изменением форматов нужно зафиксировать модель данных. Ориентир — SmartRuTube (`C:\work\smartrutube`, проверено 2026-12-23): там данные уже разделены на ссылки/ID, карточки-сущности, пользовательское состояние и runtime-модель UI.

## 1. Как устроено в SmartRuTube

### 1.1. Списки хранят только ID/ссылки

- `LocalPlaylistsStore` (`local_playlists_data.json`) хранит в локальных плейлистах только `videoId`, без метаданных карточек; метаданные лежат в `MediaCardCache`.
- `LocalIdListService` / `TimestampedIdStore` — универсальное хранилище «id + timestamp» для Watch Later, подписанных каналов, серверных плейлистов и истории поиска.
- `SidebarService.PinnedRef` — тонкая модель для закреплённых разделов/каналов/плейлистов (id, sectionId, title, videoId, playlistId/index/params, channelId, channelGroupId, cardImageUrl, bgImageUrl, itemType). Названия фиксированных разделов не сохраняются, а берутся из ресурсов при восстановлении.
- `GeneralData.SelectedRef` — хранит только `videoId`; карточка при чтении подтягивается через `CardEnricher`.
- `ChannelPrefsStore` хранит только флаги канала (blocked / not recommended / hide in subscriptions), отдельно от отображаемых метаданных канала.

### 1.2. Карточки — отдельный слой сущностей

В `cache-db` лежат отдельные persistent-кэши по типам сущностей:

- `MediaCardCache` → `RuTubeVideoItem` по `videoId`;
- `ChannelCardCache` → `ChannelCard` (channelId, name, avatarUrl, updatedAt) по `channelId`;
- `PlaylistCardCache` → `RuTubePlaylistItem` по `playlistId`.

Карточки — производные/перестраиваемые данные: их можно удалить и получить заново из API. Пользовательские флаги и списки в этих кэшах не лежат.

### 1.3. Энричеры — граница «ID → карточка → UI»

- `CardEnricher.enrichObserve(ids)`: читает свежие карточки из `MediaCardCache`, недостающие/протухшие догружает с API (до 4 параллельно), пишет обратно в кэш и конвертирует через `RuTubeMediaItem.from(item)` в `MediaItem`.
- `ChannelCardEnricher` и `PlaylistCardEnricher` делают то же для каналов и плейлистов.
- Поведение кэша: `fresh`/`failed` TTL, постоянные ошибки (404/403/401) помечаются `markFailed`, при ошибке может вернуться stale-карточка. Есть batch-запись из фидов (`putAll` / `putAllAuthors`) с отложенным фоновым flush, дедупликация и сохранение порядка.
- UI-модели не хранятся: `RuTubeMediaItem` — адаптер `RuTubeVideoItem` → `MediaItem`, а `Video.from(MediaItem)` собирает runtime `Video` на лету.

### 1.4. Хранилища и жизненный цикл

- Настройки — Gson JSON (`@SerializedName`/`@Expose`) поверх `SharedPreferencesBase`: отдельный файл на ключ (`.txt` для скаляров, `.json` для документов), атомарная запись (`temp` + `rename`), кэш в памяти по абсолютному пути, `invalidateAllCaches()` после restore.
- Коллекции и кэши — MapDB (`HTreeMap` + `BTreeMap`-индекс по timestamp), с версией формата в `meta`, пересозданием битого файла, удалением `.wal`, fallback в memoryDB и suspend/resume на время backup/restore.
- Каталоги разделены: `config/` (глобальный конфиг и токены), `user-config-*`/`local-user-config/` (UI-настройки), `user-db-*`/`local-user-db/` (пользовательские данные), `cache-db/` (перестраиваемые кэши). Для NewTube после удаления per-account настроек это можно свести к `config/` + `collections/` + `cache/`.

## 2. Что не так с текущей моделью NewTube

`common/.../models/data/Video.java` сейчас смешивает в одном объекте:

- ссылку на контент (`videoId`, `playlistId`, `playlistParams`, `channelId`, `reloadPageKey`);
- отображаемую карточку (`title`, `cardImageUrl`, `bgImageUrl`, `previewUrl`, `secondTitle`, `metadataTitle`, `badge`, `isLive`, `isShorts`);
- пользовательское состояние (`percentWatched`, `isSubscribed`, `channelGroupId`);
- runtime/UI-поля (`mediaItem`, `nextMediaItem`, `playlistInfo`, `group`, `startTimeMs`, `clickTrackingParams`, `isChapter`, `fromQueue` и т.д.).

Из-за этого `Video.toString()` с 23 позиционными полями используется как формат хранения, а `%OB%`/`&vi;`-блобы становятся хрупкими: любое изменение UI-поля или форматированной строки меняет хранимый формат. `percentWatched` и подписи (`secondTitle`/`metadataSecondTitle`) дублируют пользовательское состояние и вычисляемые значения.

## 3. Предлагаемая модель NewTube (зафиксировать до выбора БД)

### 3.1. Ссылки (`ref`) — то, что лежит в списках

- `VideoRef`: `videoId`, `playlistId`, `playlistIndex`, `playlistParams`, `channelId`, `reloadPageKey`, при необходимости `itemType`/`sectionId`.
- `PinnedRef`: тонкая ссылка для закреплённых разделов/каналов/плейлистов (аналогично SmartRuTube), без хранения форматированных подписей.
- `PlaylistRef` (если нужен отдельный тип): `playlistId`, `channelId`, `playlistParams`.

Списки (очередь, закреплённые элементы, элементы локальных плейлистов, история поиска) хранят только ref/ID + порядок/время.

### 3.2. Карточки — нормализованные сущности по ключу

- `VideoCard` (`videoId` PK): заголовок, `channelId`, имя канала, thumbnail URL, длительность, дата публикации, флаги live/upcoming/shorts/audio, при необходимости badge/метаданные. Форматированные строки («5 лет назад», «1,2 млн просмотров», длительность `12:34`) не хранить — вычислять в UI.
- `ChannelCard` (`channelId` PK): имя, аватар, при необходимости число подписчиков/описание.
- `PlaylistCard` (`playlistId` PK): заголовок, автор/канал, thumbnail, количество видео, дата обновления.
- Служебные поля кэша у карточки: `updatedAt`/`fetchedAt`, `failedAt` (или отдельная таблица/поле метаданных), версия формата.

### 3.3. Пользовательское состояние — отдельно от карточек

- История/позиции: `videoId`, `positionMs`, `durationMs`, `speed`, `timestamp` (уже есть в `video_history.db`; при необходимости добавить `origin`, если появится синк с сервером).
- Флаги каналов: `channelId` + битовая маска (blocked / not interested / hide in subscriptions и т.п.).
- Закреплённые элементы и порядок разделов: `PinnedRef` + `bootSectionId` + флаг секции настроек.
- Локальные плейлисты: заголовок/метаданные плейлиста + элементы `(playlistId, videoId, ord, addedAt)` (без дублирования карточки видео).
- Поисковые теги: `tag`, `usedAt`/порядок.
- `percentWatched` вычисляется из `positionMs`/`durationMs` (или из истории), а не хранится в карточке.

### 3.4. UI-модель — только runtime

`Video` остаётся UI-моделью и собирается на лету из `VideoRef` + `VideoCard` + пользовательского состояния + `MediaItem`-адаптера. В хранилище `Video` не сериализуется.

## 4. Что решить до выбора SQLite/MapDB

1. Точные границы сущностей: видео, канал, плейлист, группа каналов, группа плейлистов, TV-канал (если останется).
2. Какие поля вычисляются на лету и не хранятся: форматированные даты/просмотры/длительность, `secondTitle`/`metadataSecondTitle`, `bgImageUrl` при совпадении с thumbnail, `percentWatched`, локализованные названия разделов.
3. Хранить ли сырой API-DTO или доменный `VideoCard`: предпочтительно доменный, чтобы изменение полей InnerTube не ломало сохранённые карточки.
4. Политика свежести: TTL успеха, TTL ошибки, поведение при сетевой ошибке (stale-карточка или пропуск), какие ошибки считать постоянными (404/403/401).
5. Разделение на перестраиваемый кэш и пользовательские данные: карточки и фиды можно чистить целиком; историю, флаги, плейлисты и пины — нельзя.
6. Scope: после удаления per-account настроек настройки общие; историю и `MediaServicePrefs` (группы/теги/уведомления) нужно либо оставить per-account (добавив account/profile в ключ), либо также сделать общими — решить отдельно.
7. Только после этого выбирать backend:
   - настройки — Gson JSON с атомарной записью;
   - карточки/коллекции/кэш/история — SQLite (проще для NewTube: уже есть `video_history.db`, не нужен vendored MapDB-jar);
   - MapDB — только если сознательно переносим готовые паттерны из SmartRuTube; в любом случае модель `VideoRef`/`VideoCard`/`WatchState` от выбора backend не зависит.
