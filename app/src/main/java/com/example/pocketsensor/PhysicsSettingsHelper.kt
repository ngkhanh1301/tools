package com.example.pocketsensor

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat

object PhysicsSettingsHelper {
    fun show(activity: AppCompatActivity) {
        val en = LangManager.isEnglish
        val prefs = activity.getSharedPreferences("galaxy_sensor_prefs", Context.MODE_PRIVATE)
        val isDark = prefs.getBoolean("is_dark_mode", true)
        val dp = activity.resources.displayMetrics.density
        val cardBg = ContextCompat.getColor(activity, R.color.card_bg)
        val innerBg = ContextCompat.getColor(activity, R.color.surface_inner)
        val strokeCol = ContextCompat.getColor(activity, R.color.card_stroke)
        val priText = ContextCompat.getColor(activity, R.color.text_primary)
        val secText = ContextCompat.getColor(activity, R.color.text_secondary)

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((18 * dp).toInt(), (18 * dp).toInt(), (18 * dp).toInt(), (14 * dp).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 20f * dp
                setColor(cardBg)
                setStroke((1 * dp).toInt(), strokeCol)
            }
        }

        root.addView(TextView(activity).apply {
            text = if (en) "Settings" else "Cài đặt"
            setTextColor(priText)
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, (12 * dp).toInt())
        })

        val dlg = AlertDialog.Builder(activity).setView(root).create()
        dlg.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        fun addRow(title: String, subtitle: String, accentHex: String, onClick: () -> Unit) {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (12 * dp).toInt())
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 14f * dp
                    setColor(innerBg)
                    setStroke((1 * dp).toInt(), Color.parseColor(accentHex))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (8 * dp).toInt() }
                setOnClickListener {
                    dlg.dismiss()
                    onClick()
                }
            }
            val col = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(activity).apply {
                text = title
                setTextColor(priText)
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
            })
            col.addView(TextView(activity).apply {
                text = subtitle
                setTextColor(secText)
                textSize = 11.5f
            })
            row.addView(col)
            row.addView(TextView(activity).apply {
                text = "›"
                setTextColor(Color.parseColor(accentHex))
                textSize = 20f
                setTypeface(null, Typeface.BOLD)
            })
            root.addView(row)
        }

        addRow(
            title = if (en) "Appearance" else "Sáng / Tối",
            subtitle = if (isDark) {
                if (en) "AMOLED Dark — tap for Light" else "Tối AMOLED — nhấn đổi sang Sáng"
            } else {
                if (en) "Light — tap for Dark" else "Sáng — nhấn đổi sang Tối AMOLED"
            },
            accentHex = "#F59E0B"
        ) {
            val next = !isDark
            prefs.edit().putBoolean("is_dark_mode", next).apply()
            AppCompatDelegate.setDefaultNightMode(
                if (next) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(0, 0)
        }

        addRow(
            title = if (en) "Language" else "Ngôn ngữ",
            subtitle = if (en) "English — tap for Vietnamese" else "Tiếng Việt — nhấn đổi sang English",
            accentHex = "#06B6D4"
        ) {
            LangManager.toggle(activity)
            activity.recreate()
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(0, 0)
        }

        dlg.show()
    }
}
