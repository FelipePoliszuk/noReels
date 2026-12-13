package io.github.felipepoliszuk.sinreels

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var button: Button
    private lateinit var prefs: Prefs
    private var pad = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        pad = (24 * resources.displayMetrics.density).toInt()

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        status = TextView(this).apply {
            textSize = 17f
            setPadding(0, pad / 2, 0, pad / 2)
        }
        column.addView(status)
        button = Button(this).apply {
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        column.addView(button)

        column.addView(heading("Instagram"))
        column.addView(option(
            "Ocultar la pestaña de Reels",
            "El botón de Reels desaparece de la barra de abajo y los otros cuatro se reparten parejos.",
            prefs.hideReelsTab,
        ) { prefs.hideReelsTab = it })
        column.addView(option(
            "La lupa abre directo el buscador",
            "Al tocar la lupa se abre la búsqueda y la grilla de reels no aparece. " +
                "Si volvés atrás desde el buscador, vas al inicio.",
            prefs.searchOpensSearchBox,
        ) { prefs.searchOpensSearchBox = it })
        column.addView(option(
            "Ver reels que te mandan por chat",
            "Si alguien te manda un reel por mensaje, lo podés ver. " +
                "Si deslizás hacia otros reels sugeridos, se cierra.",
            prefs.allowReelsFromChats,
        ) { prefs.allowReelsFromChats = it })

        column.addView(TextView(this).apply {
            textSize = 14f
            setPadding(0, pad, 0, 0)
            text = "Si se abre un reel por cualquier otro camino, la app vuelve atrás.\n\n" +
                "No tiene permiso de internet: lo que ve en pantalla no sale del teléfono."
        })

        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })
    }

    private fun heading(text: String) = TextView(this).apply {
        this.text = text
        textSize = 20f
        setPadding(0, pad, 0, pad / 3)
    }

    private fun option(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, pad / 3, 0, pad / 3)
            addView(Switch(context).apply {
                text = title
                textSize = 17f
                isChecked = checked
                setOnCheckedChangeListener { _, on -> onChange(on) }
            })
            addView(TextView(context).apply {
                text = description
                textSize = 14f
                alpha = 0.7f
            })
        }

    override fun onResume() {
        super.onResume()
        val on = isServiceOn()
        status.text = if (on) "Activado." else "Desactivado. Activalo en Accesibilidad > Apps descargadas > Sin Reels."
        button.text = if (on) "Ajustes de accesibilidad" else "Activar"
    }

    private fun isServiceOn(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val me = ComponentName(this, BlockerService::class.java).flattenToString()
        return enabled.split(':').any { it.equals(me, ignoreCase = true) }
    }
}
