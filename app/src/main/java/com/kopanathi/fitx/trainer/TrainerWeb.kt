package com.kopanathi.fitx.trainer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.kopanathi.fitx.core.Json
import com.kopanathi.fitx.core.str
import com.kopanathi.fitx.ui.Gap
import com.kopanathi.fitx.ui.Ink
import com.kopanathi.fitx.ui.P
import com.kopanathi.fitx.ui.Quiet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONTokener

enum class Trainer3D { LOADING, READY, FAILED }

/** The 3D trainer. One page is kept for the whole app and moves between screens, so it opens instantly. */
class TrainerWeb(private val app: Context) {
    private var web: WebView? = null
    private val main = Handler(Looper.getMainLooper())
    private val waiting = ArrayList<List<Any?>>()
    private var loaded = false
    private val _state = MutableStateFlow(Trainer3D.LOADING)
    val state: StateFlow<Trainer3D> = _state.asStateFlow()

    /** Goes up each time the page had to be loaded again, so screens can set it up once more. */
    private val _pages = MutableStateFlow(0)
    val pages: StateFlow<Int> = _pages.asStateFlow()
    var onFresh: () -> Unit = {}
    var onMuscle: (String) -> Unit = {}
    private var owner: Any? = null

    inner class Bridge {
        @JavascriptInterface fun onEvent(json: String) {
            main.post {
                val m = runCatching { Json.map(json) }.getOrNull() ?: return@post
                when (m.str("type")) {
                    "ready" -> {
                        loaded = true
                        flush()
                    }
                    "drawn" -> _state.value = Trainer3D.READY
                    "muscle" -> m.str("muscle")?.let(onMuscle)
                    "error" -> {
                        android.util.Log.w("FitX3D", m.str("message") ?: "")
                        if (m["fatal"] == true) _state.value = Trainer3D.FAILED
                    }
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun make(): WebView {
        val assets = WebViewAssetLoader.Builder().addPathHandler(
            "/assets/",
            WebViewAssetLoader.AssetsPathHandler(app)
        ).build()
        return WebView(app).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(0xFF0A1122.toInt())
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = WebView.OVER_SCROLL_NEVER
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mediaPlaybackRequiresUserGesture = false
            settings.textZoom = 100
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                    assets.shouldInterceptRequest(request.url)

                // the page only ever loads files packed inside the app
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                    request.url.host != HOST

                // phones may stop the page when memory is short; it is loaded again instead of closing the app
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    val box = view.parent as? FrameLayout
                    box?.removeView(view)
                    view.destroy()
                    web = null
                    loaded = false
                    waiting.clear()
                    _pages.value++
                    if (_pages.value <= 3 && box != null) {
                        _state.value = Trainer3D.LOADING
                        main.postDelayed({
                            if (web == null) box.addView(make().also { web = it })
                            onFresh()
                        }, 400)
                    } else _state.value = Trainer3D.FAILED
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                    if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) android.util.Log.w(
                        "FitX3D",
                        "${m.message()} (${m.sourceId()}:${m.lineNumber()})"
                    )
                    return true
                }
            }
            addJavascriptInterface(Bridge(), "FitXHost")
            loadUrl("https://$HOST/assets/trainer/index.html")
            val page = this
            main.postDelayed({ if (web === page && !loaded) _state.value = Trainer3D.FAILED }, 45_000)
        }
    }

    fun warmUp() {
        if (web == null) web = make()
    }

    fun attach(to: FrameLayout, who: Any) {
        val w = web ?: make().also {
            web = it
            if (_state.value == Trainer3D.FAILED) _state.value = Trainer3D.LOADING
        }
        owner = who
        if (w.parent !== to) {
            (w.parent as? ViewGroup)?.removeView(w)
            to.addView(w)
        }
        w.onResume()
    }

    fun detach(from: FrameLayout, who: Any) {
        val w = web ?: return
        if (w.parent === from) from.removeView(w)
        if (owner === who) {
            owner = null
            w.onPause()
        }
    }

    fun pause() {
        web?.onPause()
    }

    fun resume() {
        if (owner != null) web?.onResume()
    }

    /** Runs commands such as listOf("play", "squat", mapOf("speed" to 1)). See assets/trainer/index.html. */
    fun run(vararg commands: List<Any?>) {
        waiting += commands
        while (waiting.size > 80) waiting.removeAt(0)
        if (loaded) flush()
    }

    fun retry(to: FrameLayout) {
        web?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.destroy()
        }
        web = null
        loaded = false
        waiting.clear()
        _state.value = Trainer3D.LOADING
        make().also {
            web = it
            to.addView(it)
        }
        _pages.value++
        onFresh()
    }

    /** The trainer exactly as it looks right now, for a picture to share. */
    fun picture(done: (Bitmap?) -> Unit) {
        val w = web
        if (w == null || !loaded) {
            done(null)
            return
        }
        w.evaluateJavascript(
            "(function(){try{S.step(0);return S.canvas.toDataURL('image/jpeg',.92)}catch(e){return ''}})()"
        ) { r ->
            done(
                runCatching {
                    val b = Base64.decode((JSONTokener(r).nextValue() as String).substringAfter(','), Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(b, 0, b.size)
                }.getOrNull()
            )
        }
    }

    private fun flush() {
        val w = web ?: return
        if (waiting.isEmpty()) return
        val js = "FitX.run(" + Json.write(waiting.toList()) + ")"
        waiting.clear()
        w.evaluateJavascript(js, null)
    }

    companion object {
        private const val HOST = "appassets.androidplatform.net"
    }
}

/** Places the shared 3D trainer on a screen. */
@Composable fun TrainerView(trainer: TrainerWeb, modifier: Modifier = Modifier, key: Any? = Unit, setup: TrainerWeb.() -> Unit) {
    val who = remember { Any() }
    val box = remember { arrayOfNulls<FrameLayout>(1) }
    val state by trainer.state.collectAsState()
    val page by trainer.pages.collectAsState()
    Box(modifier, Alignment.Center) {
        AndroidView(factory = { c ->
            FrameLayout(c).also {
                box[0] = it
                trainer.attach(it, who)
            }
        }, modifier = Modifier.fillMaxSize())
        if (state == Trainer3D.LOADING) CircularProgressIndicator(color = Ink.Lime)
        if (state == Trainer3D.FAILED) Column(
            Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            P("The 3D trainer can't be shown right now. Your workout still works.", Ink.Ice, align = TextAlign.Center)
            Gap(12)
            Quiet("Try again") { box[0]?.let(trainer::retry) }
        }
    }
    DisposableEffect(Unit) { onDispose { box[0]?.let { trainer.detach(it, who) } } }
    LaunchedEffect(key, page) { trainer.setup() }
}
