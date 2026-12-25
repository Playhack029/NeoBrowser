package com.neobrowser.app

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.*
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream

class MainActivity : AppCompatActivity() {

    private lateinit var webViewContainer: FrameLayout
    private lateinit var urlInput: EditText
    private lateinit var btnClearUrl: ImageButton
    private lateinit var progressBar: ProgressBar
    private lateinit var btnTabs: TextView

    private val tabs = mutableListOf<WebView>()
    private var currentTabIndex = 0
    private val bookmarks = mutableListOf("https://www.google.com", "https://github.com")

    private var isAdBlockEnabled = true
    private var isDesktopMode = false
    private var isDarkMode = false
    private var isEditMode = false
    private var currentProxy = ""

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private val desktopUA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private val currentWebView: WebView
        get() = tabs[currentTabIndex]

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webViewContainer = findViewById(R.id.webViewContainer)
        urlInput = findViewById(R.id.urlInput)
        btnClearUrl = findViewById(R.id.btnClearUrl)
        progressBar = findViewById(R.id.progressBar)
        btnTabs = findViewById(R.id.btnTabs)

        val btnBack: ImageButton = findViewById(R.id.btnBack)
        val btnForward: ImageButton = findViewById(R.id.btnForward)
        val btnRefresh: ImageButton = findViewById(R.id.btnRefresh)
        val btnMenu: ImageButton = findViewById(R.id.btnMenu)

        // Show/hide clear X button dynamically
        urlInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                btnClearUrl.visibility = if (!s.isNullOrEmpty()) View.VISIBLE else View.GONE
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // Instant clear URL
        btnClearUrl.setOnClickListener {
            urlInput.setText("")
            urlInput.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(urlInput, InputMethodManager.SHOW_IMPLICIT)
        }

        // Create initial tab
        createNewTab("https://www.google.com")

