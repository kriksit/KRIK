package com.krik.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.Color
import android.graphics.Typeface
import android.provider.OpenableColumns
import java.io.File

class MainActivity : Activity() {
    private lateinit var log: TextView
    private lateinit var input: EditText
    private var modelPath: String? = null

    external fun nativeLoadModel(path: String): String
    external fun nativeGenerate(prompt: String): String

    companion object {
        init { System.loadLibrary("krik") }
        private const val PICK_MODEL = 41
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LOW_PROFILE
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 24, 22, 18)
            setBackgroundColor(Color.rgb(8, 8, 8))
        }
        val title = TextView(this).apply {
            text = "KRIK"
            textSize = 34f
            setTextColor(Color.rgb(220, 20, 35))
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        root.addView(title, LinearLayout.LayoutParams(-1, -2))
        val subtitle = TextView(this).apply {
            text = "OFFLINE AI  •  LOCAL MODEL"
            textSize = 11f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        root.addView(subtitle)
        val choose = Button(this).apply {
            text = "ВЫБРАТЬ GGUF-МОДЕЛЬ"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(120, 0, 15))
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    type = "*/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                }
                startActivityForResult(intent, PICK_MODEL)
            }
        }
        root.addView(choose)
        log = TextView(this).apply {
            text = "Модель не загружена. Выбери файл GGUF.\n\nKRIK — ранняя тестовая сборка."
            textSize = 15f
            setTextColor(Color.rgb(220, 220, 220))
            setPadding(4, 18, 4, 18)
        }
        val scroll = ScrollView(this).apply { addView(log) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        input = EditText(this).apply {
            hint = "Напиши сообщение..."
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(35, 35, 35))
            setPadding(14, 12, 14, 12)
        }
        root.addView(input)
        val send = Button(this).apply {
            text = "ОТПРАВИТЬ"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(170, 0, 20))
            setOnClickListener {
                val prompt = input.text.toString().trim()
                if (prompt.isNotEmpty()) {
                    if (modelPath == null) appendText("\nСначала выбери GGUF-модель.")
                    else {
                        input.setText("")
                        appendText("\n\nТЫ: $prompt\nKRIK: думаю...")
                        Thread {
                            val answer = try { nativeGenerate(prompt) } catch (e: Exception) { "Ошибка: ${e.message}" }
                            runOnUiThread { appendText("\n$answer") }
                        }.start()
                    }
                }
            }
        }
        root.addView(send)
        setContentView(root)
    }

    private fun appendText(s: String) {
        log.append(s)
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_MODEL && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try {
                val file = File(filesDir, "model.gguf")
                contentResolver.openInputStream(uri).use { input ->
                    file.outputStream().use { output -> input?.copyTo(output) }
                }
                modelPath = file.absolutePath
                appendText("\n\nЗагружаю модель: ${file.name}...")
                Thread {
                    val result = nativeLoadModel(file.absolutePath)
                    runOnUiThread { appendText("\n$result") }
                }.start()
            } catch (e: Exception) {
                appendText("\nНе удалось открыть модель: ${e.message}")
            }
        }
    }
}
