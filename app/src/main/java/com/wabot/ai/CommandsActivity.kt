package com.wabot.ai

import android.app.AlertDialog
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat

/** Make your own commands (simple text or JavaScript code), and switch built-in games on or off. */
class CommandsActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private lateinit var name: EditText
    private lateinit var reply: EditText
    private lateinit var anywhere: CheckBox
    private lateinit var advanced: SwitchCompat
    private lateinit var simpleHelp: TextView
    private lateinit var codeHelp: TextView
    private lateinit var exampleBtn: Button
    private lateinit var testBtn: Button
    private lateinit var customList: LinearLayout
    private lateinit var builtinList: LinearLayout
    private var exampleIdx = 0

    private val examples = listOf(
        """// random number
return sender + " rolled " + rand(1, 100);""",
        """// counts how many times it was used in this chat
var n = Number(get("count")) + 1;
set("count", n);
return "Used " + n + " times in this chat!";""",
        """// usage: choose pizza burger sushi
if (argv.length < 2) return "Usage: " + prefix + "choose a b c";
return "I choose: " + pick(argv);""",
        """// daily points game: 1 try each time, 20% jackpot
if (rand(1, 5) == 1) {
  addPoints(5);
  say("🎉 Jackpot " + sender + "! +5 points");
} else {
  say("No luck " + sender + " 😅");
}
return "Your points: " + points();"""
    )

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

        root.addView(TextView(this).apply { textSize = 20f; text = "Make a command" })

        simpleHelp = TextView(this).apply {
            textSize = 13f
            text = "Example: name = rules, reply = Be nice! No spam.\n" +
                "Then anyone types ${prefs.prefix}rules in the group.\n\n" +
                "In the reply you can use {sender} {chat} {time} {date} {random}.\n" +
                "Write \\n for a new line. Put || between several replies and the bot picks one at random."
        }
        root.addView(simpleHelp)

        codeHelp = TextView(this).apply {
            textSize = 13f
            text = "ADVANCED: the reply box is JavaScript code. It runs when the command is used.\n\n" +
                "Variables: sender, chat, text (full message), args (text after the command), argv (list of words), prefix.\n" +
                "Output: return \"text\"  or  say(\"text\") (say can be used many times).\n" +
                "Functions: rand(1,6)  pick([\"a\",\"b\"])  get(\"key\")  set(\"key\",value)  points()  addPoints(5)  time()  date()\n" +
                "get/set save text per chat and stay after restarts (get returns \"\" if nothing saved).\n" +
                "Normal JavaScript works too: if, for, functions, arrays, Math, JSON, string methods.\n" +
                "Scripts that run longer than 1.5 seconds are stopped."
        }
        root.addView(codeHelp)

        name = EditText(this).apply { hint = "Command name (no prefix, no spaces)" }
        reply = EditText(this).apply { minLines = 4 }
        anywhere = CheckBox(this).apply { text = "Also answer when a message just contains this word (no prefix)" }
        advanced = SwitchCompat(this).apply {
            text = "Advanced command (use code)"
            setPadding(0, pad / 2, 0, pad / 2)
            setOnCheckedChangeListener { _, v -> updateMode(v) }
        }
        exampleBtn = Button(this).apply {
            text = "Insert example code"
            setOnClickListener {
                reply.setText(examples[exampleIdx % examples.size])
                exampleIdx++
            }
        }
        testBtn = Button(this).apply {
            text = "Test code"
            setOnClickListener {
                val out = ScriptEngine.run(reply.text.toString(), prefs, "test", "You", "${prefs.prefix}test a b c", "a b c")
                AlertDialog.Builder(ctx).setTitle("Test result (args = a b c)")
                    .setMessage(if (out.isBlank()) "(no reply)" else out)
                    .setPositiveButton("OK", null).show()
            }
        }

        root.addView(advanced)
        root.addView(name)
        root.addView(reply)
        root.addView(exampleBtn)
        root.addView(testBtn)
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
                    CustomCommands.put(prefs, Custom(n, r, anywhere.isChecked, advanced.isChecked))
                    name.setText(""); reply.setText(""); anywhere.isChecked = false; advanced.isChecked = false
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

        updateMode(false)
    }

    private fun updateMode(adv: Boolean) {
        simpleHelp.visibility = if (adv) View.GONE else View.VISIBLE
        codeHelp.visibility = if (adv) View.VISIBLE else View.GONE
        exampleBtn.visibility = if (adv) View.VISIBLE else View.GONE
        testBtn.visibility = if (adv) View.VISIBLE else View.GONE
        reply.hint = if (adv) "JavaScript code" else "What the bot answers"
        reply.typeface = if (adv) Typeface.MONOSPACE else Typeface.DEFAULT
        reply.inputType = if (adv) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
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
                val preview = if (c.advanced) "[code]" else c.reply.replace("\n", " ").take(40)
                text = "${prefs.prefix}${c.name} → $preview" + if (c.anywhere) "  (word trigger)" else ""
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Button(this).apply {
                text = "Edit"
                setOnClickListener {
                    advanced.isChecked = c.advanced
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
