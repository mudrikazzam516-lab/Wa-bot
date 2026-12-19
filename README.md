# WaBot

WaBot is an Android app that connects an AI assistant to selected WhatsApp chats. It reads incoming WhatsApp
message notifications and replies using the notification's inline **Reply** action. It does not need root access
or a WhatsApp API account.

## What it can do

- Answer `.ai <question>` using Anthropic Claude or an OpenAI-compatible provider (OpenAI, Gemini, Groq, OpenRouter, and others).
- Run chat commands and mini games with `.menu`.
- Limit replies to selected groups and communities, or optionally enable private-chat and every-message replies.
- Customize the bot's name, command prefix, personality, reply marker, and per-chat cooldown.

## Build

Run **Actions → Build Release APK → Run workflow** and download the `WaBot-release-apk` artifact. The workflow
generates a temporary signing key if no signing secrets are configured; that APK can be installed but cannot be
updated by a later build. To use a persistent signing key, configure `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD`
as GitHub Actions secrets. Never commit a keystore or its password.

For a local build, open this repository in Android Studio and build the `app` configuration, or run:

```sh
gradle assembleRelease
```

This project signs local release builds with the debug key when no signing environment variables are set. It is
for testing only; use a stable, private release key for distribution.

## Set up on Android

1. Install and open WaBot.
2. Grant **Notification access** to WaBot and allow background activity if your device requests it.
3. In **AI Brain**, choose a provider, enter its API key, and use **Test AI connection**.
4. Open **Groups & Communities** and enable the chats where WaBot should reply. Chats are discovered after a message notification arrives; you can also add a chat by its exact name.
5. Enable the bot. In an enabled chat, send `.menu` or `.ai <question>`.

## Important limitations

- This is an unofficial notification-based integration, not an official WhatsApp Business/API bot. It can only see messages that Android delivers as notifications and can reply only when the notification exposes an inline reply action.
- Android does not allow the app to enumerate WhatsApp chats. Group notifications must be enabled for chat discovery.
- AI replies require an API key from the selected AI provider. The key is stored locally in the app's preferences; AI requests are sent to the configured provider.
- Use automatic replies responsibly. Enable the cooldown and avoid sharing sensitive chat content with an AI provider.
- A release signature does not make Android or Play Protect trust a sideloaded app. Publishing through Google Play is the appropriate route for public distribution.
