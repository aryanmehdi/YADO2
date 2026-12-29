package ir.aryanmedia.yado

import android.app.Application
import ir.aryanmedia.yado.audio.AudioEngine
import ir.aryanmedia.yado.model.AssetCache
import ir.aryanmedia.yado.model.BazaarBillingManager
import ir.aryanmedia.yado.model.Catalog
import ir.aryanmedia.yado.model.CatalogLoader
import ir.aryanmedia.yado.model.Prefs
import ir.aryanmedia.yado.ui.Fonts

class YadoApp : Application() {
    lateinit var catalog: Catalog
        private set
    lateinit var prefs: Prefs
        private set
    lateinit var billing: BazaarBillingManager
        private set
    lateinit var assetsCache: AssetCache
        private set
    lateinit var audio: AudioEngine
        private set

    override fun onCreate() {
        super.onCreate()
        Fonts.init(this)
        prefs = Prefs(this)
        billing = BazaarBillingManager(this, prefs)
        catalog = CatalogLoader.load(this)
        assetsCache = AssetCache(this)
        audio = AudioEngine(this, prefs)
    }
}
