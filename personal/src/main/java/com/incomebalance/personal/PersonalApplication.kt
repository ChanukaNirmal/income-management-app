package com.incomebalance.personal

import android.app.Application
import com.incomebalance.personal.data.PersonalRepository

class PersonalApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        PersonalRepository.get(this)
    }
}
