package app.nudge.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderRepositoryTest {
    private lateinit var database: ReminderDatabase
    private lateinit var repository: ReminderRepository

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, ReminderDatabase::class.java).build()
        repository = ReminderRepository(database.reminderDao(), context)
    }

    @After fun tearDown() { database.close() }

    @Test fun addTrimsWhitespaceAndRejectsAnActiveDuplicate() = runBlocking {
        assertTrue(repository.add("  Take   phone home  "))
        assertFalse(repository.add("take phone home"))
        assertEquals("Take phone home", repository.active.first().single().text)
    }

    @Test fun completionHidesItemAndUndoRestoresIt() = runBlocking {
        repository.add("Bring the documents")
        val reminder = repository.active.first().single()
        repository.complete(reminder.id)
        assertTrue(repository.active.first().isEmpty())
        assertEquals(reminder.id, repository.completed.first().single().id)
        repository.undo(reminder.id)
        assertEquals(reminder.id, repository.active.first().single().id)
        assertTrue(repository.completed.first().isEmpty())
    }

    @Test fun editAndDeleteUpdateTheActiveList() = runBlocking {
        repository.add("Pick up charger")
        val reminder = repository.active.first().single()
        assertTrue(repository.edit(reminder, "Collect charger from Sam"))
        assertEquals("Collect charger from Sam", repository.active.first().single().text)
        repository.delete(reminder.id)
        assertTrue(repository.active.first().isEmpty())
    }
}
