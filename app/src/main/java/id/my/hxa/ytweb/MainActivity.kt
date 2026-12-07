package id.my.hxa.ytweb

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.app.AlertDialog
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.Toast
import java.io.ByteArrayInputStream

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private lateinit var container: FrameLayout
    private lateinit var backButton: android.widget.Button

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private var fileCallback: ValueCallback<Array<Uri>>? = null

    @Volatile
    private var isPlaying: Boolean = false

    private val prefs by lazy { getSharedPreferences("ytweb", MODE_PRIVATE) }
    private var antiAd: Boolean
        get() = prefs.getBoolean("anti_ad", true)
        set(value) = prefs.edit().putBoolean("anti_ad", value).apply()
    private var bgPlay: Boolean
        get() = prefs.getBoolean("bg_play", true)
        set(value) = prefs.edit().putBoolean("bg_play", value).apply()
    private var skipSeg: Boolean
        get() = prefs.getBoolean("skip_seg", true)
        set(value) = prefs.edit().putBoolean("skip_seg", value).apply()

    // Jembatan kecil dari halaman web: melaporkan status putar video ke aplikasi,
    // dipakai untuk memutuskan masuk PiP dan menjaga layanan latar, plus
    // pengambilan segmen intro/outro dari SponsorBlock.
    inner class Bridge {
        @JavascriptInterface
        fun setPlaying(playing: Boolean) {
            isPlaying = playing
        }

        private val segCache = HashMap<String, String>()

        // Ambil segmen intro/outro video ini dari SponsorBlock lalu
        // serahkan ke halaman sbg window.__ytwebSegData. Hasil (termasuk
        // yg kosong) disimpan biar video yg sama tidak ditanya 2x.
        @JavascriptInterface
        fun fetchSegments(videoId: String) {
            if (!videoId.matches(Regex("[A-Za-z0-9_-]{6,20}"))) return
            synchronized(segCache) {
                segCache[videoId]?.let { js ->
                    runOnUiThread { webView.evaluateJavascript("window.__ytwebSegData = $js;", null) }
                    return
                }
            }
            Thread {
                var js = "[]"
                try {
                    val cats = java.net.URLEncoder.encode("[\"intro\",\"outro\"]", "UTF-8")
                    val conn = java.net.URL(
                        "https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=$cats"
                    ).openConnection() as java.net.HttpURLConnection
                    conn.connectTimeout = 10000
                    conn.readTimeout = 10000
                    conn.setRequestProperty("User-Agent", "ytweb")
                    if (conn.responseCode == 200) {
                        val teks = conn.inputStream.bufferedReader().readText()
                        val arr = org.json.JSONArray(teks)
                        val out = org.json.JSONArray()
                        for (i in 0 until arr.length()) {
                            val seg = arr.getJSONObject(i).getJSONArray("segment")
                            val item = org.json.JSONObject()
                            item.put("s", seg.getDouble(0))
                            item.put("e", seg.getDouble(1))
                            item.put(
                                "c",
                                arr.getJSONObject(i).optString("category", "")
                            )
                            out.put(item)
                        }
                        js = out.toString()
                    }
                } catch (e: Exception) {
                    // Tidak ada segmen / jaringan gagal: halaman diam saja.
                }
                synchronized(segCache) { segCache[videoId] = js }
                runOnUiThread { webView.evaluateJavascript("window.__ytwebSegData = $js;", null) }
            }.start()
        }
    }

    companion object {
        private const val HOME_URL = "https://m.youtube.com/"
        private const val REQ_FILE_CHOOSER = 1001
        private const val REQ_MEDIA_PERMS = 1002
        private const val REQ_NOTIF = 1003

        private val AD_HOSTS = listOf(
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "googleads.com",
            "adservice.google.com",
            "ads.youtube.com",
            "imasdk.googleapis.com",
            "pagead2.googlesyndication.com",
            "www.googleadservices.com",
            "tpc.googlesyndication.com",
            "ad.youtube.com",
            "static.doubleclick.net",
            "securepubads.g.doubleclick.net"
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Edge-to-edge manual (v1.3.3): opt-out tema dibuang karena
        // menahan jendela di wilayah aman dan mengalahkan mode
        // cutout shortEdges. Sebagai gantinya jendela dibiarkan
        // melebar penuh, lalu jarak bar sistem ditiru manual lewat
        // padding insets di bawah khusus tampilan biasa.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        }
        setContentView(R.layout.activity_main)

        container = findViewById(R.id.web_container)
        // Tiru perilaku lama (konten di bawah status bar) khusus
        // tampilan biasa: akar tampilan diberi bantalan sebesar
        // insets bar sistem. Pas layar penuh bantalannya nol, jadi
        // video melebar sampai ke area punch hole.
        val akar = container.parent as View
        akar.setOnApplyWindowInsetsListener { v, insets ->
            if (customView == null) {
                @Suppress("DEPRECATION")
                v.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
            } else {
                v.setPadding(0, 0, 0, 0)
            }
            insets
        }
        webView = findViewById(R.id.webview)
        progress = findViewById(R.id.progress)
        backButton = findViewById(R.id.back_button)
        backButton.setOnClickListener {
            webView.stopLoading()
            backButton.visibility = View.GONE
            webView.loadUrl(HOME_URL)
        }

        setupWebView()
        updateBackgroundService()
        maybeRequestNotificationPermission()

        val startUrl = intent?.dataString?.takeIf { it.contains("youtu", ignoreCase = true) }
            ?: HOME_URL
        if (savedInstanceState == null) {
            webView.loadUrl(startUrl)
        } else {
            webView.restoreState(savedInstanceState)
        }
    }

    private fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQ_NOTIF
                )
            }
        }
    }

    private fun updateBackgroundService() {
        val intent = Intent(this, BackgroundService::class.java)
        if (bgPlay) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
        } else {
            stopService(intent)
        }
    }

    private fun chromeUserAgent(): String {
        val model = Build.MODEL ?: "Android"
        val release = Build.VERSION.RELEASE ?: "14"
        // Tanpa penanda "wv" supaya halaman login Google tidak menolak WebView ini.
        return "Mozilla/5.0 (Linux; Android $release; $model) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/131.0.6778.135 Mobile Safari/537.36"
    }

    // Tombol kembali ke YouTube HANYA tampil di halaman login Google
    // (accounts.google.com), sesuai permintaan user: jalan pulang yg
    // jelas pas alur login membawanya keluar dari halaman YouTube.
    private fun perbaruiTombolKembali(url: String?) {
        val host = try {
            Uri.parse(url ?: "").host ?: ""
        } catch (e: Exception) {
            ""
        }
        backButton.visibility = if (host == "accounts.google.com") View.VISIBLE else View.GONE
    }

    private fun setupWebView() {
        val s: WebSettings = webView.settings
        s.javaScriptEnabled = true
        s.setSupportMultipleWindows(true)
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.mediaPlaybackRequiresUserGesture = false
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.builtInZoomControls = false
        s.displayZoomControls = false
        s.cacheMode = WebSettings.LOAD_DEFAULT
        s.userAgentString = chromeUserAgent()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            s.safeBrowsingEnabled = true
        }

        webView.addJavascriptInterface(Bridge(), "YTWebBridge")

        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(webView, true)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url
                val host = url.host ?: return false
                val scheme = url.scheme ?: ""
                if (scheme == "intent") {
                    return tanganiIntent(view, url)
                }
                if (scheme == "mailto" || scheme == "tel") {
                    return try {
                        startActivity(Intent(Intent.ACTION_VIEW, url))
                        true
                    } catch (e: Exception) {
                        true
                    }
                }
                // Semua subdomain google.* wajib ikut di dalam, termasuk
                // domain regional (accounts.google.co.id dst): alur login,
                // tambah akun, dan logout Google mampir ke sana. Pola
                // regex lama rusak: matches() menuntut kecocokan seluruh
                // string, jadi accounts.google.com tidak pernah lolos
                // dan malah dilempar ke Chrome (ketahuan dari toast
                // pelacak di build debug 7 Des).
                val domainGoogle = host.matches(
                    Regex("^(.*\\.)?google\\.[a-z]{2,}(\\.[a-z]{2})?$")
                )
                val stayInside = host.endsWith("youtube.com") ||
                    host.endsWith("youtu.be") ||
                    domainGoogle ||
                    host.endsWith("googleapis.com") ||
                    host.endsWith("gstatic.com") ||
                    host.endsWith("googleusercontent.com")
                if (stayInside) return false
                // Tautan keluar (termasuk music.youtube.com) dibuka di peramban luar,
                // karena aplikasi ini khusus YouTube video; musik memakai Mousike.
                return try {
                    startActivity(Intent(Intent.ACTION_VIEW, url))
                    true
                } catch (e: Exception) {
                    false
                }
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (!antiAd) return null
                val url = request.url
                val host = url.host ?: return null
                val blockedHost = AD_HOSTS.any { host == it || host.endsWith("." + it) }
                val path = url.path ?: ""
                val blockedPath = path.contains("/pagead/") || path.contains("/get_midroll_")
                if (blockedHost || blockedPath) {
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                return null
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                perbaruiTombolKembali(url)
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                perbaruiTombolKembali(url)
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                CookieManager.getInstance().flush()
                injectPlaybackWatcher(view)
                if (bgPlay) injectBackgroundKeepAlive(view)
                if (antiAd) injectAntiAd(view)
                if (skipSeg) injectSkipWatcher(view)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            // Tautan yg membuka jendela baru (target _blank / window.open,
            // dipakai alur login Google) dimuat di WebView yg sama; tanpa
            // ini ketukannya bisa terlempar keluar ke Chrome dan loginnya
            // tidak nyambung ke aplikasi (keluhan user 7 Des).
            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message
            ): Boolean {
                val url = view.hitTestResult.extra
                if (url != null) view.loadUrl(url)
                return false
            }

            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.progress = newProgress
                progress.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
            }

            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (customView != null) {
                    callback.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                webView.visibility = View.GONE
                progress.visibility = View.GONE
                container.addView(
                    view,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                hideSystemBars()
                requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }

            override fun onHideCustomView() {
                val cv = customView ?: return
                container.removeView(cv)
                customView = null
                webView.visibility = View.VISIBLE
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                showSystemBars()
                requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = filePathCallback
                val intent = try {
                    fileChooserParams.createIntent()
                } catch (e: Exception) {
                    Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*" }
                }
                return try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, REQ_FILE_CHOOSER)
                    true
                } catch (e: Exception) {
                    fileCallback = null
                    false
                }
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                val wanted = mutableListOf<String>()
                if (PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources) {
                    wanted.add(Manifest.permission.RECORD_AUDIO)
                }
                if (PermissionRequest.RESOURCE_VIDEO_CAPTURE in request.resources) {
                    wanted.add(Manifest.permission.CAMERA)
                }
                if (wanted.isEmpty()) {
                    request.deny()
                    return
                }
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                    // Di bawah Android 6 izin diberikan saat pemasangan.
                    request.grant(request.resources)
                    return
                }
                val missing = wanted.filter {
                    checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
                }
                if (missing.isEmpty()) {
                    request.grant(request.resources)
                } else {
                    requestPermissions(missing.toTypedArray(), REQ_MEDIA_PERMS)
                    request.deny()
                    Toast.makeText(
                        this@MainActivity,
                        "Berikan izin lalu ulangi aksinya",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let { controller ->
                controller.hide(WindowInsets.Type.systemBars())
                controller.systemBarsBehavior =
                    android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        }
    }

    private fun showSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.show(WindowInsets.Type.systemBars())
        } else {
            // jangan cuma VISIBLE: bendera layout edge-to-edge yg
            // dipasang di onCreate harus ikut dikembalikan
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        }
    }

    // Melaporkan status putar ke aplikasi lewat jembatan, tiap detik.
    private fun injectPlaybackWatcher(view: WebView) {
        val js = """
            (function() {
              if (window.__ytwebWatcher) return;
              window.__ytwebWatcher = true;
              var last = null;
              setInterval(function() {
                var v = document.querySelector('video');
                var p = !!(v && !v.paused && !v.ended);
                if (p !== last) {
                  last = p;
                  try { window.YTWebBridge.setPlaying(p); } catch (e) {}
                }
              }, 1000);
            })();
        """.trimIndent()
        view.evaluateJavascript(js, null)
    }

    // Menahan halaman supaya tidak menjeda video saat aplikasi disembunyikan:
    // status visibilitas halaman selalu dilaporkan terlihat.
    private fun injectBackgroundKeepAlive(view: WebView) {
        val js = """
            (function() {
              if (window.__ytwebBg) return;
              window.__ytwebBg = true;
              try {
                Object.defineProperty(document, 'visibilityState', {
                  configurable: true,
                  get: function() { return 'visible'; }
                });
                Object.defineProperty(document, 'hidden', {
                  configurable: true,
                  get: function() { return false; }
                });
              } catch (e) {}
              function swallow(e) { e.stopImmediatePropagation(); }
              window.addEventListener('visibilitychange', swallow, true);
              document.addEventListener('visibilitychange', swallow, true);
            })();
        """.trimIndent()
        view.evaluateJavascript(js, null)
    }

    // Anti iklan tampilan: sembunyikan slot iklan di umpan, hasil pencarian, dan samping pemutar.
    // Iklan di dalam video: percepat sampai habis saat pemutar menandai iklan sedang tampil,
    // lalu klik tombol lewati bila ada. Tidak menyentuh aliran video utama.
    private fun injectAntiAd(view: WebView) {
        val js = """
            (function() {
              if (window.__ytwebAntiAd) return;
              window.__ytwebAntiAd = true;
              var hideSelectors = [
                'ytm-ad-slot-renderer',
                'ytm-companion-slot',
                'ytm-display-ad-renderer',
                'ytm-promoted-video-renderer',
                'ytm-promoted-sparkles-web-renderer',
                'ytd-ad-slot-renderer',
                'ytd-display-ad-renderer',
                'ytd-promoted-video-renderer',
                'ytd-promoted-sparkles-web-renderer',
                '.ad-container',
                '[class="ad-div"]'
              ];
              function sweep() {
                hideSelectors.forEach(function(sel) {
                  document.querySelectorAll(sel).forEach(function(el) {
                    el.style.display = 'none';
                  });
                });
                var player = document.querySelector('.html5-video-player');
                if (player && player.classList.contains('ad-showing')) {
                  var v = player.querySelector('video');
                  if (v && isFinite(v.duration) && v.duration > 0) {
                    try { v.currentTime = v.duration; } catch (e) {}
                  }
                  var skip = document.querySelector(
                    '.ytp-skip-ad-button, .ytp-ad-skip-button, .skip-ad-button'
                  );
                  if (skip) { try { skip.click(); } catch (e) {} }
                }
              }
              setInterval(sweep, 500);
              sweep();
            })();
        """.trimIndent()
        view.evaluateJavascript(js, null)
    }

    // Setelan aplikasi disisipkan sbg satu seksi di halaman Pengaturan
    // YouTube (perintah user 7 Des): tombol melayang dihapus, semua
    // setelan pindah ke sini dan HANYA muncul di halaman ini. Barisnya
    private fun injectSkipWatcher(view: WebView) {
        val js = """
            (function() {
              if (window.__ytwebSkip) return;
              window.__ytwebSkip = true;
              var videoId = null;
              var btn = null;
              var segAktif = null;
              var lompatTerakhir = 0;
              function lompat() {
                var now = Date.now();
                if (now - lompatTerakhir < 600) return;
                lompatTerakhir = now;
                var v = document.querySelector('video');
                if (v && segAktif) { try { v.currentTime = segAktif.e; } catch (e) {} }
                if (btn) btn.style.display = 'none';
              }
              function buatTombol() {
                // Tombol ditempel ke body dgn position fixed + z-index
                // maksimum, BUKAN ke dalam pemutar: di v1.3.x tombol
                // di dalam pemutar ketutup lapisan ketuk YouTube jadi
                // ketukan malah memanggil kontrol (bukti rekaman layar
                // user). Posisinya dihitung dari kotak video tiap
                // interval. Ketukan ditangani di touchend + click dgn
                // stopPropagation biar tidak diteruskan ke pemutar.
                var b = document.createElement('button');
                b.style.cssText = 'position:fixed;right:12px;bottom:64px;z-index:2147483647;' +
                  'background:rgba(0,0,0,.8);color:#fff;border:1px solid rgba(255,255,255,.35);' +
                  'border-radius:4px;padding:8px 14px;font-size:13px;font-family:Roboto,Arial,sans-serif;cursor:pointer;touch-action:manipulation';
                b.addEventListener('touchstart', function(ev) {
                  ev.stopPropagation();
                }, true);
                b.addEventListener('touchend', function(ev) {
                  ev.stopPropagation();
                  ev.preventDefault();
                  lompat();
                }, true);
                b.addEventListener('click', function(ev) {
                  ev.stopPropagation();
                  ev.preventDefault();
                  lompat();
                }, true);
                return b;
              }
              function indukTombol(player) {
                // Saat layar penuh, cuma isi elemen fullscreen yg
                // ditampilkan; tombol di body hilang dari layar
                // (kejadian v1.4.1: tombol cuma muncul di potret).
                // Di layar penuh tombol ditempel ke elemen fullscreen
                // itu sendiri (tingkat teratas subtree yg tampil),
                // di luar layar penuh balik ke body.
                var fs = document.fullscreenElement ||
                  document.webkitFullscreenElement;
                return fs ? fs : document.body;
              }
              // Jaring pengaman ketukan: pendengar capture di document
              // memeriksa koordinat sentuh lawan kotak tombol. Di
              // landscape v1.4.2 tombolnya KELIHATAN di dalam pemutar
              // tapi ketukan tetap direbut lapisan pemutar; capture di
              // document jalan paling dulu, jadi ketukan di atas kotak
              // tombol selalu menang di mana pun tombolnya menempel.
              function kenaTombol(x, y) {
                if (!btn || btn.style.display === 'none' || !segAktif) {
                  return false;
                }
                var r = btn.getBoundingClientRect();
                return x >= r.left && x <= r.right &&
                  y >= r.top && y <= r.bottom;
              }
              document.addEventListener('touchend', function(ev) {
                var t = ev.changedTouches && ev.changedTouches[0];
                if (t && kenaTombol(t.clientX, t.clientY)) {
                  ev.stopPropagation();
                  ev.preventDefault();
                  lompat();
                }
              }, true);
              document.addEventListener('click', function(ev) {
                if (kenaTombol(ev.clientX, ev.clientY)) {
                  ev.stopPropagation();
                  ev.preventDefault();
                  lompat();
                }
              }, true);
              setInterval(function() {
                var m = location.search.match(/[?&]v=([A-Za-z0-9_-]{6,20})/);
                var id = (location.pathname === '/watch' && m) ? m[1] : null;
                if (id !== videoId) {
                  videoId = id;
                  window.__ytwebSegData = null;
                  segAktif = null;
                  if (btn) btn.style.display = 'none';
                  if (id) {
                    try { window.YTWebBridge.fetchSegments(id); } catch (e) {}
                  }
                }
                if (!id || !window.__ytwebSegData) return;
                var player = document.querySelector('.html5-video-player');
                var v = document.querySelector('video');
                if (!player || !v) return;
                if (player.classList.contains('ad-showing')) {
                  if (btn) btn.style.display = 'none';
                  return;
                }
                var t = v.currentTime;
                var kena = null;
                for (var i = 0; i < window.__ytwebSegData.length; i++) {
                  var s = window.__ytwebSegData[i];
                  if (t >= s.s && t < s.e - 0.2) { kena = s; break; }
                }
                if (kena) {
                  segAktif = kena;
                  if (!btn) btn = buatTombol();
                  var induk = indukTombol(player);
                  if (btn.parentElement !== induk) induk.appendChild(btn);
                  btn.textContent = kena.c === 'outro' ? 'Lewati Outro' : 'Lewati Intro';
                  if (induk === document.body) {
                    btn.style.position = 'fixed';
                    var r = v.getBoundingClientRect();
                    btn.style.right = Math.max(8, window.innerWidth - r.right + 12) + 'px';
                    btn.style.bottom = Math.max(8, window.innerHeight - r.bottom + 56) + 'px';
                  } else {
                    btn.style.position = 'absolute';
                    btn.style.right = '16px';
                    btn.style.bottom = '96px';
                  }
                  btn.style.display = 'block';
                } else if (btn) {
                  btn.style.display = 'none';
                }
              }, 300);
            })();
        """.trimIndent()
        view.evaluateJavascript(js, null)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Tekan Home saat video berjalan: masuk Picture in Picture (Android 8+).
        if (bgPlay && isPlaying && customView == null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
        ) {
            try {
                enterPictureInPictureMode(
                    PictureInPictureParams.Builder()
                        .setAspectRatio(Rational(16, 9))
                        .build()
                )
            } catch (e: Exception) {
                // Perangkat tidak mendukung PiP; mode audio latar tetap berjalan.
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) {
            progress.visibility = View.GONE
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (customView != null) {
            (webView.webChromeClient as? WebChromeClient)?.onHideCustomView()
            return
        }
        // Di beranda YouTube tombol kembali jangan cuma mundur ke tab
        // atau halaman sebelumnya: kasih pilihan keluar aplikasi,
        // ke layar awal, atau batal. Riwayat habis juga diperlakukan
        // sama krn posisinya setara beranda.
        if (diBerandaYoutube() || !webView.canGoBack()) {
            dialogPilihanKeluar()
            return
        }
        webView.goBack()
    }

    // Tautan intent:// dari halaman Google (tambah akun, logout)
    // jangan ditembakkan mentah-mentah: isinya alamat https biasa yg
    // dibungkus format intent, dan Android akan menyerahkannya ke
    // Chrome. Alamat https di dalamnya dimuat di WebView saja, begitu
    // juga alamat cadangannya (browser_fallback_url) bila ada. Yg
    // diteruskan ke aplikasi luar cuma intent aplikasi beneran dgn
    // skema khusus, bukan http/https.
    private fun tanganiIntent(view: WebView, url: Uri): Boolean {
        return try {
            val intent = Intent.parseUri(url.toString(), Intent.URI_INTENT_SCHEME)
            val fallback = intent.getStringExtra("browser_fallback_url")
            if (fallback != null) {
                view.loadUrl(fallback)
                return true
            }
            val data = intent.data
            if (data != null &&
                (data.scheme == "https" || data.scheme == "http")
            ) {
                view.loadUrl(data.toString())
                return true
            }
            val pkg = intent.`package` ?: intent.component?.packageName
            if (pkg == "com.android.chrome") {
                true
            } else {
                startActivity(intent)
                true
            }
        } catch (e: Exception) {
            true
        }
    }

    private fun diBerandaYoutube(): Boolean {
        val url = webView.url ?: return false
        return try {
            val uri = Uri.parse(url)
            val host = uri.host ?: return false
            if (!host.endsWith("youtube.com")) return false
            val path = uri.path ?: "/"
            path == "/" || path.isEmpty()
        } catch (e: Exception) {
            false
        }
    }

    private fun dialogPilihanKeluar() {
        AlertDialog.Builder(this)
            .setMessage("Keluar dari aplikasi?")
            .setPositiveButton("Keluar") { _, _ -> finishAffinity() }
            .setNeutralButton("Layar Awal") { _, _ -> finish() }
            .setNegativeButton("Batal", null)
            .show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_FILE_CHOOSER) {
            val result: Array<Uri>? = when {
                resultCode != RESULT_OK -> null
                data?.clipData != null -> {
                    val cd = data.clipData!!
                    Array(cd.itemCount) { i -> cd.getItemAt(i).uri }
                }
                data?.data != null -> arrayOf(data.data!!)
                else -> null
            }
            fileCallback?.onReceiveValue(result)
            fileCallback = null
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val url = intent.dataString
        if (!url.isNullOrBlank()) {
            webView.loadUrl(url)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onPause() {
        // Saat putar latar aktif, WebView sengaja tidak dijeda supaya audio lanjut.
        if (!bgPlay) {
            webView.onPause()
        }
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        if (bgPlay) updateBackgroundService()
    }

    override fun onDestroy() {
        stopService(Intent(this, BackgroundService::class.java))
        CookieManager.getInstance().flush()
        webView.destroy()
        super.onDestroy()
    }
}
