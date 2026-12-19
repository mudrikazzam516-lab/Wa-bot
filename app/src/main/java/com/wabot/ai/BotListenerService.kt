package com.wabot.ai

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import java.util.concurrent.Executors

/**
 * Reads WhatsApp message notifications and replies through the notification's "Reply" action.
 * Android does not let apps list your WhatsApp chats, so groups are discovered the first time
 * a message notification from them arrives.
 */
class BotListenerService : NotificationListenerService() {
    private val pool = Executors.newCachedThreadPool()
    private val lastSeen = HashMap<String, Long>()
    private val lastReplyAt = HashMap<String, Long>()
    private val history = HashMap<String, ArrayList<Pair<String, String>>>()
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

        for (m in msgs.filter { it.timestamp > prev }.takeLast(3)) {
            val sender = m.person?.name?.toString()?.trim()
            if (sender.isNullOrEmpty() || sender.equals("You", true)) continue
            val text = m.text?.toString()?.trim() ?: continue
            if (text.isEmpty()) continue
            if (tag.isNotEmpty() && text.startsWith(tag)) continue   // our own reply

            val isCmd = p.isNotEmpty() && text.startsWith(p) && text.length > p.length
            if (!isCmd && !prefs.aiAll) continue

            val now = System.currentTimeMillis()
            if (now - (lastReplyAt[chat] ?: 0L) < prefs.cooldownSec * 1000L) continue
            lastReplyAt[chat] = now

            pool.execute {
                try {
                    val r = buildReply(prefs, chat, sender, text, isCmd)
                    if (!r.isNullOrBlank()) send(n, prefs.replyTag + r)
                } catch (e: Exception) { }
            }
        }
    }

    private fun buildReply(prefs: Prefs, chat: String, sender: String, text: String, isCmd: Boolean): String? {
        if (!isCmd) return askAi(prefs, chat, sender, text)
        val body = text.substring(prefs.prefix.length).trim()
        val cmd = body.substringBefore(' ').lowercase()
        val args = body.substringAfter(' ', "").trim()
        return when (cmd) {
            "ai", "ask" ->
                if (args.isEmpty()) "Usage: ${prefs.prefix}ai <your question>"
                else askAi(prefs, chat, sender, args)
            "reset" -> {
                synchronized(history) { history.remove(chat) }
                "🧹 AI memory cleared for this chat."
            }
            "menu", "help", "start" -> Games.menu(prefs)
            else -> if (prefs.gamesEnabled) Games.handle(prefs, chat, sender, cmd, args) else null
        }
    }

    private fun askAi(prefs: Prefs, chat: String, sender: String, text: String): String {
        val userMsg = "$sender: $text"
        val hist: List<Pair<String, String>> = synchronized(history) { ArrayList(history[chat] ?: arrayListOf()) }
        val answer = AiClient.ask(prefs, hist, userMsg)
        if (!answer.startsWith("⚠️")) {
            synchronized(history) {
                val l = history.getOrPut(chat) { arrayListOf() }
                l.add("user" to userMsg)
                l.add("assistant" to answer)
                while (l.size > 12) { l.removeAt(0); l.removeAt(0) }
            }
        }
        return answer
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
