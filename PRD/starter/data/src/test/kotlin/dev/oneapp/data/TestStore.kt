package dev.oneapp.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.AppClock

/** An empty database in memory. Close it in @After. */
fun memoryDb(): AppDatabase = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
fun memoryStore(clock: AppClock): Store = Store(memoryDb(), clock)
