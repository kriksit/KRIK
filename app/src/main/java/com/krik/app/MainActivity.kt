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
import java.io.File

class MainActivity : Activity() {
    private lateinit var log: TextView
    private lateinit var input: EditText
    private lateinit var sendButton: Button
    private lateinit var chooseButton: Button
    private lateinit var scroll: ScrollView
    private var modelReady = false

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

        chooseButton = Button(this).apply {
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
        root.addView(chooseButton)

        log = TextView(this).apply {
            text = "Модель не загружена. Выбери файл GGUF.\n\nKRIK — ранняя тестовая сборка."
            textSize = 15f
            setTextColor(Color.rgb(220, 220, 220))
            setPadding(4, 18, 4, 18)
        }
        scroll = ScrollView(this).apply { addView(log) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        input = EditText(this).apply {
            hint = "Напиши сообщение..."
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(35, 35, 35))
            setPadding(14, 12, 14, 12)
            isEnabled = false
        }
        root.addView(input)

        sendButton = Button(this).apply {
            text = "ОТПРАВИТЬ"
            isEnabled = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(170, 0, 20))
            setOnClickListener { sendMessage() }
        }
        root.addView(sendButton)
        setContentView(root)
    }

    private fun sendMessage() {
        val prompt = input.text.toString().trim()
        if (prompt.isEmpty() || !modelReady) return

        input.setText("")
        input.isEnabled = false
        sendButton.isEnabled = false
        chooseButton.isEnabled = false
        appendText("\n\nТЫ: $prompt\nKRIK: думаю...")
        Thread {
            val answer = try {
                nativeGenerate(prompt)
            } catch (e: Exception) {
                "Ошибка генерации: ${e.message ?: "неизвестная ошибка"}"
            }
            runOnUiThread {
                appendText("\n$answer")
                input.isEnabled = true
                sendButton.isEnabled = true
                chooseButton.isEnabled = true
                input.requestFocus()
            }
        }.start()
    }

    private fun appendText(s: String) {
        log.append(s)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_MODEL && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            modelReady = false
            input.isEnabled = false
            sendButton.isEnabled = false
            chooseButton.isEnabled = false
            appendText("\n\nКопирую и загружаю модель...")
            Thread {
                val result = try {
                    val file = File(filesDir, "model.gguf")
                    contentResolver.openInputStream(uri).use { source ->
                        requireNotNull(source) { "Не удалось открыть выбранный файл" }
                        file.outputStream().use { output -> source.copyTo(output) }
                    }
                    nativeLoadModel(file.absolutePath)
                } catch (e: Exception) {
                    "Ошибка загрузки: ${e.message ?: "неизвестная ошибка"}"
                }
                runOnUiThread {
                    modelReady = result.contains("Модель загружена")
                    appendText("\n$result")
                    input.isEnabled = modelReady
                    sendButton.isEnabled = modelReady
                    chooseButton.isEnabled = true
                }
            }.start()
        }
    }
}
