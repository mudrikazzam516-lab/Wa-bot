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

Open this repository in Android Studio and build the `app` configuration, or run:

```sh
gradle assembleDebug
```

The GitHub Actions workflow also builds the debug APK on pushes to `main`/`master` and on manual runs. Download
the `WaBot-debug-apk` artifact from the completed workflow.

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
