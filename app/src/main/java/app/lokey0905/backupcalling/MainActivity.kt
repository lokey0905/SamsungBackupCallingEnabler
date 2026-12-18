package app.lokey0905.backupcalling

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.lokey0905.backupcalling.shizuku.ShizukuManager
import app.lokey0905.backupcalling.ui.BackupCallingTheme
import app.lokey0905.backupcalling.ui.MainScreen
import app.lokey0905.backupcalling.ui.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            BackupCallingTheme {
                MainScreen(viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 使用者可能剛從 Shizuku 回來（啟動服務或授權）。
        ShizukuManager.refresh()
    }
}