        // URL Input Handler
        urlInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO) {
                loadInputUrl(urlInput.text.toString().trim())
                true
            } else {
                false
            }
        }

        // Navigation buttons
        btnBack.setOnClickListener { if (currentWebView.canGoBack()) currentWebView.goBack() }
        btnForward.setOnClickListener { if (currentWebView.canGoForward()) currentWebView.goForward() }
        btnRefresh.setOnClickListener { currentWebView.reload() }
        btnTabs.setOnClickListener { showTabsDialog() }
        btnMenu.setOnClickListener { showMenu(it) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createNewTab(url: String, isIncognito: Boolean = false) {
        val webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            tag = if (isIncognito) "Incognito" else "Normal"
        }

        webView.settings.apply {
            javaScriptEnabled = true
            mediaPlaybackRequiresUserGesture = false
            domStorageEnabled = !isIncognito
            databaseEnabled = !isIncognito
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            standardFontFamily = "sans-serif"
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            if (isIncognito) {
                cacheMode = WebSettings.LOAD_NO_CACHE
            }
            if (isDesktopMode) {
                userAgentString = desktopUA
            }
        }

        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        applyDarkModeToWebView(webView)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val reqUrl = request?.url?.toString()
                if (isAdBlockEnabled && AdBlocker.isAd(reqUrl)) {
                    return WebResourceResponse(
                        "text/plain",
                        "UTF-8",
                        ByteArrayInputStream(ByteArray(0))
                    )
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                super.onPageFinished(view, finishedUrl)
                if (view == currentWebView) {
                    urlInput.setText(finishedUrl)
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (view == currentWebView) {
                    progressBar.progress = newProgress
                    progressBar.visibility = if (newProgress < 100) View.VISIBLE else View.GONE
                }
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                val decor = window.decorView as FrameLayout
                decor.addView(
                    customView, FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )
            }

            override fun onHideCustomView() {
                val decor = window.decorView as FrameLayout
                customView?.let { decor.removeView(it) }
                customView = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
            }
        }

        // Download Listener (Uses Android DownloadManager + Cookie header)
        webView.setDownloadListener { downloadUrl, userAgent, contentDisposition, mimetype, _ ->
            try {
                val fileName = URLUtil.guessFileName(downloadUrl, contentDisposition, mimetype)
                val cookies = CookieManager.getInstance().getCookie(downloadUrl)
                val request = DownloadManager.Request(Uri.parse(downloadUrl)).apply {
                    setMimeType(mimetype)
                    addRequestHeader("User-Agent", userAgent)
                    if (!cookies.isNullOrEmpty()) {
                        addRequestHeader("Cookie", cookies)
                    }
                    setDescription("Mengunduh file via NeoBrowser...")
                    setTitle(fileName)
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                }
                val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(request)
                Toast.makeText(this, "Mengunduh: $fileName", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Gagal mengunduh: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }

        tabs.add(webView)
        switchToTab(tabs.size - 1)
        webView.loadUrl(url)
    }

    private fun switchToTab(index: Int) {
        if (index < 0 || index >= tabs.size) return
        currentTabIndex = index
        webViewContainer.removeAllViews()
        webViewContainer.addView(tabs[currentTabIndex])
        urlInput.setText(tabs[currentTabIndex].url ?: "")
        btnTabs.text = tabs.size.toString()
    }

    private fun closeTab(index: Int) {
        if (tabs.size <= 1) {
            Toast.makeText(this, "Minimal 1 tab harus terbuka", Toast.LENGTH_SHORT).show()
            return
        }
        val tabToRemove = tabs.removeAt(index)
        tabToRemove.destroy()
        if (currentTabIndex >= tabs.size) {
            currentTabIndex = tabs.size - 1
        }
        switchToTab(currentTabIndex)
    }

    private fun showTabsDialog() {
        val tabTitles = tabs.mapIndexed { idx, wv ->
            val mode = if (wv.tag == "Incognito") "[Incognito] " else ""
            val title = wv.title?.takeIf { it.isNotBlank() } ?: (wv.url ?: "Tab Baru")
            val active = if (idx == currentTabIndex) "✓ " else ""
            "$active$mode$title"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Daftar Tab (${tabs.size})")
            .setItems(tabTitles) { _, which ->
                switchToTab(which)
            }
            .setPositiveButton("+ Tab Baru") { _, _ ->
                createNewTab("https://www.google.com", isIncognito = false)
            }
            .setNeutralButton("+ Incognito") { _, _ ->
                createNewTab("https://www.google.com", isIncognito = true)
            }
            .setNegativeButton("Tutup Tab Ini") { _, _ ->
                closeTab(currentTabIndex)
            }
            .show()
    }

    private fun loadInputUrl(input: String) {
        if (input.isEmpty()) return
        val url = when {
            input.startsWith("http://") || input.startsWith("https://") || input.startsWith("file://") -> input
            input.contains(".") && !input.contains(" ") -> "https://$input"
            else -> "https://www.google.com/search?q=$input"
        }
        currentWebView.loadUrl(url)
    }

    private fun showMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        val proxyLabel = if (currentProxy.isEmpty()) "Proxy: OFF" else "Proxy: ON"
        popup.menu.add(0, 1, 0, "Tab Baru")
        popup.menu.add(0, 2, 1, "Tab Incognito")
        popup.menu.add(0, 3, 2, "Download")
        popup.menu.add(0, 4, 3, "Bookmark (Simpan / Lihat)")
        popup.menu.add(0, 5, 4, "Cari di Halaman (Find)")
        popup.menu.add(0, 6, 5, proxyLabel)
        popup.menu.add(0, 7, 6, "Buka DevTools (Eruda)")
        popup.menu.add(0, 8, 7, "Mode Edit Halaman: ${if (isEditMode) "ON" else "OFF"}")
        popup.menu.add(0, 9, 8, "Jalankan JS Console")
        popup.menu.add(0, 10, 9, "AdBlock: ${if (isAdBlockEnabled) "ON" else "OFF"}")
        popup.menu.add(0, 11, 10, "Mode Desktop: ${if (isDesktopMode) "ON" else "OFF"}")
        popup.menu.add(0, 12, 11, "Mode Gelap Web: ${if (isDarkMode) "ON" else "OFF"}")
        popup.menu.add(0, 13, 12, "Hapus Cache & History")

        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> createNewTab("https://www.google.com", false)
                2 -> createNewTab("https://www.google.com", true)
                3 -> startActivity(Intent(this, DownloadsActivity::class.java))
                4 -> showBookmarksDialog()
                5 -> showFindInPageDialog()
                6 -> showProxyDialog()
                7 -> injectErudaDevTools()
                8 -> toggleDesignMode()
                9 -> showJsConsoleDialog()
                10 -> {
                    isAdBlockEnabled = !isAdBlockEnabled
                    Toast.makeText(this, "AdBlock: ${if (isAdBlockEnabled) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
                    currentWebView.reload()
                }
                11 -> toggleDesktopMode()
                12 -> toggleDarkMode()
                13 -> {
                    currentWebView.clearCache(true)
                    currentWebView.clearHistory()
                    CookieManager.getInstance().removeAllCookies(null)
                    Toast.makeText(this, "Cache, history & cookies dibersihkan", Toast.LENGTH_SHORT).show()
                }
            }
            true
        }
        popup.show()
    }

    private fun showProxyDialog() {
        val input = EditText(this).apply {
            hint = "host:port (contoh: 127.0.0.1:8080)"
            setText(currentProxy)
        }
        AlertDialog.Builder(this)
            .setTitle("Pengaturan Proxy")
            .setMessage("Masukkan alamat proxy HTTP/HTTPS (kosongkan atau tekan Matikan untuk koneksi normal):")
            .setView(input)
            .setPositiveButton("Aktifkan") { _, _ ->
                val proxyStr = input.text.toString().trim()
                if (proxyStr.isEmpty()) clearProxy() else applyProxy(proxyStr)
            }
            .setNegativeButton("Matikan Proxy") { _, _ -> clearProxy() }
            .setNeutralButton("Batal", null)
            .show()
    }

    private fun applyProxy(proxyRule: String) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            Toast.makeText(this, "Perangkat tidak mendukung Proxy Override di WebView", Toast.LENGTH_LONG).show()
            return
        }
        try {
            val proxyConfig = ProxyConfig.Builder().addProxyRule(proxyRule).build()
            ProxyController.getInstance().setProxyOverride(
                proxyConfig,
                ContextCompat.getMainExecutor(this)
            ) {
                currentProxy = proxyRule
                Toast.makeText(this, "Proxy aktif: $proxyRule", Toast.LENGTH_SHORT).show()
                currentWebView.reload()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Format proxy tidak valid: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun clearProxy() {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            ProxyController.getInstance().clearProxyOverride(
                ContextCompat.getMainExecutor(this)
            ) {
                currentProxy = ""
                Toast.makeText(this, "Proxy dimatikan", Toast.LENGTH_SHORT).show()
                currentWebView.reload()
            }
        }
    }

    private fun showBookmarksDialog() {
        val items = bookmarks.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Bookmark")
            .setItems(items) { _, which -> currentWebView.loadUrl(bookmarks[which]) }
            .setPositiveButton("Simpan Halaman Ini") { _, _ ->
                val url = currentWebView.url
                if (!url.isNullOrBlank() && !bookmarks.contains(url)) {
                    bookmarks.add(url)
                    Toast.makeText(this, "Bookmark ditambahkan!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun showFindInPageDialog() {
        val input = EditText(this)
        input.hint = "Ketik kata yang dicari..."
        AlertDialog.Builder(this)
            .setTitle("Cari di Halaman")
            .setView(input)
            .setPositiveButton("Cari") { _, _ ->
                val query = input.text.toString()
                if (query.isNotEmpty()) currentWebView.findAllAsync(query)
            }
            .setNegativeButton("Bersihkan") { _, _ -> currentWebView.clearMatches() }
            .show()
    }

    private fun injectErudaDevTools() {
        val js = """
            (function () {
                if (window.eruda) { eruda.show(); return; }
                var script = document.createElement('script');
                script.src = 'https://cdn.jsdelivr.net/npm/eruda';
                document.body.appendChild(script);
                script.onload = function () { eruda.init(); eruda.show(); };
            })();
        """.trimIndent()
        currentWebView.evaluateJavascript(js, null)
        Toast.makeText(this, "Memuat DevTools (Eruda)...", Toast.LENGTH_SHORT).show()
    }

    private fun toggleDesignMode() {
        isEditMode = !isEditMode
        val mode = if (isEditMode) "on" else "off"
        currentWebView.evaluateJavascript("document.designMode = '$mode';", null)
        Toast.makeText(this, "Mode Edit Halaman: ${mode.uppercase()}", Toast.LENGTH_SHORT).show()
    }

    private fun showJsConsoleDialog() {
        val input = EditText(this)
        input.hint = "Contoh: document.title = 'Halo';"
        AlertDialog.Builder(this)
            .setTitle("Jalankan JavaScript")
            .setView(input)
            .setPositiveButton("Jalankan") { _, _ ->
                val code = input.text.toString()
                currentWebView.evaluateJavascript(code) { result ->
                    Toast.makeText(this, "Hasil: $result", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun toggleDesktopMode() {
        isDesktopMode = !isDesktopMode
        currentWebView.settings.userAgentString = if (isDesktopMode) desktopUA else WebSettings.getDefaultUserAgent(this)
        Toast.makeText(this, "Mode Desktop: ${if (isDesktopMode) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
        currentWebView.reload()
    }

    private fun applyDarkModeToWebView(webView: WebView) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, isDarkMode)
        } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
            @Suppress("DEPRECATION")
            WebSettingsCompat.setForceDark(
                webView.settings,
                if (isDarkMode) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
            )
        }
    }

    private fun toggleDarkMode() {
        isDarkMode = !isDarkMode
        applyDarkModeToWebView(currentWebView)
        Toast.makeText(this, "Mode Gelap Web: ${if (isDarkMode) "ON" else "OFF"}", Toast.LENGTH_SHORT).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (customView != null) {
            val decor = window.decorView as FrameLayout
            decor.removeView(customView)
            customView = null
            customViewCallback?.onCustomViewHidden()
            customViewCallback = null
        } else if (currentWebView.canGoBack()) {
            currentWebView.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
