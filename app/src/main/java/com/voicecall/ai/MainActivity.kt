package com.voicecall.ai

import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.voicecall.ai.ui.SettingsActivity
import kotlin.math.roundToInt

/** Home screen. Voice calling will be connected in Phase 3. */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = ContextCompat.getColor(this, R.color.background)
        window.navigationBarColor = ContextCompat.getColor(this, R.color.background)
        setContentView(createHomeScreen())
    }

    private fun createHomeScreen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(28), dp(32), dp(28), dp(28))
            setBackgroundColor(color(R.color.background))
        }

        val title = TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 32f
            setTextColor(color(R.color.text_primary))
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        root.addView(title, matchWrap())

        val tagline = TextView(this).apply {
            text = getString(R.string.app_tagline)
            textSize = 15f
            setTextColor(color(R.color.text_secondary))
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(tagline, matchWrap())

        val statusCard = MaterialCardView(this).apply {
            radius = dp(18).toFloat()
            cardElevation = 0f
            setCardBackgroundColor(color(R.color.surface))
            strokeWidth = dp(1)
            strokeColor = color(R.color.outline)
            useCompatPadding = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(38)
                bottomMargin = dp(28)
            }
        }

        val statusContent = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(17), dp(18), dp(17))
        }
        val readyDot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color(R.color.status_ready))
            }
        }
        statusContent.addView(
            readyDot,
            LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(13) }
        )

        val statusText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        statusText.addView(TextView(this).apply {
            text = getString(R.string.status_label)
            textSize = 10f
            letterSpacing = 0.12f
            setTextColor(color(R.color.text_secondary))
        }, matchWrap())
        statusText.addView(TextView(this).apply {
            text = getString(R.string.status_ready)
            textSize = 16f
            setTextColor(color(R.color.text_primary))
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(0, dp(3), 0, 0)
        }, matchWrap())
        statusContent.addView(statusText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        statusCard.addView(statusContent)
        root.addView(statusCard)

        val startCallButton = MaterialButton(this).apply {
            text = getString(R.string.start_call)
            isAllCaps = false
            textSize = 16f
            setTextColor(color(R.color.on_primary))
            backgroundTintList = android.content.res.ColorStateList.valueOf(color(R.color.primary))
            cornerRadius = dp(16)
            insetTop = 0
            insetBottom = 0
            minHeight = dp(58)
            elevation = 0f
            isEnabled = false
        }
        root.addView(
            startCallButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(58)
            ).apply { bottomMargin = dp(13) }
        )

        val settingsButton = MaterialButton(
            this,
            null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle
        ).apply {
            text = getString(R.string.settings)
            isAllCaps = false
            textSize = 15f
            setTextColor(color(R.color.text_primary))
            strokeColor = android.content.res.ColorStateList.valueOf(color(R.color.outline))
            cornerRadius = dp(16)
            insetTop = 0
            insetBottom = 0
            minHeight = dp(54)
            elevation = 0f
            setOnClickListener {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }
        }
        root.addView(settingsButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(54)
        ))

        val footer = TextView(this).apply {
            text = getString(R.string.home_footer)
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(color(R.color.text_secondary))
            setPadding(0, dp(30), 0, 0)
        }
        root.addView(footer, matchWrap())

        return root
    }

    private fun color(resourceId: Int): Int = ContextCompat.getColor(this, resourceId)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )
}
