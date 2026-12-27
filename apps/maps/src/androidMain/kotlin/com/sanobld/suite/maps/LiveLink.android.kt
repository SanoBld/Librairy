package com.sanobld.suite.maps

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import com.sanobld.suite.AndroidPlatform
import com.sanobld.suite.maps.nav.LIVE_PAGE
import com.sanobld.suite.maps.nav.LiveLink
import com.sanobld.suite.maps.resources.Res
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** WebRTC comes with the web view of the phone: no library to add to the app. */
private class WebLiveLink : LiveLink {
    private val main = Handler(Looper.getMainLooper())
    private val scope: CoroutineScope = MainScope()
    private var view: WebView? = null
    private var loaded = false
    private val waiting = mutableListOf<String>()

    override fun open(id: String, onViewers: (Int) -> Unit) = load("open(${JSONObject.quote(id)})", onViewers) {}

    override fun convoy(id: String, leading: Boolean, onMessage: (String) -> Unit) =
        load("convoy(${JSONObject.quote(id)}, $leading)", {}, onMessage)

    override fun tell(json: String) = run("say(${JSONObject.quote(json)})")

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface", "AddJavascriptInterface")
    private fun load(start: String, onViewers: (Int) -> Unit, onMessage: (String) -> Unit) {
        scope.launch {
            // Only the page shipped with the app runs in it
            val page = withContext(Dispatchers.IO) {
                Res.readBytes("files/live/host.html").decodeToString()
                    .replace("/*PEERJS*/", Res.readBytes("files/live/peerjs.min.js").decodeToString())
            }
            val web = WebView(AndroidPlatform.app)
            view = web
            web.settings.javaScriptEnabled = true
            web.settings.allowFileAccess = false
            web.addJavascriptInterface(object {
                @JavascriptInterface fun viewers(n: Int) { main.post { onViewers(n) } }
                @JavascriptInterface fun ready(n: Int) {}
                @JavascriptInterface fun problem(type: String) {}
                @JavascriptInterface fun car(json: String) { main.post { onMessage(json) } }
            }, "host")
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(v: WebView, url: String) {
                    loaded = true
                    v.evaluateJavascript(start, null)
                    waiting.forEach { v.evaluateJavascript(it, null) }
                    waiting.clear()
                }
            }
            web.loadDataWithBaseURL(LIVE_PAGE, page, "text/html", "utf-8", null)
        }
    }

    private fun run(script: String) {
        if (loaded) view?.evaluateJavascript(script, null) else waiting += script
    }

    override fun route(json: String) = run("setRoute(${JSONObject.quote(json)})")

    override fun position(json: String) = run("position(${JSONObject.quote(json)})")

    override fun close() {
        run("end()")
        val web = view
        main.postDelayed({
            web?.destroy()
        }, 3_000)
        view = null
        loaded = false
        waiting.clear()
    }
}

actual fun platformLiveLink(): LiveLink? = WebLiveLink()
