package it.liberafvg.emergenze

import android.app.Application
import it.liberafvg.emergenze.data.CrashLog
import org.osmdroid.config.Configuration
import java.io.File

class EmergenzeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        // osmdroid: user agent identificabile (policy tile OSM) e cache nella memoria privata dell'app
        val conf = Configuration.getInstance()
        conf.load(this, getSharedPreferences("osmdroid", MODE_PRIVATE))
        conf.userAgentValue = "UtilitaFVG/${BuildConfig.VERSION_NAME} (Android; app open source non ufficiale)"
        val base = File(cacheDir, "osmdroid")
        conf.osmdroidBasePath = base
        conf.osmdroidTileCache = File(base, "tiles")
        conf.tileFileSystemCacheMaxBytes = 80L * 1024 * 1024
        conf.tileFileSystemCacheTrimBytes = 60L * 1024 * 1024
    }
}
