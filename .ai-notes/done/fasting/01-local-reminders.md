# 01 — локальные напоминания в Superizer (без сервера)

> Часть плана [fasting](README.md). Решения D688–D690. Q297/Q298 отвечены: общий сервис в Superizer 0.9.0, точность «несколько минут». Проверено по `origin/master` Superizer
> (16ce162, после 0.8.2): уведомления сейчас рисует только FCM (`SuperizerMessagingService`,
> `PushTransport.*`), планировщика нет. Локальный клон `/prj/superizer` устарел (0.6.0) — строить
> от `origin/master`.

## D688. Новый сервис через `ServiceKey`, а не поле `AppRuntime`

Новый сервис по правилу D19 получает `ServiceKey`, контракт не поднимаем. Приложение объявляет его
в `requires` манифеста; там, где сервиса нет (web, desktop), `runtime.service(Reminders.Key)`
вернёт `null` — приложение просто не показывает строку про уведомления.

```kotlin
package cx.m42.superizer.runtime

/** Notifications the device shows by itself at a given time; no server, no FCM token. */
public interface Reminders {
    /** Same states as push: Granted, Off, Blocked; Unavailable never — then the service is absent. */
    public suspend fun permission(): PushPermission

    /** The system's question while it can be asked, the system's settings once it cannot. */
    public suspend fun enable(): PushPermission

    /**
     * Shows [title]/[body] at [atEpochMillis]; tapping it opens this app. Same [id] replaces the
     * previous one. Ids are the app's own: the host namespaces them by AppId.
     * False when notifications are not allowed (the reminder is not kept then).
     */
    public suspend fun schedule(id: String, atEpochMillis: Long, title: String, body: String): Boolean

    public suspend fun cancel(id: String)

    /** What is still waiting for this app, so it can reconcile after a restore or a reboot. */
    public suspend fun pending(): List<PendingReminder>

    public companion object {
        public val Key: ServiceKey<Reminders> = ServiceKey("reminders")
    }
}

public data class PendingReminder(val id: String, val atEpochMillis: Long)
```

При постройке `permission` стал `suspend fun`, а не `StateFlow`: системный ответ меняется вне
приложения (настройки), и честнее спросить, чем держать поток, который некому обновлять.

Плюс `FakeReminders` в `testing` (список в памяти, «часы» двигает тест) — чтобы тесты приложения
проверяли, что «Закончить» отменяет, а «Изменить начало» переставляет.

## D689. Платформы

- **iOS.** `UNMutableNotificationContent` + `UNTimeIntervalNotificationTrigger(at - now)`,
  идентификатор `"<appId>:<id>"`, в `userInfo` — AppId. Нажатие: делегат центра уведомлений хоста
  (тот же, что для пушей) открывает приложение тем же путём, что и пуш. `pending()` —
  `getPendingNotificationRequests` с фильтром по префиксу. Перезагрузка — забота системы.
- **Android.** Хост хранит список `(appId, id, at, title, body)` в своих настройках.
  `AlarmManager.setAndAllowWhileIdle(RTC_WAKEUP, at, PendingIntent → ReminderReceiver)`;
  `ReminderReceiver` рисует уведомление в своём канале «Напоминания» (отдельно от пушей, чтобы
  человек мог выключить одно без другого), `contentIntent` открывает `MainActivity` с AppId в
  extras. `BootReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`) ставит всё будущее заново,
  прошедшее за время выключения показывает сразу. Новое в манифесте: `RECEIVE_BOOT_COMPLETED`.
- **Web / desktop** — сервиса нет (`null`).

Разрешение — то же системное (`POST_NOTIFICATIONS` / `requestAuthorization`), но **без**
`registerForRemoteNotifications` и без FCM: правило push-opt-in (D418: «ничего про пуш, пока нет
используемого пуш-приложения») не нарушается, сервер про напоминания не знает. В Play Data safety
ничего не добавляется — данные не покидают телефон.

## D690. Точность на Android: без «точных будильников»

`setExactAndAllowWhileIdle` с Android 12 требует `SCHEDULE_EXACT_ALARM` (с Android 14 по умолчанию
выключено, человек включает в настройках), а `USE_EXACT_ALARM` Google Play разрешает только
будильникам и календарям. Для голодания минута роли не играет, поэтому берём
`setAndAllowWhileIdle`: в режиме Doze срабатывает в ближайшее «окно обслуживания», на практике
обычно в пределах нескольких минут, редко дольше. Владелец согласен на неточность (Q297). Если когда-нибудь понадобится точно в минуту —
добавим `SCHEDULE_EXACT_ALARM` и вызов `canScheduleExactAlarms()` с откатом на неточный вариант.

## Как проверить

- Тесты: `FakeReminders` в приложении (два напоминания на голодание, «Поел» сдвигает оба, «Закончил» снимает оба); в хосте — сохранение списка и перепланирование после
  «перезагрузки» (вызов `BootReceiver`-логики на desktop-тесте общего кода).
- Телефоны: цель 2 минуты → закрыть Unitool смахиванием → уведомление пришло, нажатие открыло
  «Голодание». Android: перезагрузить телефон до конца цели → уведомление всё равно пришло.
  iPhone: то же через TestFlight.
