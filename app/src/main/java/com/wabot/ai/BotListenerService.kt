package com.wabot.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput

/**
 * Reads WhatsApp message notifications and replies through the notification's "Reply" action.
 * Android does not let apps list your WhatsApp chats, so groups are discovered the first time
 * a message notification from them arrives.
 *
 * It runs as a foreground service (small "WaBot is running" notification) so phones like Infinix
 * do not kill it when the app is closed.
 */
class BotListenerService : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private val seen = HashMap<String, LinkedHashSet<String>>()          // messages already handled, per chat
    private val lastReplyAt = HashMap<String, Long>()
    private val lastNotif = HashMap<String, Notification>()              // newest notification per chat (timed messages)
    private val waPackages = setOf("com.whatsapp", "com.whatsapp.w4b")

    private fun clean(s: String) = s.replace(Regex("\\p{Cf}"), "").trim()

    override fun onListenerConnected() {
        super.onListenerConnected()
        goForeground()
        BotLog.add(Prefs(this), "🔌 listener connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        try {
            NotificationListenerService.requestRebind(ComponentName(this, BotListenerService::class.java))
        } catch (e: Exception) { }
    }

    private fun goForeground() {
        try {
            val channelId = "wabot_running"
            if (Build.VERSION.SDK_INT >= 26) {
                val nm = getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(
                    NotificationChannel(channelId, "Bot running", NotificationManager.IMPORTANCE_LOW)
                )
            }
            val open = PendingIntent.getActivity(
                this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(this, channelId)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle("WaBot is running")
                .setContentText("Listening for WhatsApp commands")
                .setOngoing(true)
                .setContentIntent(open)
                .build()
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1001, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(1001, notif)
            }
        } catch (e: Exception) { }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName !in waPackages) return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        try { process(n) } catch (e: Exception) { }
    }

    private fun process(n: Notification) {
        val prefs = Prefs(this)
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        if (style == null) {
            BotLog.add(prefs, "· WhatsApp notification without messages – ignored")
            return
        }
        val msgs = style.messages
        if (msgs.isEmpty()) return

        val titleExtra = n.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val convTitle = style.conversationTitle?.toString()
        val isGroup = style.isGroupConversation || !convTitle.isNullOrBlank()
        val chat = clean(
            (if (!convTitle.isNullOrBlank()) convTitle else titleExtra)
                .replace(Regex("\\s*\\(\\d+ (new )?messages?\\)$"), "")
        )
        if (chat.isEmpty()) return
        lastNotif[chat] = n

        if (isGroup) GroupStore.discover(this, chat)

        // Work out which messages are NEW. We remember every message we have seen (not just the
        // newest timestamp), because clock differences made quick replies look "old".
        val now0 = System.currentTimeMillis()
        val seenSet = seen.getOrPut(chat) { LinkedHashSet() }
        val fresh = ArrayList<NotificationCompat.MessagingStyle.Message>()
        for (m in msgs) {
            val key = "${m.timestamp}|${m.person?.name}|${m.text}"
            if (seenSet.add(key)) fresh.add(m)
        }
        while (seenSet.size > 80) seenSet.remove(seenSet.first())

        val todo = fresh.filter {
            val ts = if (it.timestamp <= 0L) now0 else it.timestamp
            now0 - ts < 120_000            // ignore old messages that are only being re-shown
        }.takeLast(4)

        if (todo.isEmpty()) return
        val kind = if (isGroup) "group" else "private"
        if (!prefs.botEnabled) {
            BotLog.add(prefs, "⛔ [$chat] bot is switched off in the app")
            return
        }
        if (isGroup) {
            if (!GroupStore.isEnabled(this, chat)) {
                BotLog.add(prefs, "⛔ [$chat] not ticked in 'Choose groups' yet")
                return
            }
        } else if (!prefs.replyPrivate) {
            BotLog.add(prefs, "⛔ [$chat] private chat (turn on 'reply in private chats')")
            return
        }

        val tag = prefs.replyTag.trim()
        val p = prefs.prefix
        val schedule = scheduler(chat, prefs)

        for (m in todo) {
            val sender = clean(m.person?.name?.toString() ?: "")
            if (sender.isEmpty() || sender.equals("You", true)) continue
            val text = m.text?.toString()?.trim() ?: continue
            if (text.isEmpty()) continue
            if (tag.isNotEmpty() && text.startsWith(tag)) continue   // our own reply

            BotLog.add(prefs, "💬 [$chat/$kind] $sender: ${text.take(40)}")
            val isCmd = p.isNotEmpty() && text.startsWith(p) && text.length > p.length

            // 1) plain message that answers a running game (no cooldown, must be instant)
            var reply: String? = null
            var why = ""
            if (!isCmd && prefs.gamesEnabled) {
                reply = try { Games.tryAnswer(prefs, chat, sender, text) } catch (e: Exception) { null }
                if (reply != null) why = "game answer"
            }

            // 2) commands and word triggers
            if (reply == null) {
                val keyword = if (isCmd) null else CustomCommands.matchKeyword(prefs, text)
                if (!isCmd && keyword == null) {
                    BotLog.add(prefs, "   ↳ not a command and no game is waiting for an answer in this chat")
                    continue
                }
                val now = System.currentTimeMillis()
                if (now - (lastReplyAt[chat] ?: 0L) < prefs.cooldownSec * 1000L) {
                    BotLog.add(prefs, "   ↳ skipped (cooldown)")
                    continue
                }
                reply = try { buildReply(prefs, chat, sender, text, keyword, schedule) } catch (e: Exception) { null }
                if (reply.isNullOrBlank()) {
                    BotLog.add(prefs, "   ↳ no reply (unknown or turned-off command)")
                    continue
                }
                lastReplyAt[chat] = now
                why = if (keyword != null) "word trigger" else "command"
            }
            val ok = send(n, prefs.replyTag + reply)
            BotLog.add(prefs, if (ok) "   ↳ sent ($why)" else "   ↳ FAILED to send: no Reply button on this notification")
        }
    }

    /** Lets a game send a message after a delay (e.g. the bomb timer). */
    private fun scheduler(chat: String, prefs: Prefs): (Long, () -> String?) -> Unit = { delay, fn ->
        handler.postDelayed({
            try {
                val r = fn()
                val notif = lastNotif[chat]
                if (!r.isNullOrBlank() && notif != null) send(notif, prefs.replyTag + r)
            } catch (e: Exception) { }
        }, delay)
    }

    private fun buildReply(
        prefs: Prefs, chat: String, sender: String, text: String, keyword: Custom?,
        schedule: (Long, () -> String?) -> Unit
    ): String? {
        if (keyword != null) return CustomCommands.render(prefs, keyword, sender, chat, text, text)
        val body = text.substring(prefs.prefix.length).trim()
        val cmd = body.substringBefore(' ').lowercase()
        val args = body.substringAfter(' ', "").trim()

        // your own commands win over built-in ones with the same name
        CustomCommands.find(prefs, cmd)?.let { return CustomCommands.render(prefs, it, sender, chat, text, args) }

        return when (cmd) {
            "menu", "help", "start" -> Games.menu(prefs)
            else -> if (prefs.gamesEnabled) Games.handle(prefs, chat, sender, cmd, args, schedule) else null
        }
    }

    /** Fires the notification's inline-reply action with our text. */
    private fun send(n: Notification, text: String): Boolean {
        val actions = ArrayList<NotificationCompat.Action>()
        for (i in 0 until NotificationCompat.getActionCount(n)) {
            NotificationCompat.getAction(n, i)?.let { actions.add(it) }
        }
        actions.addAll(NotificationCompat.WearableExtender(n).actions)

        for (a in actions) {
            val inputs = a.remoteInputs
            if (inputs.isNullOrEmpty()) continue
            val intent = Intent()
            val bundle = Bundle()
            for (r in inputs) bundle.putCharSequence(r.resultKey, text)
            RemoteInput.addResultsToIntent(inputs, intent, bundle)
            try {
                a.actionIntent?.send(this, 0, intent)
                return true
            } catch (e: PendingIntent.CanceledException) { }
        }
        return false
    }
}
