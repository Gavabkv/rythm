package com.example.pulse

import android.app.Application

class PulseApplication : Application() {

    val pulseEngine: PulseEngine by lazy { PulseEngine(this) }

    val workoutEngine: WorkoutEngine by lazy { WorkoutEngine(this, pulseEngine) }

    val updateController: com.example.pulse.update.UpdateController by lazy {
        com.example.pulse.update.UpdateController(this)
    }
}