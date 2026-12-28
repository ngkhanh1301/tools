package com.example.pocketsensor

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton

object ModernInputDialog {

    fun showNumber(
        context: Context,
        title: String,
        currentValue: Float,
        minVal: Float,
        maxVal: Float,
        allowSigned: Boolean = false,
        unit: String = "",
        onApply: (Float) -> Unit
    ) {
        val en = LangManager.isEnglish
        val dp = context.resources.displayMetrics.density
        val cardBg = ContextCompat.getColor(context, R.color.card_bg)
        val strokeCol = ContextCompat.getColor(context, R.color.card_stroke)
        val surfaceBg = ContextCompat.getColor(context, R.color.surface_inner)
        val textPrimary = ContextCompat.getColor(context, R.color.text_primary)
        val textSecondary = ContextCompat.getColor(context, R.color.text_secondary)
        val btnSecondary = ContextCompat.getColor(context, R.color.btn_secondary)
        val violet = Color.parseColor("#10B981")

        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (18 * dp).toInt(), (20 * dp).toInt(), (16 * dp).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 20f * dp
                setColor(cardBg)
                setStroke((1.2f * dp).toInt(), strokeCol)
            }
        }

        val tvTitle = TextView(context).apply {
            text = title
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            setTypeface(null, Typeface.BOLD)
        }
        root.addView(tvTitle)

        val fmtMin = if (minVal % 1f == 0f) minVal.toInt().toString() else minVal.toString()
        val fmtMax = if (maxVal % 1f == 0f) maxVal.toInt().toString() else maxVal.toString()
        val unitSuffix = if (unit.isNotEmpty()) " $unit" else ""
        val tvSub = TextView(context).apply {
            text = if (en) "Range: $fmtMin – $fmtMax$unitSuffix" else "Khoảng hợp lệ: $fmtMin – $fmtMax$unitSuffix"
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, (3 * dp).toInt(), 0, (14 * dp).toInt())
        }
        root.addView(tvSub)

        val inputWrap = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((14 * dp).toInt(), (4 * dp).toInt(), (14 * dp).toInt(), (4 * dp).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 14f * dp
                setColor(surfaceBg)
                setStroke((1.8f * dp).toInt(), violet)
            }
        }

        val edit = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or
                (if (allowSigned) InputType.TYPE_NUMBER_FLAG_SIGNED else 0)
            val txt = if (currentValue % 1f == 0f) currentValue.toInt().toString() else "%.2f".format(currentValue)
            setText(txt)
            setSelection(txt.length)
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = null
            setPadding(0, (10 * dp).toInt(), 0, (10 * dp).toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        inputWrap.addView(edit)

        if (unit.isNotEmpty()) {
            val tvUnit = TextView(context).apply {
                text = unit
                setTextColor(Color.parseColor("#6EE7B7"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setTypeface(null, Typeface.BOLD)
                setPadding((6 * dp).toInt(), 0, 0, 0)
            }
            inputWrap.addView(tvUnit)
        }
        root.addView(inputWrap)

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (16 * dp).toInt(), 0, 0)
            weightSum = 2f
        }

        val btnCancel = MaterialButton(context).apply {
            text = if (en) "Cancel" else "Hủy"
            isAllCaps = false
            setTextColor(textPrimary)
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            backgroundTintList = ColorStateList.valueOf(btnSecondary)
            cornerRadius = (12 * dp).toInt()
            insetTop = 0; insetBottom = 0
            layoutParams = LinearLayout.LayoutParams(0, (44 * dp).toInt(), 1f).apply {
                marginEnd = (6 * dp).toInt()
            }
            setOnClickListener { dialog.dismiss() }
        }

        val btnOk = MaterialButton(context).apply {
            text = if (en) "Apply" else "Áp dụng"
            isAllCaps = false
            setTextColor(Color.WHITE)
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            backgroundTintList = ColorStateList.valueOf(violet)
            cornerRadius = (12 * dp).toInt()
            insetTop = 0; insetBottom = 0
            layoutParams = LinearLayout.LayoutParams(0, (44 * dp).toInt(), 1f).apply {
                marginStart = (6 * dp).toInt()
            }
            setOnClickListener {
                val raw = edit.text.toString().replace(',', '.').toFloatOrNull()
                if (raw == null || raw < minVal || raw > maxVal) {
                    Toast.makeText(
                        context,
                        if (en) "Enter a number between $fmtMin and $fmtMax"
                        else "Nhập số từ $fmtMin đến $fmtMax",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    dialog.dismiss()
                    onApply(raw)
                }
            }
        }

        btnRow.addView(btnCancel)
        btnRow.addView(btnOk)
        root.addView(btnRow)

        dialog.setContentView(root)
        dialog.window?.apply {
            setLayout((context.resources.displayMetrics.widthPixels * 0.86).toInt(), WindowManager.LayoutParams.WRAP_CONTENT)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }
        edit.requestFocus()
        dialog.show()
    }
}
