# Как выпустить релиз ТрубаДурь (NewTube)

Инструкция для агента. Выполняй шаги по порядку и не пропускай проверки.

- **Сайт приложения:** <https://dimzon.github.io/newtube/>
  (страницы: `/download/`, `/trust/`, `/faq/`; исходники — `website/`, публикуется через GitHub Pages).
- **Репозиторий:** <https://github.com/dimzon/newtube>
- **Релизы:** <https://github.com/dimzon/newtube/releases> (последний: `/releases/latest`)
- **Workflow релиза:** `.github/workflows/release.yml` (GitHub Actions собирает и подписывает APK по тегу).

## Главные правила

1. Релизный APK **собирается только в GitHub Actions из тега** `vX.Y.Z`. Не загружай в GitHub Release APK,
   собранный локально, и не заменяй ассеты опубликованного релиза.
2. Один APK на релиз: `NewTube_<version>.apk` (архитектурно-независимый) плюс `SHA256SUMS`.
3. Тег, `versionName` и `versionCode` обязаны совпадать:
   - тег: `vX.Y.Z` (ровно три числа, без суффиксов);
   - `versionName` в `smarttubetv/build.gradle` (блок `productFlavors.stmobile`): `X.Y.Z`;
   - `versionCode`: `X * 10000 + Y * 100 + Z` (например `1.0.1` → `10001`, `1.2.3` → `10203`).
   In-app апдейтерер выводит `versionCode` из тега и проверяет его у скачанного APK. Если не совпадёт,
   обновление внутри приложения не установится.
4. Публикация релиза (`--draft=false`) необратима. Публикуй только по явному запросу пользователя
   выпустить релиз и только после всех проверок ниже. После публикации тег не двигать; исправления —
   только новым патч-релизом.
5. Никогда не коммить `keystore.properties`, `*.jks` и другие секреты. Не обходи проверку сертификата
   в `release.yml` и не отключай R8 (`-dontobfuscate` / `-ignorewarnings` запрещены).
6. На тестовых устройствах не делай `adb uninstall` (потеря данных и входа). Обновляй только `adb install -r`
   и всегда указывай устройство через `adb -s <serial>`.

## 1. Окружение

- Нужны: Git, GitHub CLI (`gh`) с доступом к `dimzon/newtube`, JDK 17+ (CI использует JDK 21),
  Android SDK с платформой 37 и build-tools.
- На текущей машине (Windows):
  ```powershell
  $env:ANDROID_HOME = "C:\Work\tools\androidsdk"
  $adb = "C:\Work\tools\androidsdk\platform-tools\adb.exe"
  ```
  Gradle можно запускать с `--offline`, если зависимости уже в кэше. Переменные `$adb` и `$bt`
  задавай заново в каждом новом сеансе PowerShell (или используй полные пути).
- Подмодули: `SharedModules` и `MediaServiceCore` (их ветки — `master`, основной репозиторий — `main`).
  Коммиты в подмодулях и основной репозиторий пушатся отдельно; CI релиза клонирует сабмодули по
  записанным в main gitlink-хешам.
- Секреты GitHub (настраивает владелец, агенту их не видно):
  - окружение `release`: `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`,
    `RELEASE_KEY_PASSWORD`;
  - `VIRUS_TOTAL_API_KEY` (для `virustotal_scan.yml`);
  - `DISCORD_RELEASES_WEBHOOK` (для `discord.yml`).
- Ожидаемый сертификат подписи (SHA-256):
  `65:60:c4:77:73:72:38:08:3f:df:12:9b:66:f4:9f:6f:1d:3d:f3:b7:c3:a1:a9:71:50:ef:30:00:bd:06:c3:fb`
  (в `release.yml` записан без двоеточий: `6560c477...c3fb`). Если workflow сообщает о другом
  сертификате — остановись и сообщи пользователю, не публикуй релиз.

## 2. Поднять версию

