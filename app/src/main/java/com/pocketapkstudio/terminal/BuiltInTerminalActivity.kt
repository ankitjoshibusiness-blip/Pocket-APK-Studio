package com.pocketapkstudio.terminal

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.pocketapkstudio.R
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient

/**
 * Phase 1 embedded terminal surface.
 *
 * This intentionally starts Android's own /system/bin/sh in the app sandbox.
 * The Termux bootstrap, package manager and Ubuntu userspace are later phases.
 */
class BuiltInTerminalActivity : Activity(), TerminalSessionClient, TerminalViewClient {
    private lateinit var terminalView: TerminalView
    private var session: TerminalSession? = null
    private var visible = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(22, 31, 40)
        window.navigationBarColor = Color.rgb(22, 31, 40)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(22, 31, 40))
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "Pocket APK Studio  •  Terminal"
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        header.addView(title, LinearLayout.LayoutParams(0, dp(48), 1f))
        header.addView(toolButton("Clear") { session?.reset() })
        header.addView(toolButton("Exit") { finish() })
        root.addView(header)
        val hint = TextView(this).apply {
            text = "Android system shell • app-private directory • Termux Linux environment will be added in a later phase"
            textSize = 10f
            setTextColor(Color.rgb(154, 180, 190))
            setPadding(dp(8), dp(2), dp(8), dp(8))
        }
        root.addView(hint)
        terminalView = TerminalView(this, null).apply {
            setBackgroundColor(Color.rgb(12, 18, 24))
            setTerminalViewClient(this@BuiltInTerminalActivity)
            isFocusable = true
            isFocusableInTouchMode = true
        }
        root.addView(terminalView, LinearLayout.LayoutParams(-1, 0, 1f))
        val shortcuts = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        listOf("ESC", "TAB", "CTRL", "↑", "↓").forEach { key ->
            shortcuts.addView(toolButton(key) {
                val data = when (key) {
                    "ESC" -> "\u001b"
                    "TAB" -> "\t"
                    "CTRL" -> "\u0001"
                    "↑" -> "\u001b[A"
                    else -> "\u001b[B"
                }
                session?.write(data.toByteArray(Charsets.UTF_8), 0, data.toByteArray(Charsets.UTF_8).size)
                terminalView.requestFocus()
            }, LinearLayout.LayoutParams(0, dp(42), 1f))
        }
        root.addView(shortcuts)
        setContentView(root)

        val home = filesDir.absolutePath
        val env = arrayOf(
            "HOME=$home",
            "TMPDIR=$cacheDir",
            "PATH=/system/bin:/system/xbin",
            "TERM=xterm-256color",
            "LANG=C.UTF-8"
        )
        try {
            session = TerminalSession("/system/bin/sh", home, arrayOf("-i"), env, 2000, this).also {
                terminalView.attachSession(it)
            }
            terminalView.requestFocus()
        } catch (error: Throwable) {
            android.util.Log.e("PocketTerminal", "Unable to start embedded shell", error)
            val details = TextView(this).apply {
                text = "Terminal could not start.\n\n${error.javaClass.simpleName}: ${error.message ?: "No error details"}\n\nPlease share a screenshot of this message."
                setTextColor(Color.rgb(255, 190, 150))
                textSize = 13f
                setPadding(dp(12), dp(12), dp(12), dp(12))
            }
            root.addView(details, LinearLayout.LayoutParams(-1, -2))
            Toast.makeText(this, "Built-in shell failed to start", Toast.LENGTH_LONG).show()
        }
    }

    private fun toolButton(label: String,
                           params: LinearLayout.LayoutParams = LinearLayout.LayoutParams(-2, dp(42)),
                           action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 10f
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(48, 72, 86))
            setOnClickListener { action() }
            layoutParams = params.apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onResume() { super.onResume(); visible = true; if (::terminalView.isInitialized) terminalView.requestFocus() }
    override fun onPause() { visible = false; super.onPause() }
    override fun onDestroy() { session?.finishIfRunning(); session = null; super.onDestroy() }

    override fun onTextChanged(changedSession: TerminalSession) {
        if (visible) runOnUiThread { terminalView.onScreenUpdated() }
    }
    override fun onTitleChanged(changedSession: TerminalSession) {}
    override fun onSessionFinished(finishedSession: TerminalSession) {
        if (visible) runOnUiThread { Toast.makeText(this, "Shell exited: ${finishedSession.exitStatus}", Toast.LENGTH_SHORT).show() }
    }
    override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText("Terminal", text))
    }
    override fun onPasteTextFromClipboard(session: TerminalSession) {
        val clip = (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
        val text = clip?.getItemAt(0)?.coerceToText(this)?.toString() ?: return
        session.write(text.toByteArray(Charsets.UTF_8), 0, text.toByteArray(Charsets.UTF_8).size)
    }
    override fun onBell(session: TerminalSession) {}
    override fun onColorsChanged(session: TerminalSession) { if (visible) runOnUiThread { terminalView.invalidate() } }
    override fun onTerminalCursorStateChange(state: Boolean) { if (visible) runOnUiThread { terminalView.setTerminalCursorBlinkerState(state, false) } }
    override fun getTerminalCursorStyle(): Int? = 0
    override fun logError(tag: String, message: String) {}
    override fun logWarn(tag: String, message: String) {}
    override fun logInfo(tag: String, message: String) {}
    override fun logDebug(tag: String, message: String) {}
    override fun logVerbose(tag: String, message: String) {}
    override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) {}
    override fun logStackTrace(tag: String, e: Exception) {}

    override fun onScale(scale: Float): Float = scale.coerceIn(0.65f, 1.8f)
    override fun onSingleTapUp(e: MotionEvent) { terminalView.requestFocus() }
    override fun shouldBackButtonBeMappedToEscape() = false
    override fun shouldEnforceCharBasedInput() = true
    override fun shouldUseCtrlSpaceWorkaround() = false
    override fun isTerminalViewSelected() = true
    override fun copyModeChanged(copyMode: Boolean) {}
    override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession) = false
    override fun onKeyUp(keyCode: Int, e: KeyEvent) = false
    override fun onLongPress(event: MotionEvent) = false
    override fun readControlKey() = false
    override fun readAltKey() = false
    override fun readShiftKey() = false
    override fun readFnKey() = false
    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession) = false
    override fun onEmulatorSet() {}
}
