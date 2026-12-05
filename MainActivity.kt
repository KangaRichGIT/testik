package com.example.bypasstest

import android.annotation.SuppressLint
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.CheckBox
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
 * Тестовая оболочка для СВОЕГО сайта: WebView, в который до выполнения
 * скриптов страницы внедряется подмена Visibility/Focus API.
 * Нужна, чтобы проверить, ловит ли ваш детектор типовые обходы на Android.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var web: WebView
    private lateinit var root: FrameLayout
    private lateinit var url: EditText
    private lateinit var cbSpoof: CheckBox
    private lateinit var cbHard: CheckBox
    private var handler: ScriptHandler? = null
    private var customView: View? = null
    private var customCb: WebChromeClient.CustomViewCallback? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

        url = EditText(this).apply {
            setText("https://")
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        cbSpoof = CheckBox(this).apply { text = "Подмена"; isChecked = true }
        cbHard = CheckBox(this).apply { text = "Жёсткий режим" }
        val go = Button(this).apply { text = "Открыть"; setOnClickListener { open() } }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(cbSpoof); addView(cbHard); addView(go)
        }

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

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(url, LinearLayout.LayoutParams(match, wrap))
            addView(controls, LinearLayout.LayoutParams(match, wrap))
            addView(web, LinearLayout.LayoutParams(match, 0, 1f))
        }
        root = FrameLayout(this).apply { addView(column, FrameLayout.LayoutParams(match, match)) }
        setContentView(root)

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
