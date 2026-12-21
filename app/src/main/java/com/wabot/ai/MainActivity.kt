package com.wabot.ai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.app.NotificationManagerCompat

class MainActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private lateinit var status: TextView
    private lateinit var prefix: EditText
    private lateinit var replyTag: EditText
    private lateinit var botName: EditText
    private lateinit var cooldown: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        // lets the "WaBot is running" notification show (Android 13+)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(40))
        }
        setContentView(ScrollView(this).apply {
            addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        })

        heading(root, "WaBot – WhatsApp Games Bot")
        status = TextView(this).apply { textSize = 15f; setPadding(0, dp(4), 0, dp(8)) }
        root.addView(status)

        button(root, "1. Grant notification access") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        button(root, "2. Allow running in background (battery)") { askBattery() }
        button(root, "2b. Open app settings (autostart / lock app)") {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        }
        sw(root, "Bot enabled", prefs.botEnabled) { prefs.botEnabled = it }
        button(root, "3. Choose groups & communities") {
            save()
            startActivity(Intent(this, GroupsActivity::class.java))
        }
        button(root, "4. Edit commands & games") {
            save()
            startActivity(Intent(this, CommandsActivity::class.java))
        }
        button(root, "Debug log (send this if something fails)") {
            startActivity(Intent(this, LogActivity::class.java))
        }

        heading(root, "Bot settings")
        botName = field(root, "Bot name (shown in .menu)", prefs.botName)
        prefix = field(root, "Command prefix", prefs.prefix)
        replyTag = field(root, "Tag added to every bot reply (also stops loops)", prefs.replyTag)
        cooldown = field(root, "Cooldown per chat in seconds (0 = instant)", prefs.cooldownSec.toString(), number = true)
        sw(root, "Mini games / games enabled", prefs.gamesEnabled) { prefs.gamesEnabled = it }
        sw(root, "Also reply in private (1-to-1) chats", prefs.replyPrivate) { prefs.replyPrivate = it }
        button(root, "Save settings") {
            save()
            Toast.makeText(this, "Saved ✅", Toast.LENGTH_SHORT).show()
        }

        heading(root, "How it works")
        root.addView(TextView(this).apply {
            textSize = 14f
            text = "• The app reads WhatsApp message notifications and replies through the notification's Reply button.\n" +
                "• Keep WhatsApp notifications ON (not muted) for the groups you enable.\n" +
                "• Groups appear in the list the first time a message arrives. You can also add one by exact name.\n" +
                "• In an enabled group type .menu to see everything.\n" +
                "• No internet or API key needed."
        })
    }

    override fun onResume() {
        super.onResume()
        val granted = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        status.text = if (granted) {
            "✅ Notification access granted"
        } else {
            "❌ Notification access NOT granted – tap button 1"
        }
    }

    override fun onPause() {
        super.onPause()
        save()
    }

    private fun save() {
        prefs.prefix = prefix.text.toString().trim().ifEmpty { "." }
        prefs.replyTag = replyTag.text.toString()
        prefs.botName = botName.text.toString().trim().ifEmpty { "WaBot" }
        prefs.cooldownSec = cooldown.text.toString().toIntOrNull()?.coerceIn(0, 60) ?: 2
    }

    private fun askBattery() {
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            if (pm.isIgnoringBatteryOptimizations(packageName)) {
                Toast.makeText(this, "Already allowed ✅", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                )
            }
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    // ---------- tiny UI helpers ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun heading(root: LinearLayout, t: String) {
        root.addView(TextView(this).apply {
            text = t
            textSize = 20f
            setPadding(0, dp(18), 0, dp(6))
        })
    }

    private fun label(root: LinearLayout, t: String) {
        root.addView(TextView(this).apply { text = t; textSize = 13f; setPadding(0, dp(8), 0, 0) })
    }

    private fun field(root: LinearLayout, hint: String, value: String, number: Boolean = false): EditText {
        label(root, hint)
        val e = EditText(this).apply {
            setText(value)
            inputType = if (number) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
        }
        root.addView(e)
        return e
    }

    private fun button(root: LinearLayout, t: String, onClick: () -> Unit): Button {
        val b = Button(this).apply { text = t; setOnClickListener { onClick() } }
        root.addView(b)
        return b
    }

    private fun sw(root: LinearLayout, t: String, checked: Boolean, onChange: (Boolean) -> Unit): SwitchCompat {
        val s = SwitchCompat(this).apply {
            text = t
            isChecked = checked
            setPadding(0, dp(8), 0, dp(8))
            setOnCheckedChangeListener { _, v -> onChange(v) }
        }
        root.addView(s)
        return s
    }
}
