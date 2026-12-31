package com.example.minipet

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 80, 48, 48)
        }

        val btnStart = Button(this).apply { text = "تشغيل الشخصية العائمة" }
        val btnStop = Button(this).apply { text = "إيقاف الشخصية" }

        val keyInput = EditText(this).apply {
            hint = "الصق مفتاح Gemini API من Google AI Studio"
        }

        val promptInput = EditText(this).apply {
            hint = "اكتب مهمة أو سؤال لـ Gemini..."
        }

        val btnAsk = Button(this).apply { text = "اسأل Gemini" }

        val resultText = TextView(this).apply {
            textSize = 15f
            setPadding(0, 24, 0, 0)
        }

        btnStart.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
                Toast.makeText(this, "فعّل إذن الظهور فوق التطبيقات أولاً", Toast.LENGTH_LONG).show()
            } else {
                ContextCompat.startForegroundService(this, Intent(this, PetOverlayService::class.java))
            }
        }

        btnStop.setOnClickListener {
            stopService(Intent(this, PetOverlayService::class.java))
        }

        btnAsk.setOnClickListener {
            val apiKey = keyInput.text.toString().trim()
            val prompt = promptInput.text.toString().trim()
            if (apiKey.isEmpty() || prompt.isEmpty()) {
                Toast.makeText(this, "أدخل المفتاح والسؤال", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            PetOverlayService.updateState(PetState.WORKING, "Gemini شغال، وأنا معاه!")
            resultText.text = "جاري التفكير..."

            GeminiClient.ask(apiKey, prompt) { answer ->
                runOnUiThread {
                    resultText.text = answer
                    PetOverlayService.updateState(PetState.DONE, "Gemini خلّص! ✅")
                }
            }
        }

        container.addView(btnStart)
        container.addView(btnStop)
        container.addView(keyInput)
        container.addView(promptInput)
        container.addView(btnAsk)
        container.addView(resultText)

        setContentView(ScrollView(this).apply { addView(container) })
    }
}
