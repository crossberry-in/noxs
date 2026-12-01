/*
 * Noxs terminal-view — modern two-row terminal key strip with modifier
 * latches. Row layout: ESC TAB / - HOME ↑ END and CTRL ALT ← ↓ → PGUP PGDN;
 * convenience keys (^C ^L | ~) remain reachable by horizontal scrolling.
 *
 * Redesigned for the NOXS LINUX design system: rounded 10dp keys, clear
 * pressed states (scale + ripple), optional haptic feedback, and 48dp-class
 * touch targets. Escape sequences are unchanged — every key goes through the
 * same TerminalView send paths as before.
 */
package com.crossberry.noxs.terminal.view

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout

class NoxsExtraKeysBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private companion object {
        // Noxs design system (kept literal: this module has no app resources).
        // Mirror of res/values/colors.xml — NOXS LINUX premium palette.
        private val PANEL = 0xFF171D22.toInt()      // secondary surface
        private val KEY = 0xFF1A2025.toInt()        // elevated surface
        private val KEY_BORDER = 0xFF28312F.toInt() // border
        private val KEY_TEXT = 0xFFE7EDF0.toInt()   // primary text
        private val ACCENT = 0xFF20E879.toInt()     // primary green
        private val ON_ACCENT = 0xFF04150A.toInt()
        private const val CORE_COLUMNS = 7
        private const val KEY_GAP_DP = 4
        private const val KEY_RADIUS_DP = 10
    }

    private val firstRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val secondRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val firstRowScroll = horizontalRow(firstRow)
    private val secondRowScroll = horizontalRow(secondRow)
    private val coreButtons = mutableListOf<Button>()
    private val latchButtons = mutableMapOf<String, Button>()

    var terminalView: TerminalView? = null

    /** Optional haptic feedback (wired from the app Keyboard settings). */
    var hapticFeedbackEnabled: Boolean = true

    init {
        orientation = VERTICAL
        setBackgroundColor(PANEL)
        setPadding(dp(6), dp(4), dp(6), dp(4))
        addView(firstRowScroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(secondRowScroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        // Row 1 — required core keys; convenience keys scroll into view.
        addKey(firstRow, "ESC") { terminalView?.sendBytes(byteArrayOf(0x1b)) }
        addKey(firstRow, "TAB") { terminalView?.sendSpecialKey(KeyEvent.KEYCODE_TAB) }
        addKey(firstRow, "/") { terminalView?.sendBytes("/".toByteArray()) }
        addKey(firstRow, "-") { terminalView?.sendBytes("-".toByteArray()) }
        addKey(firstRow, "HOME") { terminalView?.sendSpecialKey(KeyEvent.KEYCODE_MOVE_HOME) }
        addKey(firstRow, "↑") { terminalView?.sendSpecialKey(KeyEvent.KEYCODE_DPAD_UP) }
        addKey(firstRow, "END") { terminalView?.sendSpecialKey(KeyEvent.KEYCODE_MOVE_END) }
        addKey(firstRow, "^C") { terminalView?.sendBytes(byteArrayOf(0x03)) }
        addKey(firstRow, "^L") { terminalView?.sendBytes(byteArrayOf(0x0c)) }
        addKey(firstRow, "|") { terminalView?.sendBytes("|".toByteArray()) }
        addKey(firstRow, "~") { terminalView?.sendBytes("~".toByteArray()) }

        // Row 2 — modifiers latch for the next key press.
        addLatch(secondRow, "CTRL")
        addLatch(secondRow, "ALT")
        addKey(secondRow, "←") { terminalView?.sendSpecialKey(KeyEvent.KEYCODE_DPAD_LEFT) }
        addKey(secondRow, "↓") { terminalView?.sendSpecialKey(KeyEvent.KEYCODE_DPAD_DOWN) }
        addKey(secondRow, "→") { terminalView?.sendSpecialKey(KeyEvent.KEYCODE_DPAD_RIGHT) }
        addKey(secondRow, "PGUP") { terminalView?.sendSpecialKey(KeyEvent.KEYCODE_PAGE_UP) }
        addKey(secondRow, "PGDN") { terminalView?.sendSpecialKey(KeyEvent.KEYCODE_PAGE_DOWN) }
    }

    private fun horizontalRow(row: LinearLayout) = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        isFillViewport = false
        overScrollMode = View.OVER_SCROLL_NEVER
        addView(row, FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0) return
        val gaps = dp(KEY_GAP_DP) * (CORE_COLUMNS - 1)
        val keyWidth = ((w - paddingLeft - paddingRight - gaps) / CORE_COLUMNS).coerceAtLeast(dp(44))
        coreButtons.forEach { button ->
            val lp = button.layoutParams as? LinearLayout.LayoutParams ?: return@forEach
            if (lp.width != keyWidth) {
                lp.width = keyWidth
                button.layoutParams = lp
            }
        }
    }

    private fun addKey(row: LinearLayout, label: String, action: () -> Unit): Button {
        val button = makeButton(label, latched = false).apply {
            setOnClickListener {
                performHapticIfEnabled()
                action()
            }
            attachPressAnimation(this)
        }
        coreButtons += button
        attach(row, button)
        return button
    }

    private fun addLatch(row: LinearLayout, label: String) {
        val button = makeButton(label, latched = false).apply {
            setOnClickListener {
                performHapticIfEnabled()
                when (label) {
                    "CTRL" -> terminalView?.let { it.ctrlLatch = !it.ctrlLatch }
                    "ALT" -> terminalView?.let { it.altLatch = !it.altLatch }
                }
                refreshLatches()
            }
            attachPressAnimation(this)
        }
        latchButtons[label] = button
        coreButtons += button
        attach(row, button)
    }

    private fun attach(row: LinearLayout, button: Button) {
        row.addView(button, LinearLayout.LayoutParams(dp(48), LayoutParams.MATCH_PARENT).apply {
            marginEnd = dp(KEY_GAP_DP)
        })
    }

    /** Subtle press feedback: keys shrink slightly while touched. */
    private fun attachPressAnimation(button: Button) {
        button.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.94f).scaleY(0.94f)
                    .setDuration(60L).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(110L).start()
            }
            false // let the click handler still fire
        }
    }

    private fun performHapticIfEnabled() {
        if (hapticFeedbackEnabled) {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    private fun makeButton(label: String, latched: Boolean): Button = Button(context).apply {
        text = label
        textSize = if (label.length >= 4) 12.5f else 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        isAllCaps = false
        isSingleLine = true
        gravity = Gravity.CENTER
        setTextColor(if (latched) ON_ACCENT else KEY_TEXT)
        minWidth = 0
        minimumWidth = 0
        minHeight = 0
        minimumHeight = 0
        setPadding(0, 0, 0, 0)
        stateListAnimator = null
        backgroundTintList = null
        background = keyBackground(latched)
    }

    fun refreshLatches() {
        val tv = terminalView ?: return
        latchButtons["CTRL"]?.let { button ->
            button.background = keyBackground(tv.ctrlLatch)
            button.setTextColor(if (tv.ctrlLatch) ON_ACCENT else KEY_TEXT)
        }
        latchButtons["ALT"]?.let { button ->
            button.background = keyBackground(tv.altLatch)
            button.setTextColor(if (tv.altLatch) ON_ACCENT else KEY_TEXT)
        }
    }

    private fun keyBackground(latched: Boolean): RippleDrawable {
        val shape = GradientDrawable().apply {
            cornerRadius = dp(KEY_RADIUS_DP).toFloat()
            setColor(if (latched) ACCENT else KEY)
            if (!latched) setStroke(dp(1), KEY_BORDER)
        }
        return RippleDrawable(ColorStateList.valueOf(0x2AFFFFFF), shape, null)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
