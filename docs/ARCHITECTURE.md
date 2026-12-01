# Архитектура KokaZero

## Модули

```
:app  ──────────────► :vpn ──────────────► :core
 UI (Compose)           VpnService           com.zerotier.sdk (JNI)
 ViewModel              TUN ↔ ZT мост        ZtEngine (узел)
 Тема, иконки           TileService          ZtDataStore (identity)
                        BootReceiver         KokaPrefs, модели
```

Зависимости идут только в одну сторону: `app → vpn → core`. `core` не знает про
Android UI и про VPN, `vpn` не знает про Compose.

## Поток данных

```
UDP 9993 ──► ZtEngine.receiveLoop ──► Node.processWirePacket
                                          │
                     VirtualNetworkConfigListener / FrameListener
                                          │
                     ┌────────────────────┴───────────────────┐
                     ▼                                        ▼
            StateFlow<Map<Long, VNConfig>>             ZtFrame (L2)
                     │                                        │
              VpnService.rebuildIfNeeded                 TunBridge.onFrame
                     │                                        │
              VpnService.Builder ──► TUN fd                TUN (write)
```

Обратный путь: `TUN read` → `TunBridge.handleTunPacket` (longest prefix match →
ARP → MAC) → `ZtEngine.injectFrame` → `Node.processVirtualNetworkFrame`.

## JNI-контракт

`core/src/main/java/com/zerotier/sdk/*` — точный Kotlin-порт
`ZeroTierOne/java/src/com/zerotier/sdk`. **Порядок аргументов конструкторов и
имена native-методов менять нельзя**: нативная часть ищет классы и методы по
именам (`ZT_jnicache.cpp`), а `@JvmStatic fromInt` в enum'ах обязателен.

Символы, которые ожидает `libZeroTierOneJNI.so`:

| Класс | Метод |
|---|---|
| `Node` | `node_init`, `node_isInited`, `node_delete` |
| `Node` | `processVirtualNetworkFrame`, `processWirePacket`, `processBackgroundTasks` |
| `Node` | `join`, `leave`, `multicastSubscribe`, `multicastUnsubscribe` |
| `Node` | `orbit`, `deorbit`, `address`, `status`, `networkConfig`, `version`, `peers`, `networkConfigs` |

`Node.ensureLoaded()` ловит `UnsatisfiedLinkError` и запоминает результат, чтобы
UI мог показать «ядро не собрано» вместо падения.

## Многопоточность

| Поток | Что делает |
|---|---|
| `zt-ticker` | `processBackgroundTasks` каждые 20–250 мс, опрос статуса и пиров |
| `zt-udp` | приём пакетов, `processWirePacket` |
| native-потоки | `EventListener`, `FrameListener`, `ConfigListener`, `PacketSender` |
| `koka-tun-read` | чтение IP-пакетов из TUN |
| `Dispatchers.IO` | запуск узла, пересборка TUN, уведомления |

`nextBackgroundTaskDeadline` — это `long[1]`, общий для всех вызовов, поэтому все
обращения к нему идут под `deadlineLock`.

## Мост L2 ↔ L3

- **Исходящие**: заголовок IPv4 → dst IP → longest prefix match по managed
  маршрутам всех включённых сетей → выбор сети и её MAC. Затем ARP: если MAC
  неизвестен, отправляется ARP-запрос широковещательным кадром, пакет
  отбрасывается и будет отправлен следующим (ретрай через 1 с).
- **Входящие**: кадр от узла → если `0x0800`, полезная нагрузка пишется в TUN;
  если `0x0806` — обрабатывается ARP-прокси (ответ на запрос своего IP,
  кэширование ответов).
- **IPv6** пока не маршрутизируется: нет NDP-прокси, поэтому `allowFamily(AF_INET6)`
  пускает v6 мимо туннеля, чтобы не ломать связность хоста.

## Хранилище

- `filesDir/zerotier/` — identity, `networks.d/*`, `peers.d/*`, `planet`.
  Каталог приватный: `identity.secret` — приватный ключ узла.
- `SharedPreferences("kokazero")` — список сетей и настройки (JSON).

## Пересборка TUN

`VpnService.Builder.establish()` нельзя вызвать дважды. При изменении
`netconfRevision`, MTU или пользовательских флагов подпись активных сетей
меняется, старый `ParcelFileDescriptor` и `TunBridge` закрываются, создаётся
новый TUN. Подпись собирается в `rebuildIfNeeded`.

## Точки расширения

- `TunBridge` — единственное место, где живёт сетевой код; IPv6 и NDP стоит
  добавлять сюда.
- `ZtEngine` — всё, что связано с узлом (включая `orbit` для moon/planet).
- `KokaState`/`NetworkView` — единый снимок для UI; новые поля прокидываются
  из `publishNetworks` в сервисе.
