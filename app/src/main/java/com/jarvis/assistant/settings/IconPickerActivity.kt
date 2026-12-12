package com.jarvis.assistant.settings

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.jarvis.assistant.R
import com.jarvis.assistant.util.AppIconManager

/**
 * Full-screen launcher-icon picker (opened from Settings -> APP ICON).
 * Tap an icon to apply it; the active one is outlined in cyan.
 */
class IconPickerActivity : AppCompatActivity() {

    private val cyan = Color.parseColor("#38D6FF")
    private val hudText = Color.parseColor("#F2FBFF")
    private val hudTextDim = Color.parseColor("#A9BCC6")

    private class Cell(val tile: ImageView, val label: TextView, val icon: AppIconManager.AppIcon)

    private val cells = mutableListOf<Cell>()
    private lateinit var currentPreview: ImageView
    private lateinit var currentName: TextView

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(FrameLayout(this).apply {
            setBackgroundResource(R.drawable.glass_screen_bg)
            addView(buildUi())
        })
        refreshSelection()
    }

    private fun buildUi(): ScrollView {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(32), dp(18), dp(40))
        }

        // Header: back button + title
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@IconPickerActivity).apply {
                text = "‹"
                contentDescription = "Back"
                setTextColor(Color.parseColor("#E6FFFFFF"))
                textSize = 24f
                gravity = Gravity.CENTER
                background = ContextCompat.getDrawable(this@IconPickerActivity, R.drawable.bg_back_circle)
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
                isClickable = true
                setOnClickListener { finish() }
            })
            addView(LinearLayout(this@IconPickerActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginStart = dp(14) }
                addView(TextView(this@IconPickerActivity).apply {
                    text = "App Icon"
                    setTextColor(hudText)
                    textSize = 21f
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@IconPickerActivity).apply {
                    text = "J.A.R.V.I.S · choose your launcher icon"
                    setTextColor(Color.parseColor("#99FFFFFF"))
                    textSize = 11.5f
                    setPadding(0, dp(3), 0, 0)
                })
            })
        })

        // Current icon card
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ContextCompat.getDrawable(this@IconPickerActivity, R.drawable.glass_card_bg)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(22) }
            currentPreview = ImageView(this@IconPickerActivity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(72), dp(84))
            }
            addView(currentPreview)
            addView(LinearLayout(this@IconPickerActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginStart = dp(16) }
                addView(TextView(this@IconPickerActivity).apply {
                    text = "CURRENT ICON"
                    setTextColor(cyan)
                    textSize = 11f
                    letterSpacing = 0.08f
                })
                currentName = TextView(this@IconPickerActivity).apply {
                    setTextColor(hudText)
                    textSize = 18f
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, dp(4), 0, dp(4))
                }
                addView(currentName)
                addView(TextView(this@IconPickerActivity).apply {
                    text = "Launcher may take a few seconds to refresh."
                    setTextColor(hudTextDim)
                    textSize = 11.5f
                })
            })
        })

        // Sections
        addSection(root, "ORIGINAL", listOf(AppIconManager.DEFAULT))
        addSection(root, "NEON PACK", AppIconManager.PACK.subList(0, 10))
        addSection(root, "WORDMARK PACK", AppIconManager.PACK.subList(10, 20))
        addSection(root, "HUD PACK", AppIconManager.PACK.subList(20, 30))
        addSection(root, "SIGIL PACK", AppIconManager.PACK.subList(30, 40))
        addSection(root, "GUARDIAN PACK", AppIconManager.PACK.subList(40, 50))

        return ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
    }

    private fun addSection(root: LinearLayout, title: String, icons: List<AppIconManager.AppIcon>) {
        root.addView(TextView(this).apply {
            text = title
            setTextColor(cyan)
            textSize = 13f
            letterSpacing = 0.08f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(26); bottomMargin = dp(6) }
        })
        icons.chunked(3).forEach { rowIcons ->
            root.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
                rowIcons.forEach { addView(makeCell(it)) }
                repeat(3 - rowIcons.size) {
                    addView(View(this@IconPickerActivity).apply {
                        layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply {
                            setMargins(dp(5), dp(5), dp(5), dp(5))
                        }
                    })
                }
            })
        }
    }

    private fun makeCell(icon: AppIconManager.AppIcon): View {
        val tile = ImageView(this).apply {
            setImageResource(icon.previewRes)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(104)
            )
        }
        val label = TextView(this).apply {
            text = icon.name
            textSize = 11.5f
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(5), 0, 0)
        }
        cells.add(Cell(tile, label, icon))
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            isClickable = true
            isFocusable = true
            contentDescription = icon.name
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { setMargins(dp(5), dp(5), dp(5), dp(5)) }
            addView(tile)
            addView(label)
            setOnClickListener { choose(icon) }
        }
    }

    private fun choose(icon: AppIconManager.AppIcon) {
        if (icon.alias == AppIconManager.current(this).alias) {
            Toast.makeText(this, "${icon.name} is already active.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            AppIconManager.apply(this, icon)
            Toast.makeText(
                this,
                "Icon changed: ${icon.name}. Launcher refresh mein kuch second lag sakte hain.",
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Icon change nahi ho paya: ${e.message}", Toast.LENGTH_LONG).show()
        }
        refreshSelection()
    }

    private fun refreshSelection() {
        val current = AppIconManager.current(this)
        currentPreview.setImageResource(current.previewRes)
        currentName.text = current.name
        cells.forEach { c ->
            val selected = c.icon.alias == current.alias
            c.tile.background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(if (selected) 0x2238D6FF else 0x0AFFFFFF)
                setStroke(if (selected) dp(2) else 1, if (selected) cyan else 0x3338D6FF)
            }
            c.label.setTextColor(if (selected) cyan else hudTextDim)
            c.label.text = if (selected) "✓ ${c.icon.name}" else c.icon.name
        }
    }

    override fun onResume() {
        super.onResume()
        refreshSelection()
    }
}
