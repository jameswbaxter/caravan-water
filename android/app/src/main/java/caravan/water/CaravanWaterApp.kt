package caravan.water

import android.app.Application
import caravan.water.meter.MeterWork

class CaravanWaterApp : Application() {
    override fun onCreate() {
        super.onCreate()
        MeterWork.scheduleHourly(this)
    }
}