1. Прочитай актуальные `versionCode` и `versionName` в `smarttubetv/build.gradle`, в блоке
   `productFlavors { stmobile { ... } }` (не в `defaultConfig`: там старые числа форка SmartTube).
2. Выбери новую версию `X.Y.Z` (обычно патч `+1` для исправлений, минор — для новых возможностей).
3. Обнови в блоке `stmobile`:
   ```groovy
   versionCode 10001
   versionName "1.0.1"
   ```
   Проверь формулу: `X*10000 + Y*100 + Z`.
4. Убедись, что тег `vX.Y.Z` ещё не существует (ни локально, ни на remote):
   ```powershell
   git tag --list "vX.Y.Z"
   git ls-remote --tags origin "refs/tags/vX.Y.Z"
   ```
   Оба вывода должны быть пустыми.

## 3. Документация, changelog и сайт (до тега)

- `CHANGELOG.md`: добавь сверху секцию `## X.Y.Z — YYYY-MM-DD — <Edition>` с пользовательскими
  изменениями (в стиле существующих записей).
- `docs/releases/X.Y.Z.md`: опиши изменения (коммиты/PR), что проверено тестами и что проверено на
  реальном устройстве. На эту папку ссылается страница сайта `/trust/`, поэтому файл нужен в релизе.
- Если изменились возможности, цифры, ссылки или тексты — обнови `README.md` и/или `website/src/pages/ru/*.html`
  по правилам из `website/README.md`. Версию, дату, размер APK и ссылку на скачивание сайт берёт из
  GitHub API автоматически после публикации релиза, вручную их на сайте вписывать не нужно.
- Проверь сайт локально (исходники — `website/`):
  ```powershell
  python3 website/build.py --offline    # собирает website/_site/
  ```
- Подготовь текст заметок к GitHub Release (можно в `$env:TEMP\notes-X.Y.Z.md`). В нём обязательно
  должен быть раздел с заголовком ровно `### What's new` и списком пунктов: его читают in-app
  апдейтерер (лист «Что нового») и `tools/discord_release.py` для анонса в Discord.

## 4. Локальные тесты и сборка

```powershell
python3 tools/check_translations.py

$env:ANDROID_HOME = "C:\Work\tools\androidsdk"
.\gradlew.bat :sharedutils:testDebugUnitTest :common:testDebugUnitTest :smarttubetv:testStmobileDebugUnitTest --offline
.\gradlew.bat :smarttubetv:assembleStmobileDebug :smarttubetv:assembleStmobileRelease --offline
```

- Для затронутых изменений в `youtubeapi` запускай точечные тесты, например:
  `.\gradlew.bat :youtubeapi:testDebugUnitTest --tests "com.liskovsoft.youtubeapi.service.internal.MediaServiceDataJsonTest" --offline`.
  Полный `:youtubeapi:testDebugUnitTest` содержит живые сетевые/auth-тесты (`Token is null`,
  `AuthError: invalid_request`) и офлайн падает не по вине изменений.
- Если менялись JSON/DTO-модели, `proguard-rules.pro`, reflection или `@JavascriptInterface` — обязательно
  собери release и проверь **release APK** на устройстве (R8-ошибки не видны в debug).
- Локальный release подписывается, только если в корне есть игнорируемый git `keystore.properties`.
  Проверь сертификат:
  ```powershell
  $bt = Get-ChildItem "$env:ANDROID_HOME\build-tools" -Directory | Sort-Object { [version]$_.Name } | Select-Object -Last 1
  & "$($bt.FullName)\apksigner.bat" verify --print-certs "smarttubetv\build\outputs\renamed_apks\stmobileRelease\NewTube_1.0.1.apk"
  ```
  SHA-256 сертификата должен совпасть с отпечатком из раздела 1.

## 5. Проверка на устройстве

