package io.github.itzaeksia.hygieia.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import io.github.itzaeksia.hygieia.engine.Answer
import io.github.itzaeksia.hygieia.engine.Fact
import io.github.itzaeksia.hygieia.medicine.Course
import io.github.itzaeksia.hygieia.medicine.DoseTime
import io.github.itzaeksia.hygieia.medicine.Medicine
import io.github.itzaeksia.hygieia.medicine.Part
import io.github.itzaeksia.hygieia.medicine.Profile
import io.github.itzaeksia.hygieia.medicine.Record
import io.github.itzaeksia.hygieia.medicine.Said
import io.github.itzaeksia.hygieia.medicine.Step
import io.github.itzaeksia.hygieia.security.DatabaseKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.time.LocalDate

class Converters {
    @TypeConverter
    fun dateToDay(date: LocalDate?): Long? = date?.toEpochDay()

    @TypeConverter
    fun dayToDate(day: Long?): LocalDate? = day?.let(LocalDate::ofEpochDay)
}

@Dao
abstract class CourseDao {
    @Query("SELECT * FROM profiles ORDER BY id")
    abstract suspend fun profiles(): List<Profile>

    @Insert
    abstract suspend fun insert(profile: Profile): Long

    @Query("SELECT * FROM parts ORDER BY minute, id")
    abstract fun watchParts(): Flow<List<Part>>

    @Query("SELECT * FROM parts ORDER BY minute, id")
    abstract suspend fun parts(): List<Part>

    @Insert
    abstract suspend fun insert(part: Part): Long

    @Update
    abstract suspend fun update(part: Part)

    @Transaction
    @Query("SELECT * FROM medicines ORDER BY name COLLATE NOCASE, id")
    abstract fun watchAll(): Flow<List<Course>>

    @Transaction
    @Query("SELECT * FROM medicines ORDER BY name COLLATE NOCASE, id")
    abstract suspend fun all(): List<Course>

    @Insert
    abstract suspend fun insert(medicine: Medicine)

    @Update
    abstract suspend fun update(medicine: Medicine): Int

    @Query("DELETE FROM medicines WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Insert
    abstract suspend fun insert(time: DoseTime)

    @Update
    abstract suspend fun update(time: DoseTime): Int

    @Query("DELETE FROM times WHERE medicineId = :medicine AND id NOT IN (:keep)")
    abstract suspend fun keepTimes(medicine: Long, keep: List<Long>)

    @Insert
    abstract suspend fun insert(step: Step)

    @Query("DELETE FROM steps WHERE medicineId = :medicine")
    abstract suspend fun clearSteps(medicine: Long)

    /** Updates in place. Replacing a row would delete its history with it. */
    @Transaction
    open suspend fun save(course: Course) {
        val id = course.medicine.id
        if (update(course.medicine) == 0) insert(course.medicine)
        keepTimes(id, course.times.map { it.id })
        course.times.forEach { if (update(it) == 0) insert(it) }
        clearSteps(id)
        course.steps.forEach { insert(it) }
    }

    /** The first time it's opened. */
    @Transaction
    open suspend fun begin() {
        if (profiles().isNotEmpty()) return
        val me = insert(Profile(name = "Me"))
        for ((name, hour) in listOf("Morning" to 8, "Lunchtime" to 13, "Evening" to 18, "Bedtime" to 22)) insert(Part(profileId = me, name = name, minute = hour * 60))
    }
}

@Dao
abstract class RecordDao {
    @Query("SELECT * FROM records WHERE day >= :from ORDER BY day DESC, COALESCE(due, taken, noted) DESC, id DESC")
    abstract fun watch(from: LocalDate): Flow<List<Record>>

    @Query("SELECT * FROM records WHERE day >= :from")
    abstract suspend fun since(from: LocalDate): List<Record>

    @Query("SELECT * FROM records WHERE timeId = :time AND day = :day")
    abstract suspend fun find(time: Long, day: LocalDate): Record?

    @Insert
    abstract suspend fun insert(record: Record): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertIfNew(record: Record): Long

    @Update
    abstract suspend fun update(record: Record)

    /** Only the note, so it can't undo an answer that's being written at the same time. */
    @Query("UPDATE records SET note = :note WHERE id = :id")
    abstract suspend fun note(id: Long, note: String)

    @Query("DELETE FROM records WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("DELETE FROM records WHERE said = 'UNCONFIRMED' AND noted > :limit")
    abstract suspend fun dropImpossible(limit: Long)

    @Query("SELECT * FROM times WHERE id = :id")
    abstract suspend fun time(id: Long): DoseTime?

    /** Writes down what the alarms found out. Safe to repeat, since a crash can make that happen. */
    @Transaction
    open suspend fun learn(facts: List<Fact>) {
        for (fact in facts) {
            val old = find(fact.time, fact.day)
            val answer = fact.answer
            if (answer == null) {
                if (old == null) {
                    val time = time(fact.time) ?: continue
                    insert(Record(medicineId = time.medicineId, timeId = time.id, day = fact.day, due = fact.at, amount = time.amount, said = Said.UNCONFIRMED, noted = fact.noted))
                } else if (old.said == Said.WAITING || old.said == Said.UNCONFIRMED) update(old.copy(said = Said.UNCONFIRMED, due = fact.at, noted = fact.noted))
                continue
            }
            val said = if (answer == Answer.TAKEN) Said.TAKEN else Said.SKIPPED
            val taken = fact.at.takeIf { answer == Answer.TAKEN }
            if (old != null) update(old.copy(said = said, taken = taken, noted = fact.noted))
            else {
                val time = time(fact.time) ?: continue
                insert(Record(medicineId = time.medicineId, timeId = time.id, day = fact.day, amount = time.amount, said = said, taken = taken, noted = fact.noted))
            }
        }
    }
}

@Database(entities = [Profile::class, Part::class, Medicine::class, DoseTime::class, Step::class, Record::class], version = 1)
@TypeConverters(Converters::class)
abstract class HygieiaDatabase : RoomDatabase() {
    abstract fun courses(): CourseDao
    abstract fun records(): RecordDao

    companion object {
        const val NAME = "hygieia.db"
    }
}

/**
 * Opens the encrypted database once, off the main thread. If it can't be read, such as when its key has
 * gone, the app says so instead of crashing or quietly starting again. The alarms don't depend on it.
 */
class DatabaseHolder(private val context: Context, private val keyStore: DatabaseKeyStore) {
    private var database: HygieiaDatabase? = null

    /** The open database, or null if it can't be decrypted. */
    suspend fun open(): HygieiaDatabase? = withContext(Dispatchers.IO) {
        synchronized(this@DatabaseHolder) { database ?: build().also { database = it } }?.also { it.courses().begin() }
    }

    private fun build(): HygieiaDatabase? {
        if (context.getDatabasePath(HygieiaDatabase.NAME).exists() && !keyStore.exists()) return null
        val passphrase = try {
            keyStore.getOrCreate()
        } catch (_: Exception) {
            return null
        }
        return try {
            System.loadLibrary("sqlcipher")
            Room.databaseBuilder(context, HygieiaDatabase::class.java, HygieiaDatabase.NAME)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                .build()
                .also { it.openHelper.writableDatabase }
        } catch (_: Exception) {
            null
        }
    }

    /** Deletes the data and its key for good, so a new, empty database can be made. */
    suspend fun wipe() = withContext(Dispatchers.IO) {
        synchronized(this@DatabaseHolder) {
            database?.close()
            database = null
            context.deleteDatabase(HygieiaDatabase.NAME)
            keyStore.destroy()
        }
    }
}
