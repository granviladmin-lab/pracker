package app.projecttracker

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Hosts the tracker page (assets/index.html) in a WebView. The page runs in its
 * standalone mode (data in WebView storage) and talks to the native side through
 * window.AndroidApp: speech recognition, HTTPS requests for the AI providers
 * (no browser CORS limits), and opening attachments in other apps.
 */
class MainActivity : ComponentActivity() {
    private lateinit var web: WebView
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var recognizer: SpeechRecognizer? = null
    private var listening = false

    private val pickFiles = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val cb = fileCallback ?: return@registerForActivityResult
        fileCallback = null
        val data = r.data
        val uris: Array<Uri>? = if (r.resultCode == RESULT_OK && data != null) {
            data.clipData?.let { c -> Array(c.itemCount) { c.getItemAt(it).uri } }
                ?: data.data?.let { arrayOf(it) } ?: emptyArray()
        } else null
        cb.onReceiveValue(uris)
    }

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startListening() else voiceEvent("state", "state" to "idle", "reason" to "not_granted")
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val root = FrameLayout(this)
        root.setBackgroundColor(ContextCompat.getColor(this, R.color.page))
        web = WebView(this)
        root.addView(web, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mediaPlaybackRequiresUserGesture = true
            // Follow the phone's font size, but cap it so the board layout keeps working.
            textZoom = (resources.configuration.fontScale * 100).toInt().coerceIn(85, 115)
        }
        web.addJavascriptInterface(Bridge(), "AndroidApp")
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
                val u = req.url
                if (u.host != HOST || u.path?.startsWith("/assets/") != true) return null
                val name = u.path!!.removePrefix("/assets/").ifEmpty { "index.html" }
                if (name.contains("..")) return null
                return try {
                    val ext = name.substringAfterLast('.', "")
                    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "text/html"
                    WebResourceResponse(mime, "utf-8", assets.open(name))
                } catch (e: Exception) {
                    null
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                val u = req.url
                if (u.host == HOST) return false
                if (u.scheme == "https" || u.scheme == "http") {
                    try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (_: ActivityNotFoundException) {}
                }
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(view: WebView, cb: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = cb
                val i = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*", "application/pdf", "text/*", "application/json"))
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
                }
                return try {
                    pickFiles.launch(i); true
                } catch (_: ActivityNotFoundException) {
                    fileCallback = null; false
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                web.evaluateJavascript("window.__ptBack?window.__ptBack():false") { res ->
                    if (res != "true") {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })

        if (savedInstanceState != null) web.restoreState(savedInstanceState)
        else web.loadUrl("https://$HOST/assets/index.html")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    override fun onDestroy() {
        recognizer?.destroy()
        web.destroy()
        super.onDestroy()
    }

    /* ---------- speech ---------- */

    private fun js(code: String) = runOnUiThread { web.evaluateJavascript(code, null) }

    private fun voiceEvent(type: String, vararg kv: Pair<String, String>) {
        val o = JSONObject().put("type", type)
        kv.forEach { o.put(it.first, it.second) }
        js("window.__ptVoice&&window.__ptVoice($o)")
    }

    private fun startListening() {
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) { listening = true; voiceEvent("state", "state" to "listening") }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(t: Int, p: Bundle?) {}
            override fun onPartialResults(p: Bundle?) {
                val t = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
                voiceEvent("partial", "text" to t)
            }
            override fun onResults(p: Bundle?) {
                val t = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                if (t.isNotBlank()) voiceEvent("final", "text" to t)
                listening = false
                voiceEvent("state", "state" to "idle", "reason" to "stopped")
            }
            override fun onError(code: Int) {
                listening = false
                val reason = when (code) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "not_granted"
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "no_speech"
                    else -> "error"
                }
                voiceEvent("state", "state" to "idle", "reason" to reason)
            }
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        r.startListening(i)
    }

    /* ---------- bridge for the page ---------- */

    inner class Bridge {
        @JavascriptInterface
        fun voiceAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(this@MainActivity)

        @JavascriptInterface
        fun voiceStart() = runOnUiThread {
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startListening()
            else micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }

        @JavascriptInterface
        fun voiceStop() = runOnUiThread { if (listening) recognizer?.stopListening() }

        /** HTTPS request for the AI providers; answers through window.__ptHttp(id, status, body). */
        @JavascriptInterface
        fun http(id: String, url: String, method: String, headers: String, body: String) {
            thread {
                var status = 0
                var text: String
                try {
                    val u = URL(url)
                    require(u.protocol == "https") { "Only https is allowed" }
                    val c = u.openConnection() as HttpURLConnection
                    c.requestMethod = method
                    c.connectTimeout = 20000
                    c.readTimeout = 120000
                    val h = JSONObject(headers)
                    h.keys().forEach { k -> c.setRequestProperty(k, h.getString(k)) }
                    if (body.isNotEmpty()) {
                        c.doOutput = true
                        c.outputStream.use { it.write(body.toByteArray()) }
                    }
                    status = c.responseCode
                    val s = if (status >= 400) c.errorStream else c.inputStream
                    text = s?.bufferedReader()?.use { it.readText() } ?: ""
                    c.disconnect()
                } catch (e: Exception) {
                    text = JSONObject().put("error", JSONObject().put("message", e.message ?: "network error")).toString()
                }
                js("window.__ptHttp&&window.__ptHttp(${JSONObject.quote(id)},$status,${JSONObject.quote(text)})")
            }
        }

        /** Opens an attachment (data: URL) in another app. */
        @JavascriptInterface
        fun openFile(dataUrl: String, name: String, mime: String) {
            thread {
                try {
                    val comma = dataUrl.indexOf(',')
                    val bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
                    val dir = File(cacheDir, "shared").apply { mkdirs() }
                    val safe = name.replace(Regex("[^A-Za-z0-9._ -]"), "_").ifBlank { "file" }
                    val f = File(dir, safe).apply { writeBytes(bytes) }
                    val uri = FileProvider.getUriForFile(this@MainActivity, "app.projecttracker.files", f)
                    val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime.ifBlank { "*/*" })
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    runOnUiThread {
                        try { startActivity(Intent.createChooser(i, safe)) } catch (_: ActivityNotFoundException) {}
                    }
                } catch (_: Exception) {}
            }
        }
    }

    companion object {
        const val HOST = "appassets.androidplatform.net"
    }
}
