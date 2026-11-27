/*
 * Sun Day for Android
 * Copyright (C) 2026 Sun Day for Android contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.github.nulldistrict.sunday

import android.app.Application
import android.content.Context

class SunDayApp : Application() {
    val controller: SunDayController by lazy { SunDayController(this) }
}

val Context.controller: SunDayController
    get() = (applicationContext as SunDayApp).controller
