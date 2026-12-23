package my.transit.kltracker

import android.app.Application
import org.osmdroid.config.Configuration
import java.io.File

class KLTransitApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val config = Configuration.getInstance()
        config.userAgentValue = "${packageName}/${BuildConfig.VERSION_NAME}"
        val osmBase = File(cacheDir, "osmdroid").apply { mkdirs() }
        val osmTiles = File(osmBase, "tiles").apply { mkdirs() }
        config.osmdroidBasePath = osmBase
        config.osmdroidTileCache = osmTiles
    }
}
