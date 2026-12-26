package com.sanobld.suite.maps.android

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
import com.sanobld.suite.SuiteActivity
import kotlin.math.abs

/**
 * The pill that floats over other apps while guiding, when the person asked for it: the distance to the next
 * turn. It is dragged where it does not hide anything, and a touch brings Map back.
 */
internal class Bubble(private val context: Context) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private var view: TextView? = null

    private fun colour(name: String, fallback: Int): Int {
        if (Build.VERSION.SDK_INT < 31) return fallback
        val id = context.resources.getIdentifier(name, "color", "android")
        return if (id != 0) context.getColor(id) else fallback
    }

    @SuppressLint("ClickableViewAccessibility", "RtlHardcoded")
    fun show(text: String) {
        view?.let {
            it.text = text
            return
        }
        if (!Settings.canDrawOverlays(context)) return
        val d = context.resources.displayMetrics.density
        val pill = TextView(context).apply {
            this.text = text
            textSize = 17f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding((18 * d).toInt(), (12 * d).toInt(), (18 * d).toInt(), (12 * d).toInt())
            minWidth = (72 * d).toInt()
            elevation = 6 * d
            background = GradientDrawable().apply {
                cornerRadius = 100 * d
                setColor(colour("system_accent1_600", 0xFF4A5C92.toInt()))
                setStroke((2 * d).toInt(), Color.WHITE)
            }
        }
        val at = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = (12 * d).toInt()
            y = (120 * d).toInt()
        }
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        pill.setOnTouchListener(object : View.OnTouchListener {
            var downX = 0f
            var downY = 0f
            var startX = 0
            var startY = 0
            var dragged = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX
                        downY = e.rawY
                        startX = at.x
                        startY = at.y
                        dragged = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (abs(e.rawX - downX) > slop || abs(e.rawY - downY) > slop) dragged = true
                        if (dragged) {
                            at.x = startX + (e.rawX - downX).toInt()
                            at.y = startY + (e.rawY - downY).toInt()
                            runCatching { windows.updateViewLayout(v, at) }
                        }
                    }
                    MotionEvent.ACTION_UP -> if (!dragged) {
                        context.startActivity(
                            Intent(context, SuiteActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                        )
                    }
                }
                return true
            }
        })
        runCatching { windows.addView(pill, at) }.onSuccess { view = pill }
    }

    fun hide() {
        view?.let { runCatching { windows.removeView(it) } }
        view = null
    }
}
