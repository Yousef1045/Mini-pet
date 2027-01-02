package com.example.minipet

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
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
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

enum class PetState { IDLE, WORKING, DONE, SLEEPING, DRAGGED }

class PetOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var rootView: LinearLayout
    private lateinit var bubbleText: TextView
    private lateinit var avatarView: ImageView
    private lateinit var params: WindowManager.LayoutParams

    private val handler = Handler(Looper.getMainLooper())
    private var currentState = PetState.IDLE
    private var walkAnimator: ValueAnimator? = null
    private var isDragging = false

    private val idleMessages = listOf(
        "أتمشى بين التطبيقات! 🚶",
        "إيش نفتح اليوم؟",
        "واقف هنا شوية 😎",
        "منور الشاشة!"
    )

    private val roamRunnable: Runnable = object : Runnable {
        override fun run() {
            if (currentState == PetState.IDLE && !isDragging) {
                walkToRandomSpot()
            }
            val nextDelay = Random.nextLong(4500L, 8500L)
            handler.postDelayed(this, nextDelay)
        }
    }

    private val sleepRunnable = Runnable {
        if (currentState == PetState.IDLE && !isDragging) {
            stopWalking()
            applyState(PetState.SLEEPING, "Zzz... نايم شوية")
        }
    }

    private val resetToIdleRunnable = Runnable {
        if (currentState != PetState.WORKING) {
            applyState(PetState.IDLE, null)
            scheduleSleep()
            startRoaming()
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        startAsForeground()
        setupOverlay()
        scheduleSleep()
        startRoaming()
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
            .setContentTitle("الشخصية تتجول على الشاشة")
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
            layoutParams = LinearLayout.LayoutParams(dpToPx(115), dpToPx(115))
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
            y = 450
        }

        setupTouchListener()
        windowManager.addView(rootView, params)
    }

    private fun walkToRandomSpot() {
        val dm = resources.displayMetrics
        val petW = dpToPx(120)
        val petH = dpToPx(150)

        val minX = 16
        val maxX = (dm.widthPixels - petW - 16).coerceAtLeast(minX + 10)
        val minY = dpToPx(90)
        val maxY = (dm.heightPixels - petH - dpToPx(90)).coerceAtLeast(minY + 10)

        val startX = params.x
        val startY = params.y
        val targetX = Random.nextInt(minX, maxX)
        val targetY = Random.nextInt(minY, maxY)

        // يلتفت باتجاه المشي
        avatarView.scaleX = if (targetX >= startX) 1f else -1f

        val duration = Random.nextLong(1600L, 2800L)
        stopWalking()
        walkAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            this.duration = duration
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                val bob = (sin(f * Math.PI * 5) * dpToPx(8)).toInt()
                params.x = (startX + (targetX - startX) * f).toInt()
                params.y = (startY + (targetY - startY) * f).toInt() - abs(bob)
                safeUpdateLayout()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (currentState == PetState.IDLE && !isDragging && Random.nextInt(100) < 40) {
                        val msg = idleMessages.random()
                        showBubble(msg)
                        avatarView.setImageResource(R.drawable.pet_wave)
                        handler.postDelayed({
                            if (currentState == PetState.IDLE && !isDragging) {
                                avatarView.setImageResource(R.drawable.pet_idle)
                                bubbleText.visibility = View.GONE
                            }
                        }, 2000L)
                    }
                }
            })
            start()
        }
    }

    private fun safeUpdateLayout() {
        try {
            if (::rootView.isInitialized && rootView.isAttachedToWindow) {
                windowManager.updateViewLayout(rootView, params)
            }
        } catch (_: Exception) {}
    }

    private fun startRoaming() {
        handler.removeCallbacks(roamRunnable)
        handler.postDelayed(roamRunnable, 1500L)
    }

    private fun stopWalking() {
        walkAnimator?.cancel()
        walkAnimator = null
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
                    isDragging = true
                    stopWalking()
                    handler.removeCallbacks(roamRunnable)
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
                        avatarView.scaleX = 1f
                        applyState(PetState.DRAGGED, if (dy < -40) "على فين كده؟!" else "نزلني!")
                        params.x = initialX + dx
                        params.y = initialY + dy
                        safeUpdateLayout()
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    isDragging = false
                    avatarView.scaleX = 1f
                    if (!moved) {
                        showBubble("منور يا باشا! 👋")
                        avatarView.setImageResource(R.drawable.pet_wave)
                        handler.postDelayed(resetToIdleRunnable, 2500L)
                    } else {
                        applyState(PetState.IDLE, "وصلنا!")
                        handler.postDelayed(resetToIdleRunnable, 1500L)
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun applyState(state: PetState, message: String?) {
        currentState = state
        if (state != PetState.IDLE) avatarView.scaleX = 1f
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
        handler.postDelayed(sleepRunnable, 45_000L) // ينام بعد 45 ثانية من غير لمس
    }

    override fun onDestroy() {
        super.onDestroy()
        stopWalking()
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
                    pet.stopWalking()
                    pet.handler.removeCallbacks(pet.roamRunnable)
                    pet.handler.removeCallbacks(pet.sleepRunnable)
                    pet.handler.removeCallbacks(pet.resetToIdleRunnable)
                    pet.applyState(state, message)
                    if (state == PetState.DONE) {
                        pet.handler.postDelayed(pet.resetToIdleRunnable, 4000L)
                    } else if (state == PetState.IDLE) {
                        pet.scheduleSleep()
                        pet.startRoaming()
                    }
                }
            }
        }
    }
}
