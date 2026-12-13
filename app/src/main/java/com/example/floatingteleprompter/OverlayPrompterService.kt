package com.example.floatingteleprompter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlin.math.roundToInt

class OverlayPrompterService : Service() {

    private lateinit var windowManager: WindowManager
    private var overlayView: View? = null
    private lateinit var layoutParams: WindowManager.LayoutParams

    private val handler = Handler(Looper.getMainLooper())
    private var isPlaying = false
    private var scrollAccumulator = 0f

    private var projectTitle = ""
    private var textColorHex = "#FFFFFF"
    private var fontIndex = 0
    private var fontSize = 18
    private var letterStep = 5
    private var lineStep = 13
    private var opacityStep = 7
    private var speed = 3

    private val scrollRunnable = object : Runnable {
        override fun run() {
            if (isPlaying) {
                val svPrompter = overlayView?.findViewById<ScrollView>(R.id.svPrompter)
                if (svPrompter != null) {
                    scrollAccumulator += speed * 0.45f
                    if (scrollAccumulator >= 1f) {
                        val pixels = scrollAccumulator.toInt()
                        svPrompter.smoothScrollBy(0, pixels)
                        scrollAccumulator -= pixels
                    }
                }
                handler.postDelayed(this, 16L)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForegroundNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        projectTitle = intent?.getStringExtra("title").orEmpty()
        val script = intent?.getStringExtra("script").orEmpty().ifBlank {
            "입력된 대본이 없습니다. 앱에서 대본을 작성해 주세요."
        }
        textColorHex = intent?.getStringExtra("text_color") ?: "#FFFFFF"
        fontIndex = intent?.getIntExtra("font_index", 0) ?: 0
        fontSize = (intent?.getIntExtra("font_size", 18) ?: 18).coerceIn(8, 44)
        letterStep = (intent?.getIntExtra("letter_step", 5) ?: 5).coerceIn(0, 25)
        lineStep = (intent?.getIntExtra("line_step", 13) ?: 13).coerceIn(10, 25)
        opacityStep = (intent?.getIntExtra("opacity_step", 7) ?: 7).coerceIn(1, 10)
        speed = (intent?.getIntExtra("speed", 3) ?: 3).coerceIn(1, 10)

        if (overlayView == null) {
            setupOverlayView()
        }
        overlayView?.findViewById<TextView>(R.id.tvPrompterScript)?.text = script
        val titleView = overlayView?.findViewById<TextView>(R.id.tvOverlayTitle)
        titleView?.text = if (projectTitle.isNotBlank()) "⠿ $projectTitle" else "⠿ 드래그 위치 이동"
        applyAllStyles()
        return START_NOT_STICKY
    }

    private fun setupOverlayView() {
        overlayView = LayoutInflater.from(this).inflate(R.layout.overlay_prompter, null)

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val initialWidth = dpToPx(320)
        val initialHeight = dpToPx(240)

        layoutParams = WindowManager.LayoutParams(
            initialWidth,
            initialHeight,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dpToPx(60)
        }

        overlayView?.layoutParams = ViewGroup.LayoutParams(initialWidth, initialHeight)

        val dragHandle = overlayView!!.findViewById<LinearLayout>(R.id.dragHandle)
        val resizeHandle = overlayView!!.findViewById<TextView>(R.id.resizeHandle)
        val btnToggleQuickStyle = overlayView!!.findViewById<TextView>(R.id.btnToggleQuickStyle)
        val quickStylePanel = overlayView!!.findViewById<LinearLayout>(R.id.quickStylePanel)
        val btnClose = overlayView!!.findViewById<TextView>(R.id.btnOverlayClose)

        val btnPlayPause = overlayView!!.findViewById<Button>(R.id.btnPlayPause)
        val btnReset = overlayView!!.findViewById<Button>(R.id.btnReset)
        val btnOpacityDown = overlayView!!.findViewById<Button>(R.id.btnOpacityDown)
        val btnOpacityUp = overlayView!!.findViewById<Button>(R.id.btnOpacityUp)
        val btnSpeedToggle = overlayView!!.findViewById<Button>(R.id.btnSpeedToggle)
        val svPrompter = overlayView!!.findViewById<ScrollView>(R.id.svPrompter)

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        dragHandle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    layoutParams.x = initialX + (event.rawX - initialTouchX).toInt()
                    layoutParams.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(overlayView, layoutParams)
                    true
                }
                else -> false
            }
        }

