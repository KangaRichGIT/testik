package com.example.kangle

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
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
 * Подмена Visibility/Focus API (и её "жёсткий" вариант, маскирующий сами следы
 * подмены) включены ВСЕГДА, без переключателей — ровно так, как если бы это
 * делало стороннее расширение, только без самого расширения.
 *
 * Подмена работает только потому, что WebView умеет впрыснуть скрипт в страницу
 * раньше, чем выполнится код самого сайта (addDocumentStartJavaScript). Без
 * WebView этого встраивания не существует — открыть сайт в системном браузере
 * через Intent можно, но тогда приложение вообще не имеет доступа к странице,
 * и вся подмена работать перестаёт.
 */
class MainActivity : AppCompatActivity() {

    // ---- палитра ----
    private val pinkBg = Color.parseColor("#FFF0F6")
    private val pinkAccent = Color.parseColor("#EC4899")
    private val pinkAccentDark = Color.parseColor("#BE185D")
    private val pinkField = Color.parseColor("#FFFFFF")
    private val pinkBorder = Color.parseColor("#F472B6")
    private val textDark = Color.parseColor("#4A044E")

    private lateinit var web: WebView
    private lateinit var root: FrameLayout
    private lateinit var url: EditText
    private lateinit var query: EditText
    private lateinit var panel: LinearLayout
    private lateinit var toggleBtn: Button
    private var panelHeight = 0
    private var panelVisible = true
    private var pageOpened = false
    private var handler: ScriptHandler? = null
    private var customView: View? = null
    private var customCb: WebChromeClient.CustomViewCallback? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun pillBackground(fill: Int, stroke: Int, strokeWidth: Int = dp(1), radius: Int = 14): GradientDrawable {
        val d = GradientDrawable()
        d.cornerRadius = dp(radius).toFloat()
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
        // Когда панель скрыта, это ЕДИНСТВЕННОЕ, что видно поверх страницы.
        toggleBtn = Button(this).apply {
            text = "▲"
            textSize = 11f
            setTextColor(Color.WHITE)
            background = pillBackground(pinkAccent, pinkAccentDark, dp(1))
            setPadding(dp(10), dp(2), dp(10), dp(2))
            minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
            isAllCaps = false
        }

        // ---------- поле адреса сайта ----------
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
        val openBtn = Button(this).apply {
            text = "Открыть сайт"
            setTextColor(Color.WHITE)
            background = pillBackground(pinkAccentDark, pinkAccentDark)
            isAllCaps = false
            setOnClickListener { openUrl() }
        }

        // ---------- отдельная поисковая строка ----------
        query = EditText(this).apply {
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT
            setTextColor(textDark)
            setHintTextColor(Color.parseColor("#D879B5"))
            hint = "Поисковый запрос"
            background = pillBackground(pinkField, pinkBorder)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        val searchBtn = Button(this).apply {
            text = "Искать"
            setTextColor(Color.WHITE)
            background = pillBackground(pinkAccent, pinkAccentDark)
            isAllCaps = false
            setOnClickListener { openSearch() }
        }

        val urlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(url, LinearLayout.LayoutParams(0, wrap, 1f))
            addView(openBtn, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = dp(8) })
        }
        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
            addView(query, LinearLayout.LayoutParams(0, wrap, 1f))
            addView(searchBtn, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = dp(8) })
        }

        // ---------- панель целиком: розовая карточка посередине экрана ----------
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = pillBackground(pinkBg, pinkAccent, dp(2), radius = 18)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            addView(urlRow, LinearLayout.LayoutParams(match, wrap))
            addView(searchRow, LinearLayout.LayoutParams(match, wrap))
        }
        toggleBtn.setOnClickListener { togglePanel() }

        // ---------- WebView ----------
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            // Стандартный User-Agent WebView содержит токен "; wv)" и кусок "Version/4.0 ",
            // по которым многие сайты отличают встроенный WebView от обычного Chrome.
            // Подчищаем строку до вида обычного мобильного Chrome.
            settings.userAgentString = WebSettings.getDefaultUserAgent(this@MainActivity)
                .replace("; wv", "")
                .replace(Regex("Version/[0-9.]+ "), "")
            webViewClient = object : WebViewClient() {
                // Пока открыта любая страница, строка адреса всегда показывает её реальную ссылку,
                // а панель при первом же открытии страницы переезжает наверх.
                override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                    super.onPageFinished(view, loadedUrl)
                    loadedUrl?.let { this@MainActivity.url.setText(it) }
                    movePanelToTopOnce()
                }
            }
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

        // WebView — на весь экран, панель (посередине экрана) и кнопка — независимые
        // оверлеи поверх него, а не общая колонка: скрытая панель не оставляет полосы.
        root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(web, FrameLayout.LayoutParams(match, match))
            addView(
                panel,
                FrameLayout.LayoutParams(dp(320), wrap, Gravity.CENTER)
            )
            addView(
                toggleBtn,
                FrameLayout.LayoutParams(wrap, wrap, Gravity.TOP or Gravity.END).apply {
                    topMargin = dp(10); rightMargin = dp(10)
                }
            )
        }
        setContentView(root)

        // При первом запуске панель видна и стоит посередине экрана — ничего сворачивать не нужно.
        panel.post { panelHeight = panel.height }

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

    /** Пока страниц не открыто, панель стоит по центру; при первом открытии переезжает наверх. */
    private fun movePanelToTopOnce() {
        if (pageOpened) return
        pageOpened = true
        val lp = panel.layoutParams as FrameLayout.LayoutParams
        lp.width = ViewGroup.LayoutParams.MATCH_PARENT
        lp.gravity = Gravity.TOP
        lp.topMargin = dp(10)
        lp.leftMargin = dp(12)
        lp.rightMargin = dp(12)
        panel.layoutParams = lp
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

    /** Подмена и жёсткий режим включены всегда — переключателей больше нет. */
    private fun injectAlways() {
        handler?.remove(); handler = null
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            handler = WebViewCompat.addDocumentStartJavaScript(web, SPOOF_JS, setOf("*"))
        } else {
            Toast.makeText(this, "WebView не поддерживает document-start скрипты, обновите System WebView", Toast.LENGTH_LONG).show()
        }
    }

    private fun openUrl() {
        injectAlways()
        var u = url.text.toString().trim()
        if (u.isEmpty() || u == "https://") return
        if (!u.startsWith("http")) u = "https://$u"
        web.loadUrl(u)
    }

    private fun openSearch() {
        injectAlways()
        val q = query.text.toString().trim()
        if (q.isEmpty()) return
        web.loadUrl("https://www.google.com/search?q=" + Uri.encode(q))
    }

    private fun bars(show: Boolean) {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        if (show) c.show(WindowInsetsCompat.Type.systemBars()) else c.hide(WindowInsetsCompat.Type.systemBars())
    }

    companion object {
        // Жёсткий режим внедрён в единственный скрипт — он выполняется всегда.
        // Внимание: в JS нет символа доллара, чтобы Kotlin не подставлял шаблоны.
        private val SPOOF_JS = """
(function () {
  if (window.__spoofInstalled) return;
  window.__spoofInstalled = true;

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

  // --- жёсткий режим: маскируем сами следы подмены ---

  // 1) Function.prototype.toString выдаёт подменённые функции за native
  var ts = function toString() {
    return fake.has(this) ? fake.get(this) : origToString.call(this);
  };
  mark(ts, 'toString');
  Function.prototype.toString = ts;

  // 2) чистый iframe (приём детектора для сверки с "эталоном") тоже получает подмену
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
})();
"""
    }
}
