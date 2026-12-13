package com.brainstorm.tv

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.brainstorm.tv.ui.BrainstormApp
import com.brainstorm.tv.ui.FocusKeeper

class MainActivity : ComponentActivity() {
    // Built from this activity's own application. The standard factory remembers the first one it ever saw,
    // which made each test run on the data left behind by the one before.
    val model: AppModel by viewModels { viewModelFactory { initializer { AppModel(application) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A family quiz has long gaps without button presses; keep the screen on.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        setContent { BrainstormApp(model) }
    }

    override fun onStart() {
        super.onStart()
        model.toForeground()
    }

    override fun onStop() {
        model.toBackground()
        super.onStop()
    }

    /** If nothing is selected, the first press of the remote selects the screen's main button. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val direction = event.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_CENTER
        if (direction && !FocusKeeper.hasFocus) {
            if (event.action == KeyEvent.ACTION_DOWN) FocusKeeper.restore?.invoke()
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
