package com.incomebalance.personal

import android.app.Application
import com.incomebalance.personal.data.PersonalRepository

class PersonalApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // The books are rebuilt from the owner spreadsheet on first launch by MainActivity.
        PersonalRepository.get(this)
    }
}
