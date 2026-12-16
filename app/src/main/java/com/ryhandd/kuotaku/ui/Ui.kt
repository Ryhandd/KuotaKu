package com.ryhandd.kuotaku.ui

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.ryhandd.kuotaku.R

/** Helper kecil untuk membangun layar tanpa library UI tambahan. */
object Ui {
    fun dp(ctx: Context, v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics).toInt()
    fun dp(ctx: Context, v: Int) = dp(ctx, v.toFloat())

    fun text(ctx: Context, s: CharSequence, sizeSp: Float = 14f, color: Int = R.color.kk_text, medium: Boolean = false) =
        TextView(ctx).apply {
            text = s
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            setTextColor(ctx.getColor(color))
            if (medium) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setLineSpacing(0f, 1.15f)
        }

    fun section(ctx: Context, s: String) = text(ctx, s, 14f, R.color.kk_sim1, medium = true).apply {
        setPadding(dp(ctx, 4), dp(ctx, 20), 0, dp(ctx, 8))
    }

    fun button(ctx: Context, s: String, filled: Boolean = true, onClick: () -> Unit) = Button(ctx).apply {
        text = s
        isAllCaps = false
        stateListAnimator = null
        setBackgroundResource(if (filled) R.drawable.btn_filled else R.drawable.btn_tonal)
        setTextColor(ctx.getColor(if (filled) R.color.kk_on_btn else R.color.kk_on_chip))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        minHeight = dp(ctx, 48); minimumHeight = dp(ctx, 48)
        setPadding(dp(ctx, 20), 0, dp(ctx, 20), 0)
        setOnClickListener { onClick() }
    }

    fun iconButton(ctx: Context, icon: Int, cd: String, onClick: () -> Unit) = ImageButton(ctx).apply {
        setImageResource(icon)
        contentDescription = cd
        val tv = TypedValue()
        ctx.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true)
        setBackgroundResource(tv.resourceId)
        layoutParams = LinearLayout.LayoutParams(dp(ctx, 48), dp(ctx, 48))
        setOnClickListener { onClick() }
    }

    fun card(ctx: Context) = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundResource(R.drawable.app_card)
        val p = dp(ctx, 16)
        setPadding(p, p, p, p)
        layoutParams = lp(ctx, bottom = 12)
    }

    fun field(ctx: Context, hint: String, value: String?, phone: Boolean = false) = EditText(ctx).apply {
        this.hint = hint
        setText(value.orEmpty())
        setTextColor(ctx.getColor(R.color.kk_text))
        setHintTextColor(ctx.getColor(R.color.kk_text2))
        setBackgroundResource(R.drawable.field_bg)
        setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
        minHeight = dp(ctx, 48)
        isSingleLine = true
        inputType = if (phone) InputType.TYPE_CLASS_PHONE else InputType.TYPE_CLASS_TEXT
        layoutParams = lp(ctx, bottom = 8)
    }

    fun lp(ctx: Context, top: Int = 0, bottom: Int = 0, w: Int = ViewGroup.LayoutParams.MATCH_PARENT) =
        LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(ctx, top); bottomMargin = dp(ctx, bottom)
        }

    fun row(ctx: Context) = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun weight() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
}

/** Dasar layar: scroll + bilah atas + inset edge-to-edge (wajib di Android 15+). */
abstract class BaseActivity : Activity() {
    lateinit var content: LinearLayout
    lateinit var scroll: ScrollView
    lateinit var topBar: LinearLayout
    lateinit var outer: LinearLayout

    protected fun setupScreen(title: String, back: Boolean) {
        scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false }
        outer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        topBar = Ui.row(this).apply {
            minimumHeight = Ui.dp(this@BaseActivity, 64)
            setPadding(Ui.dp(this@BaseActivity, if (back) 4 else 20), 0, Ui.dp(this@BaseActivity, 4), 0)
        }
        if (back) topBar.addView(Ui.iconButton(this, R.drawable.ic_back, getString(R.string.cd_back)) { finish() })
        topBar.addView(Ui.text(this, title, if (back) 20f else 26f, medium = true).apply {
            setPadding(Ui.dp(this@BaseActivity, if (back) 8 else 0), 0, 0, 0)
            maxLines = 1
        }, Ui.weight())
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = Ui.dp(this@BaseActivity, 16)
            setPadding(p, 0, p, p)
        }
        outer.addView(topBar)
        outer.addView(content)
        scroll.addView(outer)
        setContentView(scroll)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            @Suppress("DEPRECATION")
            v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
            insets
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = window.decorView.systemUiVisibility or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }
}
