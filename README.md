# KokaZero

Независимый open-source клиент [ZeroTier](https://www.zerotier.com/) для **Android** и **Android TV**.
Тёмный интерфейс в стиле «ten-foot UI», управление пультом, быстрая плитка в шторке,
автозапуск и честная телеметрия отсутствует.

> KokaZero не связан с ZeroTier, Inc. Движок ZeroTier используется по лицензии MPL-2.0.
> Код приложения — MPL-2.0.

## Скачать

Один APK для телефона **и** Android TV:

**[KokaZero-1.1.0-universal.apk](https://github.com/moseszz007/KokaZero/releases/download/v1.1.0/KokaZero-1.1.0-universal.apk)** —
50 МБ, Android 8.0+ (minSdk 26), ABI: `arm64-v8a`, `armeabi-v7a`, `x86_64`.
Список изменений: [CHANGELOG.md](CHANGELOG.md) · [v1.1.0](https://github.com/moseszz007/KokaZero/releases/tag/v1.1.0).

```powershell
adb install -r KokaZero-1.1.0-universal.apk
```

Инструкция по установке на ТВ и телефон — `docs/INSTALL.md`.

## Возможности

- **Телефон и ТВ в одном APK.** `MainActivity` для смартфона, `TvMainActivity` с
  `LEANBACK_LAUNCHER` и баннером 320×180 для ТВ.
- **Нормальный D-pad UX.** Крупные карточки, кольцо фокуса, масштабирование при
  фокусе, экранная клавиатура для ввода ID сети.
- **Несколько сетей одновременно** в одном TUN: маршрутизация по longest prefix
  match, ARP-проксирование на каждую сеть, минимальный общий MTU.
- **Свои маршруты и DNS** из контроллера, плюс переключатели «весь трафик через сеть»,
  «глобальные маршруты», «DNS сети».
- **Экран деталей**: IP, маршруты, DNS, MTU, MAC, ревизия конфигурации, тип сети.
- **Список устройств в сети**: кто онлайн, какой у кого адрес, адрес узла,
  задержка и когда видели в последний раз. Список собирается из принятых кадров
  и ARP-опроса подсети — ZeroTier не отдаёт клиенту чужие адреса.
- **Quick Settings tile** и постоянное уведомление со счётчиками пакетов.
- **Автозапуск после перезагрузки** и корректная работа с always-on VPN.
- **Сброс идентичности** одним нажатием.

## Скриншоты

Android TV (один и тот же APK, отдельный `TvMainActivity` с `LEANBACK_LAUNCHER`):

| Главный экран | Сеть |
|---|---|
| ![Главный экран](docs/screenshots/tv-home.png) | ![Сеть](docs/screenshots/tv-network.png) |
| **Устройства в сети** | **Настройки** |
| ![Устройства в сети](docs/screenshots/tv-members.png) | ![Настройки](docs/screenshots/tv-settings.png) |

Структура экранов описана в `docs/UI.md`.

## Структура проекта

```
KokaZero/
├── app/        UI: Compose (телефон) + ten-foot UI (ТВ), ViewModel, тема, иконки
├── core/       com.zerotier.sdk (JNI-обёртка) + движок узла, хранилище, модели
├── vpn/        VpnService, TUN↔ZeroTier мост (ARP, LPM), TileService, BootReceiver
├── native/     CMakeLists.txt для сборки libZeroTierOneJNI.so из upstream
├── scripts/    build-native.ps1 — сборка .so под нужные ABI
└── docs/       архитектура, сборка, роадмап
```

## Сборка

Нужны: JDK 17, Android SDK 36, NDK r28+, CMake, Ninja, git.

```powershell
# 1. Собрать нативное ядро (скачает ZeroTierOne нужного тега)
.\scripts\build-native.ps1 -Ndk "C:\Android\Sdk\ndk\28.0.13004108" -Abi arm64-v8a,armeabi-v7a

# 2. Собрать приложение
.\gradlew :app:assembleDebug
```

Подробности — в `docs/BUILD.md`. Без шага 1 приложение всё равно запустится, но
покажет баннер «Ядро не собрано» — вся UI-часть при этом работает.

## Установка на Android TV

```powershell
adb connect 192.168.1.50:5555
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

На ТВ приложение появится в лаунчере под именем **KokaZero** (баннер 320×180).
Пультом: стрелки — навигация, OK — выбор, BACK — назад.

## Лицензия и правовая часть

- Код KokaZero — **MPL-2.0** (`LICENSE`).
- Движок ZeroTier (`node/`, `osdep/`, `service/`, `java/`) — **MPL-2.0**, компоновка
  через динамическую библиотеку. Контроллер (`nonfree/`) не используется.
- Никакой декомпилированный код официального APK не используется: UI написан с нуля.
- Товарный знак: см. `NOTICE`.

## Статус

Ранняя альфа. Что уже есть и что дальше — в `docs/ROADMAP.md`.

## Участие

Issues и PR приветствуются. Перед PR прочитайте `docs/ARCHITECTURE.md` и
`CONTRIBUTING.md`.
