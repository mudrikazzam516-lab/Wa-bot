package com.wabot.ai

import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/** Make your own commands, and switch built-in games on or off. */
class CommandsActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private lateinit var name: EditText
    private lateinit var reply: EditText
    private lateinit var anywhere: CheckBox
    private lateinit var customList: LinearLayout
    private lateinit var builtinList: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Commands & Games"
        prefs = Prefs(this)
        val ctx = this
        val pad = (16 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad * 2)
        }
        setContentView(ScrollView(this).apply {
            addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        })

        root.addView(TextView(this).apply {
            textSize = 20f
            text = "Make a command"
        })
        root.addView(TextView(this).apply {
            textSize = 13f
            text = "Example: name = rules, reply = Be nice! No spam.\n" +
                "Then anyone types ${prefs.prefix}rules in the group.\n\n" +
                "In the reply you can use {sender} {chat} {time} {date} {random}.\n" +
                "Write \\n for a new line. Put || between several replies and the bot picks one at random."
        })

        name = EditText(this).apply { hint = "Command name (no prefix, no spaces)" }
        reply = EditText(this).apply {
            hint = "What the bot answers"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
        }
        anywhere = CheckBox(this).apply { text = "Also answer when a message just contains this word (no prefix)" }
        root.addView(name)
        root.addView(reply)
        root.addView(anywhere)
        root.addView(Button(this).apply {
            text = "Save command"
            setOnClickListener {
                val n = name.text.toString().trim().lowercase()
                    .removePrefix(prefs.prefix).replace(Regex("\\s+"), "")
                val r = reply.text.toString().trim()
                if (n.isEmpty() || r.isEmpty()) {
                    Toast.makeText(ctx, "Fill in the name and the reply", Toast.LENGTH_SHORT).show()
                } else {
                    CustomCommands.put(prefs, Custom(n, r, anywhere.isChecked))
                    name.setText(""); reply.setText(""); anywhere.isChecked = false
                    Toast.makeText(ctx, "Saved ✅", Toast.LENGTH_SHORT).show()
                    render()
                }
            }
        })

        root.addView(TextView(this).apply { textSize = 20f; text = "\nYour commands" })
        customList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(customList)

        root.addView(TextView(this).apply {
            textSize = 20f
            text = "\nBuilt-in games (untick to turn off)"
        })
        builtinList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(builtinList)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val ctx = this
        customList.removeAllViews()
        val items = CustomCommands.all(prefs).sortedBy { it.name }
        if (items.isEmpty()) {
            customList.addView(TextView(this).apply { text = "None yet." })
        }
        items.forEach { c ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(TextView(this).apply {
                val preview = c.reply.replace("\n", " ").take(40)
                text = "${prefs.prefix}${c.name} → $preview" + if (c.anywhere) "  (word trigger)" else ""
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Button(this).apply {
                text = "Edit"
                setOnClickListener {
                    name.setText(c.name); reply.setText(c.reply); anywhere.isChecked = c.anywhere
                }
            })
            row.addView(Button(this).apply {
                text = "✕"
                setOnClickListener { CustomCommands.remove(prefs, c.name); render() }
            })
            customList.addView(row)
        }

        builtinList.removeAllViews()
        Games.builtins().forEach { g ->
            val key = g.names.first()
            builtinList.addView(CheckBox(this).apply {
                text = "${prefs.prefix}${g.usage} – ${g.desc}"
                isChecked = !CustomCommands.isDisabled(prefs, key)
                setOnCheckedChangeListener { _, v -> CustomCommands.setDisabled(prefs, key, !v) }
            })
        }
    }
}
