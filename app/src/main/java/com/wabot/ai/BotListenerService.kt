package com.wabot.ai

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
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
 */
class BotListenerService : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private val lastSeen = HashMap<String, Long>()
    private val lastReplyAt = HashMap<String, Long>()
    private val lastNotif = HashMap<String, Notification>()   // newest notification per chat (for timed messages)
    private val waPackages = setOf("com.whatsapp", "com.whatsapp.w4b")

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        try {
            NotificationListenerService.requestRebind(ComponentName(this, BotListenerService::class.java))
        } catch (e: Exception) { }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName !in waPackages) return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        try { process(n) } catch (e: Exception) { }
    }

    private fun process(n: Notification) {
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) ?: return
        val msgs = style.messages
        if (msgs.isEmpty()) return

        val titleExtra = n.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val convTitle = style.conversationTitle?.toString()
        val isGroup = style.isGroupConversation || !convTitle.isNullOrBlank()
        val chat = (if (!convTitle.isNullOrBlank()) convTitle else titleExtra)
            .replace(Regex("\\s*\\(\\d+ (new )?messages?\\)$"), "").trim()
        if (chat.isEmpty()) return
        lastNotif[chat] = n

        val prefs = Prefs(this)
        if (isGroup) GroupStore.discover(this, chat)

        val newest = msgs.maxOf { it.timestamp }
        val prev = lastSeen[chat] ?: (newest - 1)
        lastSeen[chat] = newest

        if (!prefs.botEnabled) return
        if (isGroup) {
            if (!GroupStore.isEnabled(this, chat)) return
        } else if (!prefs.replyPrivate) return

        val tag = prefs.replyTag.trim()
        val p = prefs.prefix
        val schedule = scheduler(chat, prefs)

        for (m in msgs.filter { it.timestamp > prev }.takeLast(3)) {
            val sender = m.person?.name?.toString()?.trim()
            if (sender.isNullOrEmpty() || sender.equals("You", true)) continue
            val text = m.text?.toString()?.trim() ?: continue
            if (text.isEmpty()) continue
            if (tag.isNotEmpty() && text.startsWith(tag)) continue   // our own reply

            val isCmd = p.isNotEmpty() && text.startsWith(p) && text.length > p.length

            // 1) plain message that answers a running game (no cooldown, must be instant)
            var reply: String? = null
            if (!isCmd && prefs.gamesEnabled) {
                reply = try { Games.tryAnswer(prefs, chat, sender, text) } catch (e: Exception) { null }
            }

            // 2) commands and word triggers
            if (reply == null) {
                val keyword = if (isCmd) null else CustomCommands.matchKeyword(prefs, text)
                if (!isCmd && keyword == null) continue
                val now = System.currentTimeMillis()
                if (now - (lastReplyAt[chat] ?: 0L) < prefs.cooldownSec * 1000L) continue
                reply = try { buildReply(prefs, chat, sender, text, keyword, schedule) } catch (e: Exception) { null }
                if (reply.isNullOrBlank()) continue
                lastReplyAt[chat] = now
            }
            send(n, prefs.replyTag + reply)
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
