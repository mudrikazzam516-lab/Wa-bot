package com.wabot.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class LogActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private lateinit var body: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Debug log"
        prefs = Prefs(this)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        setContentView(ScrollView(this).apply {
            addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        })

        root.addView(TextView(this).apply {
            textSize = 13f
            text = "Shows what the bot saw in WhatsApp notifications and what it did. " +
                "Send a message to the group, come back here, tap Refresh. Messages are cut to 40 characters and stay on your phone."
        })
        root.addView(Button(this).apply { text = "Refresh"; setOnClickListener { refresh() } })
        root.addView(Button(this).apply {
            text = "Copy log"
            setOnClickListener {
                val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("WaBot log", BotLog.text(prefs)))
                Toast.makeText(this@LogActivity, "Copied", Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(Button(this).apply {
            text = "Clear"
            setOnClickListener { BotLog.clear(prefs); refresh() }
        })
        body = TextView(this).apply {
            textSize = 12f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        root.addView(body)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val t = BotLog.text(prefs)
        body.text = if (t.isBlank()) "(empty – nothing received yet)" else t
    }
}
