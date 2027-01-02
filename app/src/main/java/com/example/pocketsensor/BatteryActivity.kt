package com.example.pocketsensor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import kotlin.math.abs

class BatteryActivity : AppCompatActivity() {

    private lateinit var tvLevelVal: TextView
    private lateinit var tvLevelSub: TextView
    private lateinit var tvPowerVal: TextView
    private lateinit var tvPowerSub: TextView
    private lateinit var tvCurrVal: TextView
    private lateinit var tvCurrSub: TextView
    private lateinit var tvTempVal: TextView
    private lateinit var tvTempSub: TextView
    private lateinit var tvInfoBody: TextView
    private lateinit var graphView: BatteryGraphView

    private val handler = Handler(Looper.getMainLooper())
    private var lastIntent: Intent? = null
    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            lastIntent = intent
            updateReadings()
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            updateReadings()
            handler.postDelayed(this, 1500L)
        }
    }

    private fun en() = LangManager.isEnglish

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LangManager.init(this)

        val dp = resources.displayMetrics.density
        val bg = ContextCompat.getColor(this, R.color.bg_dark)
        val cardBg = ContextCompat.getColor(this, R.color.card_bg)
        val strokeCol = ContextCompat.getColor(this, R.color.card_stroke)
        val priText = ContextCompat.getColor(this, R.color.text_primary)
        val secText = ContextCompat.getColor(this, R.color.text_secondary)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt(), (10 * dp).toInt())
        }
        header.addView(MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams((40 * dp).toInt(), (40 * dp).toInt()).apply {
                marginEnd = (10 * dp).toInt()
            }
            insetTop = 0; insetBottom = 0
            minWidth = 0; minHeight = 0
            setPadding(0, 0, 0, 0)
            cornerRadius = (12 * dp).toInt()
            backgroundTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this@BatteryActivity, R.color.btn_secondary))
            setIconResource(R.drawable.ic_back)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconPadding = 0
            iconSize = (20 * dp).toInt()
            iconTint = android.content.res.ColorStateList.valueOf(priText)
            setOnClickListener { finish() }
        })
        header.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(this@BatteryActivity).apply {
                text = if (en()) "Battery" else "Pin & Sạc"
                setTextColor(priText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                setTypeface(null, Typeface.BOLD)
            })
            addView(TextView(this@BatteryActivity).apply {
                text = if (en()) "Temp • Power (W)" else "Nhiệt độ • Công suất W"
                setTextColor(secText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            })
        })
        header.addView(MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams((40 * dp).toInt(), (40 * dp).toInt()).apply {
                marginStart = (8 * dp).toInt()
            }
            insetTop = 0; insetBottom = 0; minWidth = 0; minHeight = 0
            setPadding(0, 0, 0, 0)
            cornerRadius = (12 * dp).toInt()
            backgroundTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this@BatteryActivity, R.color.btn_secondary))
            setIconResource(R.drawable.ic_settings)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconPadding = 0
            iconSize = (20 * dp).toInt()
            iconTint = android.content.res.ColorStateList.valueOf(priText)
            setOnClickListener { SettingsSheetHelper.show(this@BatteryActivity) }
        })
        root.addView(header)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            isFillViewport = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((14 * dp).toInt(), (4 * dp).toInt(), (14 * dp).toInt(), (24 * dp).toInt())
        }

        fun makeTile(label: String, accentHex: String, marginEndDp: Int): Triple<LinearLayout, TextView, TextView> {
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding((14 * dp).toInt(), (14 * dp).toInt(), (14 * dp).toInt(), (14 * dp).toInt())
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 18f * dp
                    setColor(cardBg)
                    setStroke((1 * dp).toInt(), strokeCol)
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (marginEndDp > 0) marginEnd = (marginEndDp * dp).toInt()
                }
            }
            tile.addView(TextView(this).apply {
                text = label
                setTextColor(Color.parseColor(accentHex))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTypeface(null, Typeface.BOLD)
            })
            val tvVal = TextView(this).apply {
                text = "—"
                setTextColor(priText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                setTypeface(null, Typeface.BOLD)
                setPadding(0, (4 * dp).toInt(), 0, (2 * dp).toInt())
            }
            val tvSub = TextView(this).apply {
                text = ""
                setTextColor(secText)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            }
            tile.addView(tvVal)
            tile.addView(tvSub)
            return Triple(tile, tvVal, tvSub)
        }

        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
            setPadding(0, 0, 0, (10 * dp).toInt())
        }
        val (t1, v1, s1) = makeTile(if (en()) "BATTERY LEVEL" else "MỨC PIN", "#06B6D4", 5)
        val (t2, v2, s2) = makeTile(if (en()) "EST. POWER" else "CÔNG SUẤT", "#10B981", 0)
        tvLevelVal = v1; tvLevelSub = s1
        tvPowerVal = v2; tvPowerSub = s2
        row1.addView(t1); row1.addView(t2)
        content.addView(row1)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 2f
            setPadding(0, 0, 0, (12 * dp).toInt())
        }
        val (t3, v3, s3) = makeTile(if (en()) "CURRENT & VOLT" else "DÒNG & ÁP", "#3B82F6", 5)
        val (t4, v4, s4) = makeTile(if (en()) "TEMPERATURE" else "NHIỆT ĐỘ", "#F59E0B", 0)
        tvCurrVal = v3; tvCurrSub = s3
        tvTempVal = v4; tvTempSub = s4
        row2.addView(t3); row2.addView(t4)
        content.addView(row2)

        // Graph Card
        val graphCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f * dp
                setColor(cardBg)
                setStroke((1 * dp).toInt(), strokeCol)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * dp).toInt() }
        }
        graphView = BatteryGraphView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (200 * dp).toInt())
        }
        graphCard.addView(graphView)
        content.addView(graphCard)

        // Details Card
        val infoCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((14 * dp).toInt(), (14 * dp).toInt(), (14 * dp).toInt(), (14 * dp).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 18f * dp
                setColor(cardBg)
                setStroke((1 * dp).toInt(), strokeCol)
            }
        }
        infoCard.addView(TextView(this).apply {
            text = if (en()) "BATTERY DETAILS" else "CHI TIẾT PIN"
            setTextColor(secText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, (6 * dp).toInt())
        })
        tvInfoBody = TextView(this).apply {
            setTextColor(priText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setLineSpacing(4 * dp, 1f)
        }
        infoCard.addView(tvInfoBody)
        content.addView(infoCard)

        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        lastIntent = registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        updateReadings()
        handler.postDelayed(tick, 1500L)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
        try { unregisterReceiver(batteryReceiver) } catch (_: Exception) {}
    }

    private fun updateReadings() {
        val intent = lastIntent ?: return
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = if (level >= 0) (level * 100f / scale).toInt() else 0

        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        val voltV = voltageMv / 1000f
        val tempC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        val health = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
        val tech = intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "—"

        // Current in microamps (some OEMs report mA directly; normalize safely)
        var rawCurr = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currMa = if (abs(rawCurr) > 10000) rawCurr / 1000f else rawCurr.toFloat()
        val watts = abs(currMa) / 1000f * voltV
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val statusStr = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> if (en()) "Charging" else "Đang sạc"
            BatteryManager.BATTERY_STATUS_FULL -> if (en()) "Full" else "Đã đầy"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> if (en()) "Discharging" else "Đang xả"
            else -> if (en()) "Not charging" else "Không sạc"
        }
        val sourceStr = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> if (en()) "Wireless" else "Không dây"
            else -> if (en()) "Battery" else "Pin"
        }
        val healthStr = when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> if (en()) "Good" else "Tốt"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> if (en()) "Overheat" else "Quá nhiệt"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> if (en()) "Over voltage" else "Quá áp"
            BatteryManager.BATTERY_HEALTH_DEAD -> if (en()) "Dead" else "Hỏng"
            BatteryManager.BATTERY_HEALTH_COLD -> if (en()) "Cold" else "Quá lạnh"
            else -> if (en()) "Unknown" else "Không rõ"
        }

        tvLevelVal.text = "$pct%"
        tvLevelSub.text = "$statusStr • $sourceStr"

        tvPowerVal.text = "%.1f W".format(watts)
        tvPowerSub.text = when {
            !isCharging -> if (en()) "Discharging" else "Đang tiêu thụ"
            watts >= 18f -> if (en()) "Fast charging" else "Sạc nhanh"
            watts >= 8f -> if (en()) "Normal charge" else "Sạc thường"
            else -> if (en()) "Slow charge" else "Sạc chậm"
        }

        tvCurrVal.text = "%.0f mA".format(currMa)
        tvCurrSub.text = "%.2f V".format(voltV)

        tvTempVal.text = "%.1f°C".format(tempC)
        tvTempSub.text = when {
            tempC >= 40f -> if (en()) "Hot (>40°C)" else "Nóng (>40°C)"
            tempC >= 36f -> if (en()) "Warm" else "Hơi ấm"
            else -> if (en()) "Cool & Safe" else "Mát & An toàn"
        }
        tvTempVal.setTextColor(
            Color.parseColor(
                when {
                    tempC >= 40f -> "#EF4444"
                    tempC >= 36f -> "#F59E0B"
                    else -> "#10B981"
                }
            )
        )

        val note = if (en()) {
            "Some Android devices refresh current (mA) every few seconds instead of continuously."
        } else {
            "Một số máy Android cập nhật dòng (mA) mỗi vài giây nên đồ thị có thể đổi theo chu kỳ."
        }
        tvInfoBody.text = if (en()) {
            "Health: $healthStr\nTechnology: $tech\nSource: $sourceStr\n\n$note"
        } else {
            "Tình trạng pin: $healthStr\nCông nghệ: $tech\nNguồn điện: $sourceStr\n\n$note"
        }

        graphView.pushSample(tempC, watts)
    }
}