```powershell
& $adb devices
& $adb -s 13809705AB002114 install -r "smarttubetv\build\outputs\renamed_apks\stmobileRelease\NewTube_1.0.1.apk"
& $adb -s 13809705AB002114 shell am force-stop io.github.dimzon.arc
& $adb -s 13809705AB002114 shell monkey -p io.github.dimzon.arc -c android.intent.category.LAUNCHER 1
Start-Sleep -Seconds 10
& $adb -s 13809705AB002114 shell pidof io.github.dimzon.arc
& $adb -s 13809705AB002114 logcat -d -b crash -t 80
```

- Проверь, что процесс жив и в crash-буфере нет падений; открой основные экраны (Главная, плеер, настройки).
- Убедись, что установка прошла поверх предыдущей версии (`-r`), данные и вход сохранились.
- Подключённые устройства могут включать телефон `13809705AB002114`, ТВ-бокс `192.168.1.24:5555`
  и эмуляторы `.21`/`.23`; всегда проверяй `adb devices` и указывай `-s`.

## 6. Коммиты и пуш (порядок важен)

Если менялись сабмодули — сначала коммит и пуш в них:

```powershell
git -C SharedModules status --short
git -C SharedModules add -A
git -C SharedModules commit -m "..."
git -C SharedModules push origin master

git -C MediaServiceCore status --short
git -C MediaServiceCore add -A
git -C MediaServiceCore commit -m "..."
git -C MediaServiceCore push origin master
```

Затем основной репозиторий (в коммит попадут новые указатели сабмодулей, версия, changelog, docs):

```powershell
git status --short
git add -A
git commit -m "Release X.Y.Z"
git push origin main
```

Перед тегом убедись, что рабочее дерево чистое, а закоммиченные хеши сабмодулей уже есть на GitHub:

```powershell
git status --short
git -C SharedModules status --short
git -C MediaServiceCore status --short
git submodule status
```

## 7. Тег и сборка в GitHub Actions

```powershell
git tag -a "vX.Y.Z" -m "NewTube X.Y.Z"
git push origin "vX.Y.Z"
```

Пуш тега `v*` запускает `release.yml`. Он:

- собирает `:smarttubetv:assembleStmobileRelease` (R8 + lint vital) с подписью из секретов;
- проверяет, что APK ровно один и называется `NewTube_X.Y.Z.apk` (иначе падает с просьбой поднять `versionName`);
- проверяет сертификат подписи, создаёт `SHA256SUMS`, публикует build attestation;
- сохраняет artifact `NewTube-vX.Y.Z` и создаёт/обновляет **черновик** GitHub Release с файлами.

Следи за запуском:

```powershell
gh run list --workflow release.yml --limit 5
gh run watch <run-id> --exit-status
```

Если запуск упал — смотри `gh run view <run-id> --log-failed` и раздел 10.

## 8. Проверка черновика до публикации

```powershell
gh release view vX.Y.Z --json isDraft,isPrerelease,url,assets,body
gh run download <run-id> -n NewTube-vX.Y.Z -D release-check
```

Проверь:

1. `isDraft = true`, `isPrerelease = false`.
2. В релизе ровно два ассета: `NewTube_X.Y.Z.apk` и `SHA256SUMS`.
3. SHA-256 скачанного APK совпадает с `SHA256SUMS`:
   ```powershell
   Get-FileHash -Algorithm SHA256 "release-check\NewTube_X.Y.Z.apk"
   Get-Content "release-check\SHA256SUMS"
   ```
4. APK имеет правильные `versionCode`/`versionName`:
   ```powershell
   & "$($bt.FullName)\aapt2.exe" dump badging "release-check\NewTube_X.Y.Z.apk" | Select-String "package:|versionCode|versionName"
   ```
5. Подпись и происхождение:
   ```powershell
   & "$($bt.FullName)\apksigner.bat" verify --print-certs "release-check\NewTube_X.Y.Z.apk"
   gh attestation verify "release-check\NewTube_X.Y.Z.apk" -R dimzon/newtube
   ```
