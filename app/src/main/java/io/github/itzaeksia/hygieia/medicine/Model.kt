package io.github.itzaeksia.hygieia.medicine

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import io.github.itzaeksia.hygieia.engine.Loudness
import java.time.LocalDate

/** Whose medicines these are. There's one for now, but everything belongs to somebody from the start. */
@Entity(tableName = "profiles")
data class Profile(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

/** A part of the day with a name and a time, such as Morning at 08:00. Changing it moves everything in it. */
@Entity(tableName = "parts", foreignKeys = [ForeignKey(Profile::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)], indices = [Index("profileId")])
data class Part(@PrimaryKey(autoGenerate = true) val id: Long = 0, val profileId: Long, val name: String, /** Minutes after midnight. */ val minute: Int)

enum class Kind(val label: String) {
    DAILY("Every day"),
    DAYS("Chosen days"),
    EVERY("Every few days"),
    CYCLE("On and off"),
    AFTER("After another"),
    NEEDED("When needed"),
}

enum class Status { ACTIVE, PAUSED, STOPPED }

enum class PillShape(val label: String) { ROUND("Round"), OVAL("Oval"), LONG("Long"), SQUARE("Square"), DIAMOND("Diamond") }

/** Colours pills really come in. [colour] is the same in every theme, so it matches the pill. */
enum class PillColour(val label: String, val colour: Long) {
    WHITE("White", 0xFFF7F5F0), YELLOW("Yellow", 0xFFF5D547), ORANGE("Orange", 0xFFF08A35), PINK("Pink", 0xFFF49AB8), RED("Red", 0xFFD5414B),
    PURPLE("Purple", 0xFF9B6BD9), BLUE("Blue", 0xFF4F8DE0), GREEN("Green", 0xFF57AE6B), BROWN("Brown", 0xFF9A6A46), GREY("Grey", 0xFF9AA1AB), BLACK("Black", 0xFF3A3A42),
}

/** [id] is random, not counted up, so on its own it says nothing. */
@Entity(tableName = "medicines", foreignKeys = [ForeignKey(Profile::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)], indices = [Index("profileId")])
data class Medicine(
    @PrimaryKey val id: Long,
    val profileId: Long,
    val name: String,
    /** As printed on the box, such as "500 mg". Only ever shown, never used in sums. */
    val strength: String = "",
    val form: Form = Form.TABLET,
    val unit: Measure = Measure.TABLET,
    val shape: PillShape = PillShape.ROUND,
    val colour: PillColour = PillColour.WHITE,
    /** The other half, for two-colour capsules. */
    val second: PillColour? = null,
    val notes: String = "",
    val loudness: Loudness = Loudness.LOUD,
    val sound: Int = 0,
    /** Whether quiet hours may move it. */
    val movable: Boolean = false,
    val kind: Kind = Kind.DAILY,
    /** For chosen days: Monday is 1, Tuesday 2, Wednesday 4, and so on. */
    val days: Int = 127,
    /** For every few days. */
    val every: Int = 2,
    /** For on and off. */
    val daysOn: Int = 21,
    val daysOff: Int = 7,
    val start: LocalDate,
    /** The last day, if there is one. */
    val end: LocalDate? = null,
    /** How much is usual when it's only taken when needed. */
    val usual: Long = Amount.ONE,
    val status: Status = Status.ACTIVE,
)

/**
 * One time of day that a dose is due. It keeps its [id] when it's edited, so moving a dose that's already
 * been taken today can't make it due again.
 */
@Entity(tableName = "times", foreignKeys = [ForeignKey(Medicine::class, ["id"], ["medicineId"], onDelete = ForeignKey.CASCADE)], indices = [Index("medicineId")])
data class DoseTime(
    @PrimaryKey val id: Long,
    val medicineId: Long,
    /** Which [Step] of a changing dose it belongs to. */
    val step: Int = 0,
    val minute: Int = 8 * 60,
    /** If set, the time comes from this [Part], not [minute]. */
    val partId: Long? = null,
    /** If set, it's due [gap] minutes after this other dose is taken. */
    val after: Long? = null,
    val gap: Int = 30,
    val amount: Long = Amount.ONE,
    /** When it was added. Doses from before then were never missed. */
    val since: Long = 0,
)

/** One stretch of a dose that changes, such as "2 tablets for 5 days". The last may have no length. */
@Entity(tableName = "steps", primaryKeys = ["medicineId", "place"], foreignKeys = [ForeignKey(Medicine::class, ["id"], ["medicineId"], onDelete = ForeignKey.CASCADE)])
data class Step(val medicineId: Long, val place: Int, /** Zero means it carries on. */ val days: Int)

/** [WAITING] means the dose it's timed from was skipped or never confirmed. */
enum class Said { TAKEN, SKIPPED, UNCONFIRMED, WAITING }

/** What happened with one dose. [timeId] is null for one that wasn't on the schedule. */
@Entity(
    tableName = "records",
    foreignKeys = [ForeignKey(Medicine::class, ["id"], ["medicineId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("medicineId"), Index("timeId", "day", unique = true), Index("day")],
)
data class Record(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicineId: Long,
    val timeId: Long? = null,
    val day: LocalDate,
    /** When it was due. */
    val due: Long? = null,
    val amount: Long,
    val said: Said,
    val taken: Long? = null,
    /** When this was written down, which can be much later. */
    val noted: Long,
    val note: String = "",
)

/** A medicine with its times and steps. */
data class Course(
    @Embedded val medicine: Medicine,
    @Relation(parentColumn = "id", entityColumn = "medicineId") val times: List<DoseTime>,
    @Relation(parentColumn = "id", entityColumn = "medicineId") val steps: List<Step>,
) {
    val id get() = medicine.id
}
