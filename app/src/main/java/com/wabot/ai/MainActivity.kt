package com.wabot.ai

import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.app.NotificationManagerCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

class MainActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private lateinit var status: TextView
    private lateinit var provider: Spinner
    private lateinit var apiKey: EditText
    private lateinit var apiUrl: EditText
    private lateinit var model: EditText
    private lateinit var persona: EditText
    private lateinit var prefix: EditText
    private lateinit var replyTag: EditText
    private lateinit var botName: EditText
    private lateinit var cooldown: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(36))
            setBackgroundColor(PAGE)
        }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        })

        addHero(root)

        section(root, "GET STARTED", "Connect Android notifications, then choose which chats the bot can answer.") {
            button(this, "Grant notification access", true) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            button(this, "Allow background activity", false) { askBattery() }
            sw(this, "Bot enabled", prefs.botEnabled) { prefs.botEnabled = it; refreshStatus() }
            button(this, "Choose groups & communities", false) {
                save()
                startActivity(Intent(this@MainActivity, GroupsActivity::class.java))
            }
        }

        section(root, "AI BRAIN", "Connect an AI provider. Your API key stays in this app's local preferences.") {
            label(this, "Provider")
            provider = Spinner(this@MainActivity)
            provider.adapter = ArrayAdapter(
                this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Anthropic (Claude)", "OpenAI-compatible (OpenAI, Gemini, Groq, OpenRouter…)"),
            )
            provider.setSelection(if (prefs.provider == "anthropic") 0 else 1)
            addView(provider)
            apiKey = field(this, "API key", prefs.apiKey, password = true)
            apiUrl = field(this, "API URL (optional)", prefs.apiUrl)
            model = field(this, "Model (optional)", prefs.model)
            persona = field(this, "Bot personality / instructions", prefs.persona, multiline = true)
            button(this, "Test AI connection", true) {
                save()
                Toast.makeText(this@MainActivity, "Testing AI connection…", Toast.LENGTH_SHORT).show()
                Thread {
                    val result = AiClient.ask(prefs, emptyList(), "Say hi in one short sentence.")
                    runOnUiThread {
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("AI connection test")
                            .setMessage(result)
                            .setPositiveButton("Done", null)
                            .show()
                    }
                }.start()
            }
        }

        section(root, "BOT BEHAVIOR", "Tune commands, replies, and chat activity.") {
            botName = field(this, "Bot name", prefs.botName)
            prefix = field(this, "Command prefix", prefs.prefix)
            replyTag = field(this, "Reply marker (helps prevent reply loops)", prefs.replyTag)
            cooldown = field(this, "Per-chat cooldown (seconds, 0–60)", prefs.cooldownSec.toString(), number = true)
            sw(this, "Enable mini games", prefs.gamesEnabled) { prefs.gamesEnabled = it }
            sw(this, "Answer every message in enabled chats", prefs.aiAll) { prefs.aiAll = it }
            sw(this, "Reply in private chats", prefs.replyPrivate) { prefs.replyPrivate = it }
            button(this, "Save settings", true) {
                save()
                Toast.makeText(this@MainActivity, "Settings saved", Toast.LENGTH_SHORT).show()
            }
        }

        section(root, "HOW IT WORKS", "WaBot reads WhatsApp message notifications and replies using their inline Reply action. It is not an official WhatsApp API integration.") {
            body(this, "Keep WhatsApp notifications enabled for chats the bot should see. Groups are discovered after a notification arrives; enable each one in Groups & Communities.")
            body(this, "In an enabled chat, use ${prefs.prefix}menu to browse commands or ${prefs.prefix}ai <question> to ask the AI. Add your provider API key above to enable AI replies.")
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onPause() {
        super.onPause()
        save()
    }

    private fun addHero(root: LinearLayout) {
        val card = MaterialCardView(this).apply {
            radius = dp(24).toFloat()
            cardElevation = dp(2).toFloat()
            setCardBackgroundColor(TEAL)
            strokeWidth = 0
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(24), dp(22), dp(22))
        }
        content.addView(TextView(this).apply {
            text = "WHATSAPP AI ASSISTANT"
            textSize = 12f
            letterSpacing = 0.12f
            setTextColor(Color.rgb(190, 235, 220))
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        content.addView(TextView(this).apply {
            text = "WaBot"
            textSize = 34f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setPadding(0, dp(4), 0, dp(2))
        })
        content.addView(TextView(this).apply {
            text = "A helpful AI that can reply in your selected WhatsApp chats."
            textSize = 15f
            setTextColor(Color.rgb(225, 245, 239))
        })
        status = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(0, dp(18), 0, 0)
        }
        content.addView(status)
        card.addView(content)
        root.addView(card, sectionParams())
    }

    private fun section(root: LinearLayout, title: String, description: String, content: LinearLayout.() -> Unit) {
        val card = MaterialCardView(this).apply {
            radius = dp(20).toFloat()
            cardElevation = dp(1).toFloat()
            setCardBackgroundColor(Color.WHITE)
            strokeColor = BORDER
            strokeWidth = dp(1)
        }
        val inner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }
        inner.addView(TextView(this).apply {
            text = title
            textSize = 12f
            letterSpacing = 0.1f
            setTextColor(TEAL_DARK)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        inner.addView(TextView(this).apply {
            text = description
            textSize = 14f
            setTextColor(MUTED)
            setPadding(0, dp(5), 0, dp(12))
        })
        inner.content()
        card.addView(inner)
        root.addView(card, sectionParams())
    }

    private fun sectionParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
    ).apply { bottomMargin = dp(14) }

    private fun button(parent: LinearLayout, text: String, primary: Boolean, onClick: () -> Unit) {
        val b = MaterialButton(this).apply {
            this.text = text
            isAllCaps = false
            cornerRadius = dp(14)
            insetTop = dp(3)
            insetBottom = dp(3)
            setOnClickListener { onClick() }
            if (primary) {
                backgroundTintList = ColorStateList.valueOf(TEAL)
                setTextColor(Color.WHITE)
            } else {
                backgroundTintList = ColorStateList.valueOf(LIGHT_TEAL)
                setTextColor(TEAL_DARK)
            }
        }
        parent.addView(b, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { bottomMargin = dp(7) })
    }

    private fun sw(parent: LinearLayout, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        parent.addView(SwitchCompat(this).apply {
            this.text = text
            isChecked = checked
            setTextColor(INK)
            setPadding(0, dp(6), 0, dp(6))
            setOnCheckedChangeListener { _, value -> onChange(value) }
        })
    }

    private fun field(
        parent: LinearLayout,
        hint: String,
        value: String,
        password: Boolean = false,
        multiline: Boolean = false,
        number: Boolean = false,
    ): EditText {
        label(parent, hint)
        val edit = EditText(this).apply {
            setText(value)
            setTextColor(INK)
            setHintTextColor(MUTED)
            textSize = 15f
            setPadding(dp(12), dp(9), dp(12), dp(9))
            inputType = when {
                password -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                number -> InputType.TYPE_CLASS_NUMBER
                multiline -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                else -> InputType.TYPE_CLASS_TEXT
            }
            if (multiline) {
                minLines = 3
                gravity = android.view.Gravity.TOP
            }
        }
        parent.addView(edit, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { bottomMargin = dp(5) })
        return edit
    }

    private fun label(parent: LinearLayout, text: String) {
        parent.addView(TextView(this).apply {
            this.text = text
            textSize = 13f
            setTextColor(MUTED)
            setPadding(0, dp(8), 0, dp(2))
        })
    }

    private fun body(parent: LinearLayout, text: String) {
        parent.addView(TextView(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(INK)
            setPadding(0, dp(3), 0, dp(8))
        })
    }

    private fun refreshStatus() {
        val accessGranted = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        val botStatus = if (prefs.botEnabled) "Bot is enabled" else "Bot is paused"
        val accessStatus = if (accessGranted) "Notification access connected" else "Notification access needed"
        status.text = "$botStatus  •  $accessStatus"
    }

    private fun save() {
        prefs.provider = if (provider.selectedItemPosition == 0) "anthropic" else "openai"
        prefs.apiKey = apiKey.text.toString().trim()
        prefs.apiUrl = apiUrl.text.toString().trim()
        prefs.model = model.text.toString().trim()
        prefs.persona = persona.text.toString().trim().ifEmpty { Prefs.DEFAULT_PERSONA }
        prefs.prefix = prefix.text.toString().trim().ifEmpty { "." }
        prefs.replyTag = replyTag.text.toString()
        prefs.botName = botName.text.toString().trim().ifEmpty { "WaBot" }
        prefs.cooldownSec = cooldown.text.toString().toIntOrNull()?.coerceIn(0, 60) ?: 2
    }

    private fun askBattery() {
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            if (pm.isIgnoringBatteryOptimizations(packageName)) {
                Toast.makeText(this, "Background activity is already allowed", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                )
            }
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        private val PAGE = Color.rgb(244, 248, 246)
        private val TEAL = Color.rgb(18, 140, 126)
        private val TEAL_DARK = Color.rgb(7, 94, 84)
        private val LIGHT_TEAL = Color.rgb(229, 244, 239)
        private val BORDER = Color.rgb(225, 234, 230)
        private val INK = Color.rgb(31, 48, 44)
        private val MUTED = Color.rgb(98, 117, 110)
    }
}
