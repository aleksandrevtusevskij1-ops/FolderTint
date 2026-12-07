package com.foldertint

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var enabledSwitch: Switch
    private lateinit var preview: View
    private lateinit var hexField: EditText
    private lateinit var permissionButton: Button
    private lateinit var seekR: SeekBar
    private lateinit var seekG: SeekBar
    private lateinit var seekB: SeekBar
    private lateinit var seekA: SeekBar
    private lateinit var labelR: TextView
    private lateinit var labelG: TextView
    private lateinit var labelB: TextView
    private lateinit var labelA: TextView

    private var updating = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        load()
    }

    override fun onResume() {
        super.onResume()
        permissionButton.visibility = if (Settings.System.canWrite(this)) View.GONE else View.VISIBLE
        load()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }

        root.addView(TextView(this).apply {
            text = "Фон папки"
            textSize = 26f
        })
        root.addView(TextView(this).apply {
            text = "Цвет и прозрачность подложки закрытой папки на рабочем столе."
            textSize = 14f
            setPadding(0, dp(4), 0, dp(16))
        })

        permissionButton = Button(this).apply {
            text = "Выдать доступ к системным настройкам"
            setOnClickListener {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))
                )
            }
        }
        root.addView(permissionButton)

        enabledSwitch = Switch(this).apply {
            text = "Включить"
            textSize = 18f
            setPadding(0, dp(8), 0, dp(8))
            setOnCheckedChangeListener { _, _ -> if (!updating) save() }
        }
        root.addView(enabledSwitch)

        preview = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(90)).apply {
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
        }
        root.addView(preview)

        hexField = EditText(this).apply {
            hint = "Цвет, например 000000"
            setSingleLine()
            gravity = Gravity.CENTER_VERTICAL
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    if (updating) return
                    val t = s?.toString()?.trim()?.removePrefix("#") ?: return
                    if (t.length == 6) {
                        val c = t.toIntOrNull(16) ?: return
                        updating = true
                        seekR.progress = (c shr 16) and 0xFF
                        seekG.progress = (c shr 8) and 0xFF
                        seekB.progress = c and 0xFF
                        updating = false
                        updatePreviewAndLabels()
                        save()
                    }
                }
            })
        }
        root.addView(hexField)

        labelR = label(root)
        seekR = seek(root, 255)
        labelG = label(root)
        seekG = seek(root, 255)
        labelB = label(root)
        seekB = seek(root, 255)
        labelA = label(root)
        seekA = seek(root, 100)

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(16), 0, 0)
        }
        buttons.addView(Button(this).apply {
            text = "Убрать фон"
            setOnClickListener {
                updating = true
                seekA.progress = 0
                enabledSwitch.isChecked = true
                updating = false
                updatePreviewAndLabels()
                save()
            }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        buttons.addView(Button(this).apply {
            text = "Сбросить"
            setOnClickListener {
                val d = TintSettings.DEFAULT
                show(d)
                save()
            }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(buttons)

        root.addView(TextView(this).apply {
            text = "После изменения перелистните рабочий стол или заблокируйте и разблокируйте телефон, " +
                "чтобы папка перерисовалась. Если ничего не меняется, перезапустите лаунчер."
            textSize = 13f
            setPadding(0, dp(16), 0, 0)
        })

        return ScrollView(this).apply { addView(root) }
    }

    private fun label(parent: LinearLayout): TextView = TextView(this).apply {
        textSize = 15f
        setPadding(0, dp(12), 0, 0)
        parent.addView(this)
    }

    private fun seek(parent: LinearLayout, max: Int): SeekBar = SeekBar(this).apply {
        this.max = max
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (updating) return
                updatePreviewAndLabels()
                if (fromUser) {
                    updating = true
                    hexField.setText(String.format("%06X", currentColor()))
                    updating = false
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                save()
            }
        })
        parent.addView(this)
    }

    private fun currentColor(): Int =
        Color.rgb(seekR.progress, seekG.progress, seekB.progress) and 0xFFFFFF

    private fun updatePreviewAndLabels() {
        labelR.text = "Красный: ${seekR.progress}"
        labelG.text = "Зелёный: ${seekG.progress}"
        labelB.text = "Синий: ${seekB.progress}"
        labelA.text = "Непрозрачность: ${seekA.progress}%"
        val argb = TintSettings.Values(true, currentColor(), seekA.progress).argb()
        preview.background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(argb)
            setStroke(dp(1), Color.GRAY)
        }
    }

    private fun show(v: TintSettings.Values) {
        updating = true
        enabledSwitch.isChecked = v.enabled
        seekR.progress = (v.color shr 16) and 0xFF
        seekG.progress = (v.color shr 8) and 0xFF
        seekB.progress = v.color and 0xFF
        seekA.progress = v.alpha
        hexField.setText(String.format("%06X", v.color and 0xFFFFFF))
        updating = false
        updatePreviewAndLabels()
    }

    private fun load() {
        show(TintSettings.read(contentResolver))
    }

    private fun save() {
        val v = TintSettings.Values(enabledSwitch.isChecked, currentColor(), seekA.progress)
        if (!TintSettings.write(contentResolver, v)) {
            Toast.makeText(this, "Нужен доступ к системным настройкам", Toast.LENGTH_LONG).show()
            permissionButton.visibility = View.VISIBLE
        }
    }
}
