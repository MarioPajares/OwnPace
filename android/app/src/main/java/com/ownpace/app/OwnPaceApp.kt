package com.ownpace.app

import android.app.Application
import com.ownpace.app.data.AppDatabase
import com.ownpace.app.data.Repository

class OwnPaceApp : Application() {
    val repository by lazy { Repository(AppDatabase.create(this).dao()) }
}
