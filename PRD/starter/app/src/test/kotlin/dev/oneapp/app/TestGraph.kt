package dev.oneapp.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.oneapp.core.AppClock
import dev.oneapp.core.FakeNet
import dev.oneapp.core.TestClock
import dev.oneapp.data.AppDatabase

/** A whole app for one test: database in memory, a clock the test moves, no internet but what the test lays ready. Close graph.db in @After. */
fun testGraph(clock: AppClock = TestClock(), net: FakeNet = FakeNet()): AppGraph =
    AppGraph(ApplicationProvider.getApplicationContext(), clock, Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build(), net.client())
