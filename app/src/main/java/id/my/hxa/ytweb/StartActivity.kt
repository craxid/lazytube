package id.my.hxa.ytweb

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.Button
import android.widget.TextView
import android.widget.Toast

// Layar awal native, pola dari ShinyColors Launcher: ikon dan nama
// aplikasi, tombol besar membuka WebView, lalu panel setelan native
// di bawahnya. Setelan sengaja tidak lagi disisipkan ke halaman
// Pengaturan YouTube krn halaman itu tidak bisa ditembus dari JS
// (empat versi gagal); di sini saklarnya native, pasti jalan.
class StartActivity : Activity() {

    private lateinit var prefs: SharedPreferences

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
        findViewById<Button>(R.id.btnPeramban).setOnClickListener {
            buka("https://m.youtube.com/")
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

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        AlertDialog.Builder(this)
            .setMessage("Keluar dari aplikasi?")
            .setPositiveButton("Keluar") { _, _ -> finish() }
            .setNegativeButton("Batal", null)
            .show()
    }
}
