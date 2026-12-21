package com.wabot.ai

import android.os.Bundle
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

class GroupsActivity : AppCompatActivity() {
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Groups & Communities"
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
            textSize = 14f
            text = "Tick the groups / communities where the bot should answer.\n\n" +
                "WhatsApp does not let apps list your chats, so a group shows up here automatically the first time " +
                "a message notification from it arrives (notifications must be on). You can also add a chat by typing its exact name."
        })

        val name = EditText(this).apply { hint = "Exact group / community name" }
        val community = CheckBox(this).apply { text = "This is a Community" }
        root.addView(name)
        root.addView(community)
        root.addView(Button(this).apply {
            text = "Add"
            setOnClickListener {
                val n = name.text.toString().trim()
                if (n.isEmpty()) {
                    Toast.makeText(ctx, "Type a name first", Toast.LENGTH_SHORT).show()
                } else {
                    GroupStore.add(ctx, n, if (community.isChecked) "community" else "group", true)
                    name.setText("")
                    render()
                }
            }
        })

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(Button(this).apply {
            text = "Enable all"
            setOnClickListener { GroupStore.setAll(ctx, true); render() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Button(this).apply {
            text = "Disable all"
            setOnClickListener { GroupStore.setAll(ctx, false); render() }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(row)

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(list)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val ctx = this
        list.removeAllViews()
        val items = GroupStore.all(this).sortedBy { it.name.lowercase() }
        if (items.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "\nNo chats yet. Send a message in a group (from another phone) or add one by name above."
            })
            return
        }
        items.forEach { g ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(CheckBox(this).apply {
                text = g.name
                isChecked = g.enabled
                setOnCheckedChangeListener { _, v -> GroupStore.setEnabled(ctx, g.name, v) }
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Button(this).apply {
                text = if (g.type == "community") "Community" else "Group"
                setOnClickListener {
                    GroupStore.setType(ctx, g.name, if (g.type == "community") "group" else "community")
                    render()
                }
            })
            row.addView(Button(this).apply {
                text = "✕"
                setOnClickListener { GroupStore.remove(ctx, g.name); render() }
            })
            list.addView(row)
        }
    }
}
