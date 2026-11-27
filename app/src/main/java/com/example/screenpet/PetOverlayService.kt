package com.example.screenpet

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlin.math.abs

class PetOverlayService : Service() {

    companion object {
        const val ACTION_PLAY_CATEGORY = "com.example.screenpet.ACTION_PLAY_CATEGORY"
        const val ACTION_PLAY_INDEX = "com.example.screenpet.ACTION_PLAY_INDEX"
        const val ACTION_STOP_PET = "com.example.screenpet.ACTION_STOP_PET"
        const val EXTRA_CATEGORY = "extra_category"
        const val EXTRA_ANIM_INDEX = "extra_anim_index"

        fun startWithCategory(context: Context, category: PetCategory) {
            val intent = Intent(context, PetOverlayService::class.java).apply {
                action = ACTION_PLAY_CATEGORY
                putExtra(EXTRA_CATEGORY, category.name)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private lateinit var windowManager: WindowManager
    private lateinit var containerView: FrameLayout
    private lateinit var petImageView: ImageView
    private lateinit var emoteBubble: TextView
    private lateinit var overlayParams: WindowManager.LayoutParams

    private lateinit var engine: PetOverlayEngine
    private val handler = Handler(Looper.getMainLooper())
    private var lastTickMs = 0L

    private val frameRunnable = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            val dt = if (lastTickMs == 0L) 16L else (now - lastTickMs).coerceAtLeast(1L)
            lastTickMs = now

            val state = engine.step(now, dt)
            applyStateToViews(state)

            handler.postDelayed(this, 16L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val now = SystemClock.uptimeMillis()
        when (intent?.action) {
            ACTION_STOP_PET -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PLAY_CATEGORY -> {
                val catName = intent.getStringExtra(EXTRA_CATEGORY)
                val cat = PetCategory.entries.firstOrNull { it.name == catName } ?: PetCategory.WAVE
                if (::engine.isInitialized) {
                    engine.triggerRandomFromCategory(cat, now)
                }
            }
            ACTION_PLAY_INDEX -> {
                val idx = intent.getIntExtra(EXTRA_ANIM_INDEX, 0).coerceIn(0, AnimationCatalog.all.lastIndex)
                if (::engine.isInitialized) {
                    engine.playAnimation(AnimationCatalog.all[idx], now)
                }
            }
        }
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val metrics = resources.displayMetrics
        val density = metrics.density

        val petWidthPx = (128 * density).toInt()
        val petHeightPx = (180 * density).toInt()
        val bubbleTopPx = (28 * density).toInt()

        engine = PetOverlayEngine(
            screenWidth = metrics.widthPixels,
            screenHeight = metrics.heightPixels,
            viewWidth = petWidthPx,
            viewHeight = petHeightPx + bubbleTopPx
        )

        emoteBubble = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding((10 * density).toInt(), (4 * density).toInt(), (10 * density).toInt(), (4 * density).toInt())
            background = GradientDrawable().apply {
                setColor(0xCC1E1E26.toInt())
                cornerRadius = 14f * density
            }
            alpha = 0f
        }

        // Smooth bilinear filtering enabled for high-res 3D character artwork
        val bmp = BitmapFactory.decodeResource(resources, R.drawable.pet_sprite)
        val smoothDrawable = BitmapDrawable(resources, bmp).apply {
            isFilterBitmap = true
        }

        petImageView = ImageView(this).apply {
            setImageDrawable(smoothDrawable)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        containerView = FrameLayout(this).apply {
            addView(
                petImageView,
                FrameLayout.LayoutParams(petWidthPx, petHeightPx).apply {
                    topMargin = bubbleTopPx
                    gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
                }
            )
            addView(
                emoteBubble,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                }
            )
        }

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        overlayParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = engine.x.toInt()
            y = engine.y.toInt()
        }

        attachTouchListener()
        windowManager.addView(containerView, overlayParams)
        lastTickMs = SystemClock.uptimeMillis()
        handler.post(frameRunnable)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachTouchListener() {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var startWinX = 0
        var startWinY = 0
        var downRawX = 0f
        var downRawY = 0f
        var movedBeyondSlop = false

        containerView.setOnTouchListener { _, event ->
            val now = SystemClock.uptimeMillis()
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    movedBeyondSlop = false
                    startWinX = overlayParams.x
                    startWinY = overlayParams.y
                    downRawX = event.rawX
                    downRawY = event.rawY

                    val relYInPet = (event.y - petImageView.top).coerceAtLeast(0f)
                    engine.onTouchDown(event.x, relYInPet, now)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        movedBeyondSlop = true
                    }
                    if (movedBeyondSlop) {
                        engine.onDragMove(startWinX + dx, startWinY + dy)
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    engine.onTouchUp(wasTap = !movedBeyondSlop, nowMs = now)
                    true
                }

                else -> false
            }
        }
    }

    private fun applyStateToViews(state: EngineFrameState) {
        val dm = resources.displayMetrics
        engine.updateScreenBounds(
            width = dm.widthPixels,
            height = dm.heightPixels,
            petW = containerView.width.takeIf { it > 0 } ?: petImageView.width,
            petH = containerView.height.takeIf { it > 0 } ?: petImageView.height
        )

        if (overlayParams.x != state.x || overlayParams.y != state.y) {
            overlayParams.x = state.x
            overlayParams.y = state.y
            windowManager.updateViewLayout(containerView, overlayParams)
        }

        petImageView.translationX = state.translationX
        petImageView.translationY = state.translationY
        petImageView.rotation = state.rotationDeg
        petImageView.scaleX = state.scaleX
        petImageView.scaleY = state.scaleY

        if (state.emoteText != null) {
            emoteBubble.text = state.emoteText
            emoteBubble.alpha = 1f
        } else {
            emoteBubble.alpha = 0f
        }
    }

    private fun startForegroundNotification() {
        val channelId = "ultra_screen_pet_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Ultra Screen Pet",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Ultra Screen Pet (${AnimationCatalog.all.size} anims)")
            .setContentText("Tap ears, face, bell, tail, or body to interact.")
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notification)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(frameRunnable)
        if (::containerView.isInitialized) {
            try { windowManager.removeView(containerView) } catch (_: Exception) {}
        }
    }
}
