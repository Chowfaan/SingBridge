package com.responseapi.singbridge

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

class MainActivity : Activity() {

    private lateinit var urlInput: EditText
    private lateinit var statusDot: View
    private lateinit var statusText: TextView
    private lateinit var batteryText: TextView
    private lateinit var urlText: TextView
    private lateinit var toggleBtn: Button
    private val handler = Handler(Looper.getMainLooper())
    private var logListener: ((String) -> Unit)? = null
    private var lastState = -1
    private var dotColor = 0
    private var colorAnim: ValueAnimator? = null
    private var dotScaleX: SpringAnimation? = null
    private var dotScaleY: SpringAnimation? = null
    private val refreshTask = object : Runnable {
        override fun run() {
            updateStatus()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val root = findViewById<View>(R.id.root)
        val basePad = resources.getDimensionPixelSize(R.dimen.screen_padding)
        if (Build.VERSION.SDK_INT >= 29) {
            root.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                v.setPadding(
                    bars.left + basePad,
                    bars.top + basePad,
                    bars.right + basePad,
                    bars.bottom + basePad
                )
                insets
            }
        }
        AppLog.init(this)
        AppLog.clear()
        AppLog.add("界面打开 pid=${Process.myPid()}")
        urlInput = findViewById(R.id.url_input)
        statusDot = findViewById(R.id.status_dot)
        statusText = findViewById(R.id.status_text)
        batteryText = findViewById(R.id.battery_text)
        urlText = findViewById(R.id.url_text)
        toggleBtn = findViewById(R.id.toggle_btn)
        SpringPress.attach(toggleBtn)
        SpringPress.attach(batteryText)
        if (highContrast()) {
            findViewById<View>(R.id.status_card).setBackgroundResource(R.drawable.bg_surface_solid)
        }
        val logView = findViewById<TextView>(R.id.log_view)
        val logScroll = findViewById<ScrollView>(R.id.log_scroll)
        val listener: (String) -> Unit = { snapshot ->
            handler.post {
                val viewport = logScroll.height
                val follow = viewport == 0 || logScroll.scrollY + viewport >= logView.height - viewport / 4
                logView.text = snapshot
                if (follow) {
                    logScroll.fullScroll(View.FOCUS_DOWN)
                }
            }
        }
        logListener = listener
        AppLog.addListener(listener)
        val sp = getSharedPreferences("cfg", MODE_PRIVATE)
        urlInput.setText(sp.getString("sub_url", ""))

        toggleBtn.setOnClickListener {
            if (ConverterService.activePort > 0) {
                val intent = Intent(this, ConverterService::class.java)
                intent.action = ConverterService.ACTION_STOP
                startService(intent)
                toggleBtn.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                return@setOnClickListener
            }
            val url = urlInput.text.toString().trim()
            if (url.isEmpty()) {
                Toast.makeText(this, R.string.need_url, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            sp.edit().putString("sub_url", url).apply()
            requestBatteryExemption()
            val intent = Intent(this, ConverterService::class.java)
            intent.action = ConverterService.ACTION_START
            startForegroundService(intent)
            requestNotificationPermission()
            toggleBtn.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            updateStatus()
        }

        batteryText.setOnClickListener { requestBatteryExemption() }

        val copyAddrBtn = findViewById<Button>(R.id.copy_addr_btn)
        SpringPress.attach(copyAddrBtn)
        copyAddrBtn.setOnClickListener {
            val port = ConverterService.activePort
            if (port == 0) {
                Toast.makeText(this, R.string.not_running, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            copy("http://127.0.0.1:$port/sub")
        }

        val copyLogBtn = findViewById<Button>(R.id.copylog_btn)
        SpringPress.attach(copyLogBtn)
        copyLogBtn.setOnClickListener {
            copy(AppLog.snapshot())
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(refreshTask)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(refreshTask)
    }

    override fun onDestroy() {
        super.onDestroy()
        logListener?.let { AppLog.removeListener(it) }
        dotScaleX?.cancel()
        dotScaleY?.cancel()
        colorAnim?.cancel()
    }

    private fun copy(text: String) {
        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("singbridge", text))
        Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
        toggleBtn.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    private fun requestBatteryExemption() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            @Suppress("BatteryLife")
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
            )
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        }
    }

    private fun updateStatus() {
        val port = ConverterService.activePort
        val err = ConverterService.lastError
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        val exempt = pm.isIgnoringBatteryOptimizations(packageName)
        batteryText.text = if (exempt) getString(R.string.battery_exempt) else getString(R.string.battery_ask)
        batteryText.setTextColor(getColor(if (exempt) R.color.ok_text else R.color.warn_text))
        val state = when {
            port > 0 -> STATE_RUNNING
            err != null -> STATE_ERROR
            else -> STATE_STOPPED
        }
        if (state == lastState) {
            when (state) {
                STATE_RUNNING -> {
                    val addr = "http://127.0.0.1:$port/sub"
                    if (urlText.text.toString() != addr) {
                        urlText.text = addr
                    }
                }
                STATE_ERROR -> {
                    val message = getString(R.string.status_error) + " · " + err
                    if (statusText.text.toString() != message) {
                        statusText.text = message
                    }
                }
            }
            return
        }
        lastState = state
        when (state) {
            STATE_RUNNING -> showState(
                R.color.ok,
                getString(R.string.status_running),
                getString(R.string.btn_stop),
                "http://127.0.0.1:$port/sub"
            )
            STATE_ERROR -> showState(
                R.color.error,
                getString(R.string.status_error) + " · " + err,
                getString(R.string.btn_start),
                null
            )
            else -> showState(
                R.color.dot_idle,
                getString(R.string.status_stopped),
                getString(R.string.btn_start),
                null
            )
        }
        bounceDot()
    }

    private fun showState(dotColorRes: Int, status: String, button: String, addr: String?) {
        animateDot(getColor(dotColorRes))
        statusText.text = status
        urlText.text = addr ?: "—"
        urlText.setTextColor(getColor(if (addr != null) R.color.text_primary else R.color.text_secondary))
        toggleBtn.text = button
    }

    private fun reducedMotion(): Boolean =
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    private fun highContrast(): Boolean =
        Settings.Secure.getInt(contentResolver, "high_text_contrast_enabled", 0) == 1

    private fun bounceDot() {
        if (reducedMotion()) {
            statusDot.scaleX = 1f
            statusDot.scaleY = 1f
            return
        }
        dotScaleX?.cancel()
        dotScaleY?.cancel()
        val force = SpringForce(1f).setDampingRatio(1f).setStiffness(600f)
        statusDot.scaleX = 0.85f
        statusDot.scaleY = 0.85f
        dotScaleX = SpringAnimation(statusDot, DynamicAnimation.SCALE_X, 1f).setSpring(force).also { it.start() }
        dotScaleY = SpringAnimation(statusDot, DynamicAnimation.SCALE_Y, 1f).setSpring(force).also { it.start() }
    }

    private fun animateDot(target: Int) {
        colorAnim?.cancel()
        if (reducedMotion()) {
            dotColor = target
            statusDot.background?.setTint(target)
            return
        }
        val from = if (dotColor == 0) target else dotColor
        val anim = ValueAnimator.ofObject(ArgbEvaluator(), from, target)
        anim.duration = 200
        anim.interpolator = DecelerateInterpolator()
        anim.addUpdateListener { a ->
            dotColor = a.animatedValue as Int
            statusDot.background?.setTint(dotColor)
        }
        anim.start()
        colorAnim = anim
    }


    private companion object {
        const val STATE_STOPPED = 0
        const val STATE_RUNNING = 1
        const val STATE_ERROR = 2
    }
}
