package id.my.hxa.ytweb

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// Layar awal native, pola dari ShinyColors Launcher: ikon dan nama
// aplikasi, tombol besar membuka WebView, lalu panel setelan native
// di bawahnya. Setelan sengaja tidak lagi disisipkan ke halaman
// Pengaturan YouTube krn halaman itu tidak bisa ditembus dari JS
// (empat versi gagal); di sini saklarnya native, pasti jalan.
class StartActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private var idUnduhan: Long = -1
    private var penerimaUnduhan: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_start)
        pasangInsets()

        prefs = getSharedPreferences("ytweb", MODE_PRIVATE)

        val namaVersi = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
        findViewById<TextView>(R.id.tvVersi).text = "Versi aplikasi $namaVersi"

        val swAnti = findViewById<TogglePill>(R.id.swAntiIklan)
        val swLatar = findViewById<TogglePill>(R.id.swLatar)
        val swLewati = findViewById<TogglePill>(R.id.swLewati)
        swAnti.isChecked = prefs.getBoolean("anti_ad", true)
        swLatar.isChecked = prefs.getBoolean("bg_play", true)
        swLewati.isChecked = prefs.getBoolean("skip_seg", true)
        swAnti.setOnCheckedChangeListener { v ->
            prefs.edit().putBoolean("anti_ad", v).apply()
        }
        swLatar.setOnCheckedChangeListener { v ->
            prefs.edit().putBoolean("bg_play", v).apply()
        }
        swLewati.setOnCheckedChangeListener { v ->
            prefs.edit().putBoolean("skip_seg", v).apply()
        }

        findViewById<Button>(R.id.btnBuka).setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java))
        }
        findViewById<Button>(R.id.btnCekUpdate).setOnClickListener {
            cekUpdate()
        }
        findViewById<TextView>(R.id.tvHapusData).setOnClickListener {
            dialogHapusData()
        }
        findViewById<TextView>(R.id.tvEmail).setOnClickListener {
            buka("mailto:dev@hxa.my.id")
        }
        findViewById<TextView>(R.id.tvGithub).setOnClickListener {
            buka("https://github.com/craxid")
        }
    }

    // Cek update ala Mousike: ambil berkas update.json dari server,
    // bandingkan versionCode-nya dgn yg terpasang. Bila lebih baru,
    // tawarkan unduh; APK-nya diunduh DownloadManager lalu pemasang
    // sistem dibuka otomatis begitu unduhan selesai.
    private fun cekUpdate() {
        Toast.makeText(this, "Memeriksa update...", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val conn = URL(FEED_UPDATE).openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 10000
                val json = JSONObject(
                    conn.inputStream.bufferedReader().use { it.readText() }
                )
                val kodeBaru = json.optInt("versionCode", -1)
                val namaBaru = json.optString("versionName", "")
                val urlApk = json.optString("url", "")
                val catatan = json.optString("notes", "")
                val kodeIni = kodeVersiTerpasang()
                runOnUiThread {
                    when {
                        kodeBaru > kodeIni && urlApk.isNotEmpty() ->
                            dialogUpdate(namaBaru, catatan, urlApk)
                        kodeBaru in 0..kodeIni ->
                            Toast.makeText(
                                this, "LazyTube sudah versi terbaru",
                                Toast.LENGTH_LONG
                            ).show()
                        else ->
                            Toast.makeText(
                                this, "Gagal memeriksa update",
                                Toast.LENGTH_SHORT
                            ).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(
                        this, "Gagal memeriksa update, periksa koneksi internet",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }.start()
    }

    private fun kodeVersiTerpasang(): Int {
        return try {
            val info = packageManager.getPackageInfo(packageName, 0)
            if (Build.VERSION.SDK_INT >= 28) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
        } catch (e: Exception) {
            -1
        }
    }

    private fun dialogUpdate(namaBaru: String, catatan: String, urlApk: String) {
        val isi = if (catatan.isNotEmpty()) catatan
            else "Versi baru tersedia, unduh sekarang?"
        AlertDialog.Builder(this)
            .setTitle("LazyTube v$namaBaru tersedia")
            .setMessage(isi)
            .setPositiveButton("Unduh") { _, _ -> unduhApk(urlApk, namaBaru) }
            .setNegativeButton("Nanti", null)
            .show()
    }

    private fun unduhApk(urlApk: String, namaBaru: String) {
        // Android 8+ butuh izin pasang dari sumber tidak dikenal per aplikasi
        if (Build.VERSION.SDK_INT >= 26 &&
            !packageManager.canRequestPackageInstalls()
        ) {
            AlertDialog.Builder(this)
                .setMessage(
                    "Izinkan pemasangan dari aplikasi ini dulu supaya " +
                        "update bisa dipasang, ya."
                )
                .setPositiveButton("Buka Setelan") { _, _ ->
                    try {
                        startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:$packageName")
                            )
                        )
                    } catch (e: Exception) {
                        // abaikan bila setelannya tidak ketemu
                    }
                }
                .setNegativeButton("Batal", null)
                .show()
            return
        }
        try {
            val dm = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            val req = DownloadManager.Request(Uri.parse(urlApk))
                .setTitle("LazyTube v$namaBaru")
                .setDescription("Mengunduh update LazyTube")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                .setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS, "LazyTube.apk"
                )
            idUnduhan = dm.enqueue(req)
            daftarkanPenerimaUnduhan(dm)
            Toast.makeText(this, "Mengunduh update...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Unduhan gagal dimulai", Toast.LENGTH_SHORT).show()
        }
    }

    private fun daftarkanPenerimaUnduhan(dm: DownloadManager) {
        if (penerimaUnduhan != null) return
        val penerima = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val id = intent.getLongExtra(
                    DownloadManager.EXTRA_DOWNLOAD_ID, -1
                )
                if (id != idUnduhan) return
                val uri = try {
                    dm.getUriForDownloadedFile(id)
                } catch (e: Exception) {
                    null
                }
                if (uri == null) {
                    Toast.makeText(
                        ctx, "Unduhan selesai, buka LazyTube.apk di folder Unduhan",
                        Toast.LENGTH_LONG
                    ).show()
                    return
                }
                try {
                    val pasang = Intent(Intent.ACTION_VIEW)
                        .setDataAndType(
                            uri, "application/vnd.android.package-archive"
                        )
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(pasang)
                } catch (e: Exception) {
                    Toast.makeText(
                        ctx, "Unduhan selesai, buka LazyTube.apk di folder Unduhan",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(penerima, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(penerima, filter)
        }
        penerimaUnduhan = penerima
    }

    override fun onDestroy() {
        penerimaUnduhan?.let {
            try {
                unregisterReceiver(it)
            } catch (e: Exception) {
                // abaikan bila sudah terlepas
            }
        }
        penerimaUnduhan = null
        super.onDestroy()
    }

    private fun dialogHapusData() {
        AlertDialog.Builder(this)
            .setMessage("Hapus data login? Kamu akan keluar dari akun Google di aplikasi ini.")
            .setPositiveButton("Hapus") { _, _ ->
                CookieManager.getInstance().removeAllCookies {
                    CookieManager.getInstance().flush()
                }
                try {
                    WebStorage.getInstance().deleteAllData()
                } catch (e: Exception) {
                    // abaikan bila penyimpanan web tidak tersedia
                }
                Toast.makeText(this, "Data login dihapus", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    // Tema aplikasi ini menggambar sampai tepi layar (utk layar penuh
    // punch hole di pemutar), jadi layar awal butuh bantalan manual
    // sebesar bilah sistem biar isinya tidak tertutup.
    private fun pasangInsets() {
        val root = findViewById<View>(R.id.start_root)
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            root.setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(
                    android.view.WindowInsets.Type.systemBars()
                )
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                )
            root.setOnApplyWindowInsetsListener { v, insets ->
                @Suppress("DEPRECATION")
                v.setPadding(
                    insets.systemWindowInsetLeft,
                    insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight,
                    insets.systemWindowInsetBottom
                )
                insets
            }
        }
    }

    private fun buka(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            // abaikan bila tidak ada aplikasi penangan
        }
    }

    companion object {
        // Feed update sengaja ditaruh di web sendiri, bukan repo GitHub,
        // krn repo LazyTube masih privat dan berkas mentahnya tidak bisa
        // diambil aplikasi tanpa login.
        private const val FEED_UPDATE = "https://hxa.my.id/apps/lazytube-update.json"
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        AlertDialog.Builder(this)
            .setMessage("Keluar dari aplikasi?")
            .setPositiveButton("Keluar") { _, _ -> finish() }
            .setNegativeButton("Batal", null)
            .show()
    }
}
