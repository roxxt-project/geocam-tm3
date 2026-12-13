package id.geocam.tm3

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import id.geocam.tm3.ui.GeoCamApp
import id.geocam.tm3.ui.GeoCamTheme

class MainActivity : ComponentActivity() {
    private var volumeShutterHandler: (() -> Boolean)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Always keep status & navigation bar icons white over the dark camera viewfinder.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            GeoCamTheme {
                GeoCamApp(
                    onRegisterVolumeShutter = { handler -> volumeShutterHandler = handler },
                )
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (event?.repeatCount == 0 && volumeShutterHandler?.invoke() == true) {
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
