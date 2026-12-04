package com.pocketbox.core.data.db

import app.cash.sqldelight.db.SqlDriver
import com.pocketbox.core.data.platform.Platform

fun openDatabase(platform: Platform, name: String = "pocketbox.db"): PocketBoxDatabase {
    val driver: SqlDriver = platform.driver(name)
    return PocketBoxDatabase(driver)
}
