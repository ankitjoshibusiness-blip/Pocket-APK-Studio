package com.pocketapkstudio.terminal

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlin.concurrent.thread

/**
 * Phase 1 fallback terminal: an app-private interactive Android shell.
 * Later phases replace the Android shell with the official Termux bootstrap.
 */
class BuiltInTerminalActivity : Activity() {
    private var shell: Process? = null
    private var shellInput: BufferedWriter? = null
    private lateinit var output: TextView
    private lateinit var scroll: ScrollView
    private lateinit var command: EditText
    @Volatile private var closing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(22, 31, 40)
        window.navigationBarColor = Color.rgb(22, 31, 40)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(22, 31, 40))
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "Pocket APK Studio  •  Terminal"
            textSize = 16f
            setTextColor(Color.WHITE)
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        header.addView(button("Clear") { output.text = "" })
        header.addView(button("Exit") { finish() })
        root.addView(header)
        root.addView(TextView(this).apply {
            text = "Android app-sandbox shell • Phase 1"
            textSize = 11f
            setTextColor(Color.rgb(154, 180, 190))
            setPadding(0, dp(2), 0, dp(8))
        })
        scroll = ScrollView(this).apply {
            setBackgroundColor(Color.rgb(9, 15, 21))
            isFillViewport = true
        }
        output = TextView(this).apply {
            setTextColor(Color.rgb(218, 235, 226))
            textSize = 13f
            typeface = android.graphics.Typeface.MONOSPACE
            setPadding(dp(10), dp(10), dp(10), dp(10))
            text = "Pocket APK Studio shell\\r\\nStarting /system/bin/sh ...\\r\\n"
            textIsSelectable = true
        }
        scroll.addView(output)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        command = EditText(this).apply {
            hint = "Enter command..."
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            textSize = 14f
            singleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEND
            setBackgroundColor(Color.rgb(38, 53, 64))
            setPadding(dp(10), 0, dp(10), 0)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) { sendCommand(); true } else false
            }
        }
        inputRow.addView(command, LinearLayout.LayoutParams(0, dp(50), 1f))
        inputRow.addView(button("Run") { sendCommand() })
        root.addView(inputRow)
        setContentView(root)
        startShell()
    }

    private fun startShell() {
        try {
            val home = filesDir.absolutePath
            val process = ProcessBuilder("/system/bin/sh", "-i")
                .directory(filesDir)
                .redirectErrorStream(true)
                .apply {
                    environment()["HOME"] = home
                    environment()["TMPDIR"] = cacheDir.absolutePath
                    environment()["PATH"] = "/system/bin:/system/xbin"
                    environment()["TERM"] = "xterm-256color"
                }.start()
            shell = process
            shellInput = BufferedWriter(OutputStreamWriter(process.outputStream))
            appendOutput("Shell started successfully.\\r\\n")
            thread(name = "PocketTerminalOutput", isDaemon = true) {
                try {
                    BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                        val buffer = CharArray(2048)
                        while (!closing) {
                            val count = reader.read(buffer)
                            if (count < 0) break
                            val chunk = String(buffer, 0, count)
                            runOnUiThread { appendOutput(chunk) }
                        }
                    }
                } catch (error: Exception) {
                    if (!closing) runOnUiThread { appendOutput("\\r\\n[Output error: ${error.message}]\\r\\n") }
                }
                if (!closing) runOnUiThread { appendOutput("\\r\\n[Shell process ended]\\r\\n") }
            }
            thread(name = "PocketTerminalWatcher", isDaemon = true) {
                val code = process.waitFor()
                if (!closing) runOnUiThread { appendOutput("\\r\\n[Shell exited: $code]\\r\\n") }
            }
        } catch (error: Exception) {
            appendOutput("FAILED TO START SHELL\\r\\n${error.javaClass.simpleName}: ${error.message}\\r\\n")
            Toast.makeText(this, "Shell startup failed", Toast.LENGTH_LONG).show()
        }
    }

    private fun sendCommand() {
        val text = command.text.toString()
        if (text.isBlank()) return
        try {
            shellInput?.apply { write(text); newLine(); flush() }
            command.text.clear()
        } catch (error: Exception) {
            appendOutput("\\r\\n[Cannot write to shell: ${error.message}]\\r\\n")
        }
    }

    private fun appendOutput(value: String) {
        if (!::output.isInitialized) return
        output.append(value)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 11f
        isAllCaps = false
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.rgb(48, 72, 86))
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-2, dp(44)).apply {
            setMargins(dp(3), dp(2), dp(3), dp(2))
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        closing = true
        try { shellInput?.write("exit\\n"); shellInput?.flush() } catch (_: Exception) {}
        shell?.destroy()
        shell = null
        shellInput = null
        super.onDestroy()
    }
}
