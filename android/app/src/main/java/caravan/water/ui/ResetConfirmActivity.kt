package caravan.water.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import caravan.water.meter.MeterStore
import caravan.water.meter.MeterWork

/** Opened from a widget's reset button: confirm over the home screen, then reset in the background. */
class ResetConfirmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state = MeterStore.current(this)
        if (!state.hasMeter) {
            finish()
            return
        }
        setContent {
            AppTheme {
                Dialog(onDismissRequest = ::finish) {
                    Surface(shape = RoundedCornerShape(28.dp), color = Palette.Card) {
                        ResetConfirmContent(
                            state = state,
                            onCancel = ::finish,
                            onConfirm = {
                                MeterWork.resetNow(this)
                                finish()
                            },
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
            }
        }
    }
}