        val displayMetrics = resources.displayMetrics
        val minWidth = dpToPx(180)
        val maxWidth = displayMetrics.widthPixels - dpToPx(16)
        val minHeight = dpToPx(130)
        val maxHeight = (displayMetrics.heightPixels * 0.85f).toInt()

        var startWidth = 0
        var startHeight = 0
        var resizeStartTouchX = 0f
        var resizeStartTouchY = 0f

        resizeHandle.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startWidth = if (layoutParams.width > 0) layoutParams.width else (overlayView?.width ?: dpToPx(320))
                    startHeight = if (layoutParams.height > 0) layoutParams.height else (overlayView?.height ?: dpToPx(240))
                    resizeStartTouchX = event.rawX
                    resizeStartTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaX = (event.rawX - resizeStartTouchX).toInt()
                    val deltaY = (event.rawY - resizeStartTouchY).toInt()
                    val newWidth = (startWidth + deltaX).coerceIn(minWidth, maxWidth)
                    val newHeight = (startHeight + deltaY).coerceIn(minHeight, maxHeight)

                    layoutParams.width = newWidth
                    layoutParams.height = newHeight
                    overlayView?.layoutParams?.let { vp ->
                        vp.width = newWidth
                        vp.height = newHeight
                    }
                    windowManager.updateViewLayout(overlayView, layoutParams)
                    true
                }
                else -> false
            }
        }

        btnToggleQuickStyle.setOnClickListener {
            if (quickStylePanel.visibility == View.GONE) {
                quickStylePanel.visibility = View.VISIBLE
                btnToggleQuickStyle.text = "서식▴"
            } else {
                quickStylePanel.visibility = View.GONE
                btnToggleQuickStyle.text = "서식▾"
            }
        }

        overlayView!!.findViewById<TextView>(R.id.ovColorWhite).setOnClickListener {
            textColorHex = "#FFFFFF"; applyAllStyles()
        }
        overlayView!!.findViewById<TextView>(R.id.ovColorYellow).setOnClickListener {
            textColorHex = "#FFE600"; applyAllStyles()
        }
        overlayView!!.findViewById<TextView>(R.id.ovColorCyan).setOnClickListener {
            textColorHex = "#00F0FF"; applyAllStyles()
        }
        overlayView!!.findViewById<TextView>(R.id.ovColorGreen).setOnClickListener {
            textColorHex = "#5CFF5C"; applyAllStyles()
        }
        overlayView!!.findViewById<TextView>(R.id.ovColorPink).setOnClickListener {
            textColorHex = "#FF80DF"; applyAllStyles()
        }

        overlayView!!.findViewById<Button>(R.id.btnOvFontCycle).setOnClickListener {
            fontIndex = (fontIndex + 1) % FontHelper.fontNames.size
            applyAllStyles()
        }

        overlayView!!.findViewById<Button>(R.id.btnOvSizeDown).setOnClickListener {
            if (fontSize > 8) { fontSize = (fontSize - 2).coerceAtLeast(8); applyAllStyles() }
        }
        overlayView!!.findViewById<Button>(R.id.btnOvSizeUp).setOnClickListener {
            if (fontSize < 44) { fontSize = (fontSize + 2).coerceAtMost(44); applyAllStyles() }
        }

        overlayView!!.findViewById<Button>(R.id.btnOvLetterDown).setOnClickListener {
            if (letterStep > 0) { letterStep = (letterStep - 2).coerceAtLeast(0); applyAllStyles() }
        }
        overlayView!!.findViewById<Button>(R.id.btnOvLetterUp).setOnClickListener {
            if (letterStep < 25) { letterStep = (letterStep + 2).coerceAtMost(25); applyAllStyles() }
        }

        overlayView!!.findViewById<Button>(R.id.btnOvLineDown).setOnClickListener {
            if (lineStep > 10) { lineStep--; applyAllStyles() }
        }
        overlayView!!.findViewById<Button>(R.id.btnOvLineUp).setOnClickListener {
            if (lineStep < 25) { lineStep++; applyAllStyles() }
        }

        btnClose.setOnClickListener { stopSelf() }

        btnPlayPause.setOnClickListener {
            isPlaying = !isPlaying
            btnPlayPause.text = if (isPlaying) "정지" else "재생"
            if (isPlaying) {
                handler.post(scrollRunnable)
            } else {
                handler.removeCallbacks(scrollRunnable)
            }
        }

        btnReset.setOnClickListener {
            isPlaying = false
            btnPlayPause.text = "재생"
            handler.removeCallbacks(scrollRunnable)
            svPrompter.scrollTo(0, 0)
        }

        btnOpacityDown.setOnClickListener {
            if (opacityStep > 1) { opacityStep--; applyAllStyles() }
        }

        btnOpacityUp.setOnClickListener {
            if (opacityStep < 10) { opacityStep++; applyAllStyles() }
        }

        btnSpeedToggle.setOnClickListener {
            speed = if (speed >= 10) 1 else speed + 1
            btnSpeedToggle.text = "속도$speed"
        }

        windowManager.addView(overlayView, layoutParams)
    }

    private fun applyAllStyles() {
        val root = overlayView?.findViewById<FrameLayout>(R.id.overlayRoot) ?: return
        val tvScript = overlayView?.findViewById<TextView>(R.id.tvPrompterScript) ?: return

        val letterSpacing = (letterStep - 5) / 100f
        val lineMultiplier = lineStep / 10f
        val percent = opacityStep * 10

        tvScript.setTextColor(Color.parseColor(textColorHex))
        tvScript.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize.toFloat())
        tvScript.letterSpacing = letterSpacing
        tvScript.setLineSpacing(0f, lineMultiplier)
        val (tf, style) = FontHelper.applyFont(fontIndex)
        tvScript.setTypeface(tf, style)

        val alphaInt = ((percent / 100f) * 255).roundToInt().coerceIn(25, 255)
        root.setBackgroundColor(Color.argb(alphaInt, 0, 0, 0))

        overlayView?.findViewById<TextView>(R.id.tvOverlayOpacity)?.text = "${percent}%"
        overlayView?.findViewById<Button>(R.id.btnSpeedToggle)?.text = "속도$speed"
        overlayView?.findViewById<Button>(R.id.btnOvFontCycle)?.text = "폰트: ${FontHelper.fontNames[fontIndex].substringBefore(" ")}"
        overlayView?.findViewById<TextView>(R.id.tvOvSize)?.text = "$fontSize"
        overlayView?.findViewById<TextView>(R.id.tvOvLetter)?.text = String.format("%.2f", letterSpacing)
        overlayView?.findViewById<TextView>(R.id.tvOvLine)?.text = String.format("%.1f", lineMultiplier)
    }

    private fun startForegroundNotification() {
        val channelId = "prompter_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "플로팅 텔레프롬프터 실행 중",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("플로팅 텔레프롬프터")
            .setContentText("카메라 앱 위에 대본 창이 표시되고 있습니다.")
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .build()

        startForeground(1001, notification)
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    override fun onDestroy() {
        super.onDestroy()
        isPlaying = false
        handler.removeCallbacks(scrollRunnable)
        overlayView?.let {
            windowManager.removeView(it)
            overlayView = null
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