6. Установи **именно этот CI-APK** на телефон (`adb -s ... install -r ...`) и повтори smoke-test из шага 5.
7. Отредактируй название и заметки черновика, оставив его черновиком:
   ```powershell
   gh release edit vX.Y.Z --draft --title "NewTube X.Y.Z" --notes-file "$env:TEMP\notes-X.Y.Z.md"
   gh release view vX.Y.Z --json isDraft,body
   ```
   В теле должны быть `### What's new` и список изменений; не добавляй блок VirusTotal вручную —
   его допишет workflow после публикации.

## 9. Публикация и проверки после неё

Только после успешных проверок раздела 8:

```powershell
gh release edit vX.Y.Z --draft=false
gh release view vX.Y.Z --json isDraft,isPrerelease,publishedAt,url,assets,body
```

Публикация запускает три вещи (подожди завершения и проверь):

1. **Сайт** (`pages.yml`, событие `release: published`) — пересобирает `website/` с данными нового
   релиза и деплоит GitHub Pages. Открой <https://dimzon.github.io/newtube/> и `/download/`: должны
   появиться новая версия/дата/размер, а кнопка скачивания должна вести на `NewTube_X.Y.Z.apk`.
   Если workflow не запустился или упал:
   ```powershell
   gh run list --workflow pages.yml --limit 3
   gh workflow run pages.yml
   ```
2. **VirusTotal** (`virustotal_scan.yml`) — загружает APK, ждёт анализ и дописывает в заметки релиза
   таблицу `### VirusTotal scan`. Проверь:
   ```powershell
   gh run list --workflow virustotal_scan.yml --limit 3
   gh release view vX.Y.Z --json body
   ```
   Если секрета `VIRUS_TOTAL_API_KEY` нет, workflow упадёт; сообщи владельцу. После настройки секрета:
   `gh workflow run virustotal_scan.yml -f release_tag=vX.Y.Z`.
3. **Discord** (`discord.yml`) — если задан `DISCORD_RELEASES_WEBHOOK`, постит анонс с заметками
   из `### What's new`. Проверь `gh run list --workflow discord.yml --limit 3`; без секрета шаг
   завершается с notice и ничего не публикует.

Дополнительно проверь in-app апдейтер: GitHub API должен отдавать новый релиз как latest с нужным
ассетом и телом:

```powershell
gh api repos/dimzon/newtube/releases/latest --jq '.tag_name, (.assets[].name), .body'
```

Ожидаемо: `vX.Y.Z`, `NewTube_X.Y.Z.apk`, `SHA256SUMS`, тело с `### What's new`. Установленное
приложение при проверке обновлений увидит эту версию по `versionCode` из тега.

## 10. Если что-то пошло не так

- **Workflow упал до публикации** (например, ошибка сборки, неверное имя APK, нет секрета):
  исправь в `main`, запушь; если нужно пересобрать тот же тег без переноса — запусти workflow на теге:
  `gh workflow run release.yml --ref vX.Y.Z`. Если проблема в самом коммите тега, а релиз ещё
  черновик — удали черновик и тег (`gh release delete vX.Y.Z --yes`, `git push origin :refs/tags/vX.Y.Z`),
  исправь коммит в `main`, создай тег заново. Опубликованный релиз и его тег не трогай.
- **Workflow отказался загружать файлы в уже опубликованный релиз** — это защита. Выпускай новый
  патч-релиз с большей версией.
- **Сертификат не совпал** или **имя APK не совпало с тегом** — не публикуй черновик; сообщи
  пользователю точную ошибку из лога.
- **Сабмодуль не найден при checkout в CI** — его коммит не запушен в `origin`; запушь сабмодуль
  и перезапусти workflow на теге.
- **Сайт не обновился после публикации** — проверь `pages.yml`; запусти его вручную и дождись
  успеха, затем перепроверь страницы сайта.
