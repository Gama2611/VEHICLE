package com.fleetguard.app

import android.app.Application
import com.fleetguard.app.data.AppDatabase
import com.fleetguard.app.data.SecureSettings

class FleetGuardApp : Application() {
    val db: AppDatabase by lazy { AppDatabase.build(this) }
    val settings: SecureSettings by lazy { SecureSettings(this) }
}
