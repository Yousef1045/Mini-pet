package com.example.minipet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

enum class PetState { IDLE, WORKING, DONE, SLEEPING, DRAGGED }

class PetOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var rootView: LinearLayout
    private lateinit var bubbleText: TextView
    private lateinit var avatarView: ImageView
    private lateinit var params: WindowManager.LayoutParams

    private val handler = Handler(Looper.getMainLooper())
    private var currentState = PetState.IDLE

    private val sleepRunnable = Runnable {
        if (currentState == PetState.IDLE) {
            applyState(PetState.SLEEPING, "Zzz... نايم شوية")
        }
    }

    private val resetToIdleRunnable = Runnable {
        if (currentState != PetState.WORKING) {
            applyState(PetState.IDLE, null)
            scheduleSleep()
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        startAsForeground()
        setupOverlay()
        scheduleSleep()
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    private fun startAsForeground() {
        val channelId = "mini_pet_channel"
        val channel = NotificationChannel(
            channelId,
            "Mini Pet",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)

        val notification = Notification.Builder(this, channelId)
            .setContentTitle("الشخصية شغالة على الشاشة")
            .setContentText("أغلقها من التطبيق لإيقافها")
            .setSmallIcon(android.R.drawable.sym_def_app_icon)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notification)
        }
    }

    private fun setupOverlay() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        rootView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val bubbleBg = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = 28f
            setStroke(2, Color.parseColor("#DDDDDD"))
        }

        bubbleText = TextView(this).apply {
            background = bubbleBg
            setTextColor(Color.BLACK)
            textSize = 13f
            setPadding(24, 12, 24, 12)
            visibility = View.GONE
        }

        avatarView = ImageView(this).apply {
            setImageResource(R.drawable.pet_idle)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dpToPx(130), dpToPx(130))
        }

        rootView.addView(bubbleText)
        rootView.addView(avatarView)

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 120
            y = 400
        }

        setupTouchListener()
        windowManager.addView(rootView, params)
    }

    private fun setupTouchListener() {
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        avatarView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    handler.removeCallbacks(sleepRunnable)
                    handler.removeCallbacks(resetToIdleRunnable)
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true
                        applyState(PetState.DRAGGED, if (dy < -40) "على فين كده؟!" else "نزلني!")
                        params.x = initialX + dx
                        params.y = initialY + dy
                        windowManager.updateViewLayout(rootView, params)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        showBubble("منور يا باشا! 👋")
                        avatarView.setImageResource(R.drawable.pet_wave)
                        handler.postDelayed(resetToIdleRunnable, 2500)
                    } else {
                        applyState(PetState.IDLE, "وصلنا!")
                        handler.postDelayed(resetToIdleRunnable, 1500)
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun applyState(state: PetState, message: String?) {
        currentState = state
        val resId = when (state) {
            PetState.IDLE -> R.drawable.pet_idle
            PetState.WORKING -> R.drawable.pet_working
            PetState.DONE -> R.drawable.pet_done
            PetState.SLEEPING -> R.drawable.pet_sleep
            PetState.DRAGGED -> R.drawable.pet_drag
        }
        avatarView.setImageResource(resId)
        if (message != null) {
            showBubble(message)
        } else {
            bubbleText.visibility = View.GONE
        }
    }

    private fun showBubble(text: String) {
        bubbleText.text = text
        bubbleText.visibility = View.VISIBLE
    }

    private fun scheduleSleep() {
        handler.removeCallbacks(sleepRunnable)
        handler.postDelayed(sleepRunnable, 20_000L)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        if (::rootView.isInitialized) windowManager.removeView(rootView)
        instance = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private var instance: PetOverlayService? = null

        fun updateState(state: PetState, message: String? = null) {
            Handler(Looper.getMainLooper()).post {
                instance?.let { pet ->
                    pet.handler.removeCallbacks(pet.sleepRunnable)
                    pet.handler.removeCallbacks(pet.resetToIdleRunnable)
                    pet.applyState(state, message)
                    if (state == PetState.DONE) {
                        pet.handler.postDelayed(pet.resetToIdleRunnable, 4000)
                    } else if (state == PetState.IDLE) {
                        pet.scheduleSleep()
                    }
                }
            }
        }
    }
}
