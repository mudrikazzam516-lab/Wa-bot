# WaBot – WhatsApp Games Bot (Android)

WaBot reads WhatsApp message notifications and replies through the notification's inline **Reply** action.
It needs no root access, WhatsApp API account, internet connection, or AI API key.

## Features

- Choose which WhatsApp groups and communities the bot answers in.
- Use `.menu` to view mini games and commands.
- Create custom text replies with random alternatives (`||`) and `{sender}`, `{chat}`, `{time}`, `{date}`, and
  `{random}` placeholders.
- Create advanced JavaScript commands with per-chat saved values, points, random choices, and timed game replies.
- Run built-in games, including timed bomb and answer-by-plain-message game modes.
- Keep the listener active with a foreground-service notification, with notification permission requested on Android 13 and later.
- Inspect an on-device debug log showing received messages, match decisions, and reply failures.

## Build

The GitHub Actions **Build Release APK** workflow builds the release APK. It creates a temporary signing key
when no signing secrets are configured. Download `WaBot-release-apk` from the workflow run. Because the key is
temporary, uninstall an older build before installing a new one. For a stable signing identity, configure your
own `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD` GitHub Actions secrets; never commit your signing key.

## First run

1. If Android blocks notification access, go to **Settings → Apps → WaBot → ⋮ → Allow restricted settings**.
2. Open WaBot, allow notifications on Android 13 and later, grant **Notification access**, and allow background activity if your device requests it.
3. Choose groups and communities where the bot should reply. Chats appear after their first notification, or
   add them by exact name.
4. Enable the bot and send `.menu` in an enabled chat.

## If the bot stops when the app is closed

Allow the "WaBot is running" notification, set battery usage to **Unrestricted** or **No restrictions**, enable
the phone manufacturer's Autostart option, and lock WaBot in recents if your phone supports it. The debug log
can help determine whether a notification was received and why it was ignored.

## Limits

- WhatsApp notifications must be enabled for chats the bot should see, and the phone must be on.
- Android does not let the app enumerate WhatsApp chats; groups are discovered from notifications.
- This is an unofficial notification-based integration, not the WhatsApp API. Keep the cooldown on and use
  automatic replies responsibly.
- The debug log stays on the phone and includes short message snippets; review it before copying or sharing.
