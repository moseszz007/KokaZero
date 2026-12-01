# Участие в проекте

## Правила

1. Перед PR — issue с описанием проблемы/идеи.
2. Ветка от `main`, имя вида `feat/ipv6-ndp`, `fix/tun-rebuild`.
3. Стиль: официальный Kotlin style (`kotlin.code.style=official`), без wildcard-импортов.
4. Никакого декомпилированного кода официального клиента и никаких копий ресурсов
   ZeroTier — только собственные реализации.
5. Код в `com.zerotier.sdk` — это ABI-обёртка. Любое изменение подписи должно
   сопровождаться проверкой `ZeroTierOne/java/jni/ZT_jnicache.cpp`.

## Лицензия вклада

Отправляя PR, вы соглашаетесь лицензировать изменения по MPL-2.0 (см. `LICENSE`).
Не добавляйте код несовместимых лицензий (GPL, проприетарный).

## Чек-лист перед PR

- [ ] `.\gradlew :app:assembleDebug` собирается
- [ ] Если менялся `native/` — приложен вывод `scripts/build-native.ps1`
- [ ] Добавлены строки в `values/strings.xml` **и** `values-ru/strings.xml`
- [ ] Изменения проверены на телефоне и на ТВ (или в эмуляторе Android TV)
- [ ] Обновлён `docs/ROADMAP.md`, если закрыт пункт

## Тесты

```powershell
.\gradlew :core:test :vpn:test
```

Сетевую логику (LPM, ARP) стоит тестировать чистыми функциями, без Android.

## Отладка

```powershell
adb logcat -s KokaVpnService KokaZtEngine KokaTun KokaViewModel
```

Для трассировки протокола включите `adb shell setprop log.tag.KokaZtEngine VERBOSE`.
