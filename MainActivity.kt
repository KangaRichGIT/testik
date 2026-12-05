package com.example.kangle

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * Kangle: тестовая оболочка для СВОЕГО сайта.
 * WebView, в который до выполнения скриптов страницы внедряется подмена
 * Visibility/Focus API — чтобы проверить, ловит ли ваш детектор типовые обходы.
 */
class MainActivity : AppCompatActivity() {

    // ---- палитра ----
    private val pinkBg = Color.parseColor("#FFF0F6")
    private val pinkHeader = Color.parseColor("#FBCFE8")
    private val pinkAccent = Color.parseColor("#EC4899")
    private val pinkAccentDark = Color.parseColor("#BE185D")
    private val pinkField = Color.parseColor("#FFFFFF")
    private val pinkBorder = Color.parseColor("#F472B6")
    private val textDark = Color.parseColor("#4A044E")

    private lateinit var web: WebView
    private lateinit var root: FrameLayout
    private lateinit var url: EditText
    private lateinit var cbSpoof: CheckBox
    private lateinit var cbHard: CheckBox
    private lateinit var panel: LinearLayout
    private lateinit var toggleBtn: Button
    private var panelHeight = 0
    private var panelVisible = true
    private var handler: ScriptHandler? = null
    private var customView: View? = null
    private var customCb: WebChromeClient.CustomViewCallback? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun pillBackground(fill: Int, stroke: Int, strokeWidth: Int = dp(1)): GradientDrawable {
        val d = GradientDrawable()
        d.cornerRadius = dp(14).toFloat()
        d.setColor(fill)
        d.setStroke(strokeWidth, stroke)
        return d
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

        // ---------- маленькая плавающая кнопка раскрыть/скрыть панель ----------
        // Когда панель скрыта, это ЕДИНСТВЕННОЕ, что видно поверх страницы: ни лого, ни розовой полосы.
        toggleBtn = Button(this).apply {
            text = "▼"
            textSize = 11f
            setTextColor(Color.WHITE)
            background = pillBackground(pinkAccent, pinkAccentDark, dp(1))
            setPadding(dp(10), dp(2), dp(10), dp(2))
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            isAllCaps = false
        }

        // ---------- поле адреса ----------
        url = EditText(this).apply {
            setText("https://")
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setTextColor(textDark)
            setHintTextColor(Color.parseColor("#D879B5"))
            hint = "Адрес вашего сайта"
            background = pillBackground(pinkField, pinkBorder)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }

        // ---------- чекбоксы + кнопка открыть ----------
        cbSpoof = CheckBox(this).apply {
            text = "Подмена"
            isChecked = true
            setTextColor(textDark)
            buttonTintList = android.content.res.ColorStateList.valueOf(pinkAccent)
        }
        cbHard = CheckBox(this).apply {
            text = "Жёсткий режим"
            setTextColor(textDark)
            buttonTintList = android.content.res.ColorStateList.valueOf(pinkAccent)
        }
        val openBtn = Button(this).apply {
            text = "Открыть"
            setTextColor(Color.WHITE)
            background = pillBackground(pinkAccentDark, pinkAccentDark)
            isAllCaps = false
            setOnClickListener { open() }
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
            addView(cbSpoof, LinearLayout.LayoutParams(0, wrap, 1f))
            addView(cbHard, LinearLayout.LayoutParams(0, wrap, 1f))
            addView(openBtn, LinearLayout.LayoutParams(wrap, wrap))
        }

        // ---------- скрываемая панель (адрес + чекбоксы) ----------
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pinkBg)
            setPadding(dp(14), dp(12), dp(14), dp(14))
            addView(url, LinearLayout.LayoutParams(match, wrap))
            addView(controls, LinearLayout.LayoutParams(match, wrap))
        }
        toggleBtn.setOnClickListener { togglePanel() }

        // ---------- WebView ----------
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webViewClient = WebViewClient()
            webChromeClient = object : WebChromeClient() {
                // Без этого document.documentElement.requestFullscreen() в WebView не работает
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    customView = view; customCb = callback
                    root.addView(view, FrameLayout.LayoutParams(match, match))
                    bars(false)
                }
                override fun onHideCustomView() {
                    customView?.let { root.removeView(it) }
                    customCb?.onCustomViewHidden()
                    customView = null; customCb = null
                    bars(true)
                }
            }
        }
        WebView.setWebContentsDebuggingEnabled(true)

        // WebView — на весь экран, панель и кнопка лежат поверх него как независимые оверлеи,
        // а не в общей колонке: так скрытая панель не оставляет после себя никакой полосы.
        root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(web, FrameLayout.LayoutParams(match, match))
            addView(panel, FrameLayout.LayoutParams(match, wrap, Gravity.TOP))
            addView(
                toggleBtn,
                FrameLayout.LayoutParams(wrap, wrap, Gravity.TOP or Gravity.END).apply {
                    topMargin = dp(10); rightMargin = dp(10)
                }
            )
        }
        setContentView(root)

        // измеряем высоту панели один раз после разметки, чтобы знать, до чего анимировать,
        // и сразу прячем её без анимации — старт со свёрнутым видом.
        panel.post {
            panelHeight = panel.height
            panel.layoutParams = (panel.layoutParams as FrameLayout.LayoutParams).apply { height = 0 }
            panel.visibility = View.GONE
            panelVisible = false
            toggleBtn.text = "▼"
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    customView != null -> web.webChromeClient?.onHideCustomView()
                    web.canGoBack() -> web.goBack()
                    else -> finish()
                }
            }
        })
    }

    private fun togglePanel() {
        val opening = !panelVisible
        val target = if (opening) (if (panelHeight > 0) panelHeight else panel.height) else 0
        val start = panel.height
        val lp = panel.layoutParams as FrameLayout.LayoutParams
        if (opening) { panel.visibility = View.VISIBLE; panel.alpha = 0f }
        ValueAnimator.ofInt(start, target).apply {
            duration = 220
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                lp.height = it.animatedValue as Int
                panel.layoutParams = lp
                panel.alpha = if (opening) it.animatedFraction else 1f - it.animatedFraction
            }
            if (!opening) {
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        panel.visibility = View.GONE
                    }
                })
            }
            start()
        }
        panelVisible = opening
        toggleBtn.text = if (panelVisible) "▲" else "▼"
    }

    private fun open() {
        handler?.remove(); handler = null
        if (cbSpoof.isChecked) {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                handler = WebViewCompat.addDocumentStartJavaScript(
                    web, buildScript(cbHard.isChecked), setOf("*")
                )
            } else {
                Toast.makeText(this, "WebView не поддерживает document-start скрипты, обновите System WebView", Toast.LENGTH_LONG).show()
            }
        }
        var u = url.text.toString().trim()
        if (!u.startsWith("http")) u = "https://$u"
        web.loadUrl(u)
    }

    private fun bars(show: Boolean) {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        if (show) c.show(WindowInsetsCompat.Type.systemBars()) else c.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun buildScript(hard: Boolean) = SPOOF_JS.replace("__HARD__", hard.toString())

    companion object {
        // Внимание: в JS нет символа доллара, чтобы Kotlin не пытался подставлять шаблоны.
        private val SPOOF_JS = """
(function () {
  if (window.__spoofInstalled) return;
  window.__spoofInstalled = true;
  var HARD = __HARD__;

  var fake = new WeakMap();
  var origToString = Function.prototype.toString;
  function mark(fn, name) { fake.set(fn, 'function ' + name + '() { [native code] }'); return fn; }

  function patchDoc(win) {
    try {
      var D = win.Document.prototype;
      function def(name, val) {
        var g = function () { return val; };
        mark(g, 'get ' + name);
        Object.defineProperty(D, name, { get: g, configurable: true, enumerable: true });
      }
      def('hidden', false);
      def('visibilityState', 'visible');
      var hf = function hasFocus() { return true; };
      mark(hf, 'hasFocus');
      D.hasFocus = hf;
    } catch (e) {}
  }
  patchDoc(window);

  // гасим события, адресованные окну/документу (не элементам)
  var evs = ['visibilitychange', 'webkitvisibilitychange', 'blur', 'focus', 'pagehide', 'pageshow', 'freeze', 'resume'];
  function stop(e) {
    if (e.target === window || e.target === document) e.stopImmediatePropagation();
  }
  evs.forEach(function (n) {
    window.addEventListener(n, stop, true);
    document.addEventListener(n, stop, true);
  });

  if (HARD) {
    // 1) Function.prototype.toString выдаёт подменённые функции за native
    var ts = function toString() {
      return fake.has(this) ? fake.get(this) : origToString.call(this);
    };
    mark(ts, 'toString');
    Function.prototype.toString = ts;

    // 2) чистый iframe (приём детектора) тоже получает подмену
    var done = new WeakSet();
    var d = Object.getOwnPropertyDescriptor(HTMLIFrameElement.prototype, 'contentWindow');
    var og = d.get;
    var ng = function () {
      var w = og.call(this);
      if (w && !done.has(w)) { done.add(w); patchDoc(w); }
      return w;
    };
    mark(ng, 'get contentWindow');
    Object.defineProperty(HTMLIFrameElement.prototype, 'contentWindow', { get: ng, configurable: true, enumerable: d.enumerable });
  }
})();
"""
    }
}
