package com.example.pulse.ui

import android.Manifest
import android.os.Build

/** Базовые разрешения для BLE-датчика и GPS-записи (уведомления запрашиваются отдельно). */
fun corePermissions(): Array<String> = buildList {
    if (Build.VERSION.SDK_INT >= 31) {
        add(Manifest.permission.BLUETOOTH_SCAN)
        add(Manifest.permission.BLUETOOTH_CONNECT)
    }
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
}.toTypedArray()
