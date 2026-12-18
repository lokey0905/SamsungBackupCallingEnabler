package app.lokey0905.backupcalling

import android.app.Application
import app.lokey0905.backupcalling.shizuku.ShizukuManager
import rikka.sui.Sui

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Root 裝置若安裝了 Sui，可直接使用而不需要 Shizuku App。
        runCatching { Sui.init(packageName) }
        ShizukuManager.init(this)
    }
}
