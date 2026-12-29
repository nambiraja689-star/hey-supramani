package com.example.voice

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.example.MainActivity

/**
 * Assistant overlay session launched when the user invokes Hey Supramani as the
 * system default digital assistant (e.g., long-press Power or home gesture).
 * Shows a transparent status bar with Start Listening, Open App, and Stop buttons.
 * Never reads or transmits screen content off the device.
 */
class SupramaniVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession =
        SupramaniVoiceInteractionSession(this)
}

private class SupramaniVoiceInteractionSession(
    private val sessionContext: Context,
) : VoiceInteractionSession(sessionContext) {

    override fun onCreateContentView(): View {
        val density = sessionContext.resources.displayMetrics.density
        val pad = (18 * density).toInt()
        val gap = (10 * density).toInt()

        val root = LinearLayout(sessionContext).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#EE0A1020"))
            setPadding(pad, pad, pad, pad)
        }

        val title = TextView(sessionContext).apply {
            text = "Hey Supramani • Assistant Ready"
            setTextColor(Color.parseColor("#4CE6FF"))
            textSize = 18f
        }
        val subtitle = TextView(sessionContext).apply {
            text = "Say your command in Tamil or English. Screen content is never sent off-device."
            setTextColor(Color.parseColor("#C7D6EE"))
            textSize = 13f
            setPadding(0, (4 * density).toInt(), 0, gap)
        }

        val actions = LinearLayout(sessionContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val listenBtn = Button(sessionContext).apply {
            text = "Listen"
            minHeight = (48 * density).toInt()
            setOnClickListener {
                runCatching {
                    sessionContext.startService(
                        Intent(sessionContext, WakeWordService::class.java).apply {
                            action = WakeWordService.ACTION_TRIGGER_COMMAND
                        },
                    )
                }
                hide()
            }
        }

        val openBtn = Button(sessionContext).apply {
            text = "Settings"
            minHeight = (48 * density).toInt()
            setOnClickListener {
                runCatching {
                    sessionContext.startActivity(
                        Intent(sessionContext, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        },
                    )
                }
                hide()
            }
        }

        val stopBtn = Button(sessionContext).apply {
            text = "Stop"
            minHeight = (48 * density).toInt()
            setOnClickListener {
                runCatching {
                    sessionContext.startService(
                        Intent(sessionContext, WakeWordService::class.java).apply {
                            action = WakeWordService.ACTION_STOP
                        },
                    )
                }
                hide()
            }
        }

        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(0, 0, gap / 2, 0)
        }
        actions.addView(listenBtn, lp)
        actions.addView(openBtn, lp)
        actions.addView(stopBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        root.addView(title)
        root.addView(subtitle)
        root.addView(actions)
        return root
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        // Deliberately do not capture AssistStructure / screen content.
    }
}
