# ANCS Watch: iPhone notifications on Galaxy Watch 4 (Wear OS)

A small Wear OS app that shows **iPhone notifications (SMS, messengers, calls)** on a **Samsung Galaxy Watch 4** over Bluetooth Low Energy, using Apple's **ANCS** (Apple Notification Center Service).

Keywords: Galaxy Watch iPhone notifications, Wear OS iOS notifications, ANCS Android, Galaxy Watch 4 with iPhone.

![iPhone message shown on Galaxy Watch 4](docs/screenshot.jpg)

*A message from an iPhone shown on a Galaxy Watch 4 (sender name blurred).*

## How it works

- The watch advertises the ANCS service solicitation over BLE, so the iPhone connects to it.
- Once connected, the watch acts as an ANCS client: it subscribes to the Notification Source and Data Source characteristics and requests the title and message of each new notification.
- Each notification is shown as a normal Wear OS notification.
- A foreground service keeps the connection alive and reconnects after a drop. A boot receiver restarts it after the watch reboots.

## Requirements

- Galaxy Watch 4 (or another Wear OS 3+ watch, API 31+)
- iPhone with Bluetooth on
- Android Studio, to build and install the app

## Build and install

1. Open the project folder in Android Studio and wait for Gradle sync.
2. On the watch: enable Developer options and Wireless debugging.
3. In a terminal: `adb pair IP:PORT`, then `adb connect IP:PORT`.
4. Select the watch and press Run.

## First use

1. Open the app on the watch, tap **Start**, and grant the permissions.
2. On the iPhone: Settings, Bluetooth, tap the watch in the device list.
3. Accept pairing and turn on **Show Notifications**.
4. Send a test SMS to the iPhone.

## Limitations

- Read-only. ANCS does not allow replying to messages from the watch.
- Galaxy Watch 4 officially supports Android phones only, so this is a workaround and may need re-pairing sometimes.
- If notifications stop, disable battery optimization for the app.
- Tested on one device only. Please open an issue if something does not work.

## License

MIT

---

## Кратко по-русски

Приложение для Galaxy Watch 4 показывает на часах уведомления с iPhone (SMS, мессенджеры) через Apple ANCS по Bluetooth LE. Сборка: Android Studio, затем Run на часы. Откройте приложение, нажмите «Старт», на iPhone выберите часы в Настройки → Bluetooth и включите «Показывать уведомления». Только чтение, отвечать на сообщения нельзя.

## خلاصه به فارسی

این برنامه نوتیفیکیشن‌های آیفون (پیامک و پیام‌رسان‌ها) را از طریق Apple ANCS و Bluetooth LE روی Galaxy Watch 4 نشان می‌دهد. پروژه را در Android Studio باز کن و روی ساعت Run بزن. برنامه را باز کن، «Старт» را بزن، در آیفون به Settings و بعد Bluetooth برو، ساعت را انتخاب کن و «Show Notifications» را روشن کن. فقط خواندن ممکن است و نمی‌شود جواب داد.
