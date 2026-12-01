package app.xeniabridge

import android.app.Activity
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.concurrent.thread

/**
 * Bildschirm „Keine Verbindung“ der App, im Design der App: statt einer leeren Seite mit Fehlerdialog. Sagt, was los
 * ist (Server nicht erreichbar, mit den eingetragenen Adressen), versucht es alle 10 s von selbst erneut und bietet
 * „Erneut versuchen“, „Verbindung ändern“ und – wenn die IP der Maschine bekannt ist – „Direkt mit der Maschine“.
 */
class OfflineScreen(
    private val a: Activity,
    private val host: FrameLayout,
    private val reachable: () -> Boolean,
    private val onBack: () -> Unit,
    private val onSetup: () -> Unit,
    private val onDirect: (() -> Unit)?,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var status: TextView? = null
    private var detail: TextView? = null
    private var countdown = 0
    val shown: Boolean get() = view != null

    private val tick = object : Runnable {
        override fun run() {
            if (view == null) return
            if (countdown <= 0) { check(); return }
            status?.text = "Neuer Versuch in $countdown s …"
            countdown--
            handler.postDelayed(this, 1000)
        }
    }

    fun show(message: String) {
        hideConnecting()
        if (view == null) view = build().also { host.addView(it, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)) }
        detail?.text = message
        countdown = 10
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    /**
     * Während die App den Server sucht und die Seite lädt: Symbol der App und „Verbindet mit Xenios …“ auf der Farbe
     * der Seite (statt einer leeren grauen Fläche). Verschwindet, sobald die Seite steht oder „Keine Verbindung“ kommt.
     */
    private var connecting: View? = null

    fun showConnecting() {
        if (view != null || connecting != null) return
        val t = WidgetTheme.load(a)
        val d = a.resources.displayMetrics.density
        // Über den ganzen Bildschirm (auch unter Status- und Navigationsleiste, die unterschiedlich hoch sind) und das
        // Symbol genau in der Mitte, wie beim Startbildschirm von Android; der Text steht darunter
        val box = object : FrameLayout(a) {
            override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
                val lp = layoutParams as? FrameLayout.LayoutParams
                if (lp != null && (lp.topMargin != -host.paddingTop || lp.bottomMargin != -host.paddingBottom ||
                        lp.leftMargin != -host.paddingLeft || lp.rightMargin != -host.paddingRight)) {
                    lp.setMargins(-host.paddingLeft, -host.paddingTop, -host.paddingRight, -host.paddingBottom)
                    post { requestLayout() }
                }
                super.onLayout(changed, l, t, r, b)
            }
        }.apply {
            setBackgroundColor(t.surface)
            isClickable = true
        }
        box.addView(ImageView(a).apply {
            setImageResource(R.mipmap.ic_launcher)
        }, FrameLayout.LayoutParams((64 * d).toInt(), (64 * d).toInt(), Gravity.CENTER))
        val label = TextView(a).apply {
            text = "Verbindet mit Xenios …"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(t.muted)
            typeface = SetupStyle.typeface(a, false)
            gravity = Gravity.CENTER_HORIZONTAL
        }
        box.addView(label, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        // unter das Symbol: halbe Symbolhöhe + Abstand + halbe Texthöhe
        label.addOnLayoutChangeListener { v, _, top, _, bottom, _, _, _, _ -> v.translationY = 32 * d + 14 * d + (bottom - top) / 2f }
        connecting = box
        host.addView(box, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT).apply {
            setMargins(-host.paddingLeft, -host.paddingTop, -host.paddingRight, -host.paddingBottom)
        })
    }

    fun hideConnecting() {
        connecting?.let { host.removeView(it) }
        connecting = null
    }

    fun hide() {
        hideConnecting()
        handler.removeCallbacks(tick)
        view?.let { host.removeView(it) }
        view = null
    }

    /** Im Hintergrund nachsehen, ob der Server wieder antwortet; dann zurück zur App */
    fun check() {
        handler.removeCallbacks(tick)
        status?.text = "Verbindet …"
        thread(name = "xenios-offline") {
            val ok = try { reachable() } catch (_: Exception) { false }
            a.runOnUiThread {
                if (view == null) return@runOnUiThread
                if (ok) { hide(); onBack() } else { countdown = 10; handler.post(tick) }
            }
        }
    }

    private fun build(): View {
        val t = WidgetTheme.load(a)
        val d = a.resources.displayMetrics.density
        fun dp(v: Float) = (v * d).toInt()
        val regular = SetupStyle.typeface(a, false)
        val bold = SetupStyle.typeface(a, true)
        fun text(s: String, sp: Float, color: Int, tf: android.graphics.Typeface = regular) = TextView(a).apply {
            text = s
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(color)
            typeface = tf
            gravity = Gravity.CENTER_HORIZONTAL
        }
        fun button(label: String, filled: Boolean, click: () -> Unit) = Button(a).apply {
            text = label
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(40f)).apply { topMargin = dp(10f) }
            SetupStyle.styleButton(a, this, filled)
            setOnClickListener { click() }
        }
        val col = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28f), dp(48f), dp(28f), dp(28f))
        }
        col.addView(ImageView(a).apply {
            setImageResource(R.drawable.wi_cloud_off)
            setColorFilter(t.danger)
            layoutParams = LinearLayout.LayoutParams(dp(56f), dp(56f)).apply { gravity = Gravity.CENTER_HORIZONTAL }
        })
        col.addView(text("Keine Verbindung", 26f, t.onSurface, if (t.xenia) regular else bold).apply { setPadding(0, dp(16f), 0, 0) })
        col.addView(text("Der Xenios-Server antwortet nicht.", 15f, t.onSurface).apply { setPadding(0, dp(8f), 0, 0) })
        detail = text("", 13f, t.muted).apply { setPadding(0, dp(6f), 0, 0) }
        col.addView(detail)
        col.addView(text("Ist das Handy im WLAN bzw. online, und läuft der Server (z. B. der Raspberry Pi)?", 13f, t.muted).apply { setPadding(0, dp(14f), 0, dp(6f)) })
        status = text("", 13f, t.primary, bold).apply { setPadding(0, dp(4f), 0, dp(8f)) }
        col.addView(status)
        col.addView(button("Erneut versuchen", true) { check() })
        onDirect?.let { go -> col.addView(button("Direkt mit der Maschine verbinden", false) { hide(); go() }) }
        col.addView(button("Verbindung ändern", false) { onSetup() })
        return ScrollView(a).apply {
            setBackgroundColor(t.surface)
            isFillViewport = true
            isClickable = true // Tipps nicht an die WebView darunter weitergeben
            addView(col)
            if (Color.alpha(t.surface) == 0) setBackgroundColor(Color.BLACK)
        }
    }
}
