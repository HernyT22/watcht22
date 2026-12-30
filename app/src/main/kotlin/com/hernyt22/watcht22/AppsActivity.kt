package com.hernyt22.watcht22

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Switch
import android.widget.TextView

/** Lista de apps con icono; cada toque se guarda al instante. */
class AppsActivity : Activity() {
    private class App(val pkg: String, val name: String, val icon: Drawable)

    private class Row(val icon: ImageView, val name: TextView, val switch: Switch)

    private lateinit var prefs: Prefs
    private lateinit var all: List<App>
    private var shown = listOf<App>()
    private val selected = mutableSetOf<String>()

    /** La misma lista sirve para elegir que apps avisan durante el ahorro. */
    private val saver by lazy { intent.getBooleanExtra(SAVER, false) }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: newRow()
            val row = view.tag as Row
            val app = shown[position]
            row.icon.setImageDrawable(app.icon)
            row.name.text = app.name
            row.switch.isChecked = app.pkg in selected
            return view
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        selected += if (saver) prefs.saverApps else prefs.apps

        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        // Las elegidas primero.
        all = packageManager.queryIntentActivities(launcher, 0)
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != packageName }
            // En ahorro solo tiene sentido elegir entre las que ya avisan.
            .filter { !saver || it.activityInfo.packageName in prefs.apps }
            .map { App(it.activityInfo.packageName, it.loadLabel(packageManager).toString(), it.loadIcon(packageManager)) }
            .sortedWith(compareBy<App> { it.pkg !in selected }.thenBy { it.name.lowercase() })
        shown = all

        val search = EditText(this).apply {
            hint = "Buscar app"
            setSingleLine()
            setTextColor(TEXT)
            setHintTextColor(MUTED)
            background = rounded(CARD)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    shown = all.filter { it.name.contains(s?.trim() ?: "", ignoreCase = true) }
                    adapter.notifyDataSetChanged()
                }
                override fun afterTextChanged(s: Editable?) = Unit
            })
        }
        val list = ListView(this).apply {
            adapter = this@AppsActivity.adapter
            divider = null
            setOnItemClickListener { _, _, position, _ ->
                val pkg = shown[position].pkg
                if (!selected.remove(pkg)) selected += pkg
                if (saver) prefs.saverApps = selected.toSet() else prefs.apps = selected.toSet()
                this@AppsActivity.adapter.notifyDataSetChanged()
            }
        }

        window.decorView.setBackgroundColor(BACKGROUND)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(8))
            addView(label(if (saver) "Apps que avisan en ahorro" else "Apps que avisan en el reloj", 20f, TEXT))
            val help = if (saver) "Solo mensajes; las llamadas avisan igual. Se guarda solo." else "Mensajes y llamadas. Se guarda solo."
            addView(label(help, 13f, MUTED))
            addView(search, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(12), 0, dp(8)) })
            addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        setContentView(FrameLayout(this).apply {
            fitsSystemWindows = true
            addView(content)
        })
    }

    private fun newRow(): View {
        val icon = ImageView(this)
        val name = label("", 16f, TEXT)
        val switch = Switch(this).apply {
            isClickable = false
            isFocusable = false
        }
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(10))
            addView(icon, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(14) })
            addView(name, LinearLayout.LayoutParams(0, -2, 1f))
            addView(switch)
            tag = Row(icon, name, switch)
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(14).toFloat()
    }

    private fun label(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
    }

    companion object {
        const val SAVER = "saver"
        private val BACKGROUND = Color.rgb(241, 245, 249)
        private val TEXT = Color.rgb(15, 23, 42)
        private val CARD = Color.WHITE
        private val MUTED = Color.rgb(100, 116, 139)
    }
}
