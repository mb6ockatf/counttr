package dev.counttr.history

import androidx.room.Dao
import androidx.room.ColumnInfo
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sets")
internal data class SetRow(
    @PrimaryKey val sessionId: String,
    val mode: String,
    val lessonId: String,
    val rangeStart: Int?,
    val rangeEnd: Int?,
    val finished: Boolean = false,
    @ColumnInfo(defaultValue = "0") val durationSeconds: Int,
    @ColumnInfo(defaultValue = "0") val bonusSeconds: Int,
    @ColumnInfo(defaultValue = "0") val allTopics: Boolean,
)

@Entity(
    tableName = "attempts",
    foreignKeys = [ForeignKey(
        entity = SetRow::class, parentColumns = ["sessionId"], childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index(value = ["sessionId", "ordinal"], unique = true), Index("lessonId"), Index("ratingAfter")],
)
internal data class AttemptRow(
    @PrimaryKey(autoGenerate = true) val sequence: Long = 0,
    val sessionId: String,
    val ordinal: Int,
    val lessonId: String,
    val prompt: String,
    val expected: String,
    val input: String,
    val correct: Boolean,
    val elapsedMs: Long,
    val relativeError: Double?,
    val ratingBefore: Int,
    val ratingAfter: Int,
    val createdAt: Long,
)

@Entity(tableName = "recall", primaryKeys = ["lessonId", "base"])
internal data class RecallRow(val lessonId: String, val base: Int, val fastStreak: Int)

internal data class LessonTotals(val lessonId: String, val attempts: Int, val correct: Int, val avgCorrectMs: Double?)
internal data class RatingTotals(val rating: Int?, val peak: Int?)

internal data class SetSummary(
    val mode: String,
    val lessonId: String,
    val rangeStart: Int?,
    val rangeEnd: Int?,
    val finished: Boolean,
    val durationSeconds: Int,
    val bonusSeconds: Int,
    val allTopics: Boolean,
    val attempts: Int,
    val correct: Int,
    val elapsedMs: Long,
    val avgCorrectMs: Double?,
    val avgRelativeError: Double?,
    val rating: Int,
    val ratingChange: Int,
    val endedAt: Long,
)

@Dao
internal interface HistoryDao {
    @Query("SELECT * FROM sets WHERE sessionId = :sessionId")
    suspend fun session(sessionId: String): SetRow?

    @Insert
    suspend fun insertSession(session: SetRow)

    @Query("UPDATE sets SET finished = 1 WHERE sessionId = :sessionId")
    suspend fun finish(sessionId: String)

    @Query("SELECT * FROM attempts WHERE sessionId = :sessionId AND ordinal = :ordinal")
    suspend fun attempt(sessionId: String, ordinal: Int): AttemptRow?

    @Query("SELECT ratingAfter FROM attempts ORDER BY sequence DESC LIMIT 1")
    suspend fun currentRating(): Int?

    @Query("""
        SELECT elapsedMs FROM attempts WHERE lessonId = :lessonId AND correct = 1
        ORDER BY sequence DESC LIMIT 7
    """)
    suspend fun recentCorrectTimes(lessonId: String): List<Long>

    @Insert
    suspend fun insertAttempt(attempt: AttemptRow)

    @Query("SELECT * FROM recall WHERE lessonId = :lessonId AND base = :base")
    suspend fun recall(lessonId: String, base: Int): RecallRow?

    @Upsert
    suspend fun saveRecall(row: RecallRow)

    @Query("SELECT * FROM recall WHERE lessonId = :lessonId")
    fun lessonRecall(lessonId: String): Flow<List<RecallRow>>

    @Query("SELECT * FROM recall")
    fun recallHistory(): Flow<List<RecallRow>>

    @Query("""
        SELECT lessonId, COUNT(*) AS attempts, SUM(correct) AS correct,
               AVG(CASE WHEN correct THEN elapsedMs END) AS avgCorrectMs
        FROM attempts GROUP BY lessonId
    """)
    fun lessonTotals(): Flow<List<LessonTotals>>

    @Query("""
        SELECT (SELECT ratingAfter FROM attempts ORDER BY sequence DESC LIMIT 1) AS rating,
               MAX(ratingAfter) AS peak FROM attempts
    """)
    fun ratingTotals(): Flow<RatingTotals>

    @Query("""
        SELECT sets.mode, sets.lessonId, sets.rangeStart, sets.rangeEnd, sets.finished,
               sets.durationSeconds, sets.bonusSeconds, sets.allTopics,
               summary.attempts, summary.correct, summary.elapsedMs,
               summary.avgCorrectMs, summary.avgRelativeError, latestAttempt.ratingAfter AS rating, summary.ratingChange,
               latestAttempt.createdAt AS endedAt
        FROM sets JOIN (
            SELECT sessionId, MAX(sequence) AS lastSequence,
                   COUNT(*) AS attempts, SUM(correct) AS correct, SUM(elapsedMs) AS elapsedMs,
                   AVG(CASE WHEN correct THEN elapsedMs END) AS avgCorrectMs,
                   AVG(relativeError) AS avgRelativeError,
                   SUM(ratingAfter - ratingBefore) AS ratingChange
            FROM attempts GROUP BY sessionId
        ) AS summary ON sets.sessionId = summary.sessionId
        JOIN attempts AS latestAttempt ON latestAttempt.sequence = summary.lastSequence
        ORDER BY latestAttempt.sequence
    """)
    fun summaries(): Flow<List<SetSummary>>
}

internal val migration1To2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE sets ADD COLUMN durationSeconds INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE sets ADD COLUMN bonusSeconds INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE sets ADD COLUMN allTopics INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE sets SET durationSeconds = 60 WHERE mode = 'sprint'")
        db.execSQL("UPDATE sets SET durationSeconds = 180 WHERE mode = 'benchmark'")
        db.execSQL("UPDATE sets SET allTopics = 1 WHERE mode IN ('mixed', 'benchmark')")
    }
}

@Database(entities = [SetRow::class, AttemptRow::class, RecallRow::class], version = 2, exportSchema = true)
internal abstract class HistoryDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
}
