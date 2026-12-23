package com.ydskelime.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        WordEntity::class, AppStateEntity::class, QuizResultEntity::class,
        UserStudyEntity::class, UserStudyWordEntity::class,
        YdsExamEntity::class, YdsExamQuestionEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun words(): WordDao
    abstract fun state(): StateDao
    abstract fun results(): ResultDao
    abstract fun userStudies(): UserStudyDao
    abstract fun ydsExams(): YdsExamDao

    companion object {
        const val NAME = "yds_kelime.db"

        /** Yalnızca sütun ve tablo ekler; kullanıcının ilerlemesine dokunmaz. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `words` ADD COLUMN `exampleGlosses` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `words` ADD COLUMN `grammarNote` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `words` ADD COLUMN `isFavorite` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `words` ADD COLUMN `isStuck` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `words` ADD COLUMN `isUser` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `app_state` ADD COLUMN `contentVersion` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `app_state` ADD COLUMN `lastDailyReview` TEXT")
                db.execSQL("ALTER TABLE `app_state` ADD COLUMN `pendingUserWords` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `user_studies` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `user_study_words` (`studyId` INTEGER NOT NULL, " +
                        "`wordId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `done` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`studyId`, `wordId`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_user_study_words_wordId` ON `user_study_words` (`wordId`)"
                )
            }
        }

        /** Sıklık sırası sütununu ekler; değerleri [ContentSync] doldurur. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `words` ADD COLUMN `frequencyRank` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Sözcük türü sütununu ekler; değerleri [ContentSync] doldurur. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `words` ADD COLUMN `partOfSpeech` TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Edat/bağlaç kullanım durumu ve tercih gerekçesi sütunlarını ekler; değerleri [ContentSync] doldurur. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `words` ADD COLUMN `usageFunction` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `words` ADD COLUMN `usageReason` TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Geçmiş YDS deneme sınavı kayıtları ve soru arşivi tablolarını ekler; mevcut ilerlemeye dokunmaz. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `yds_exams` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`sizeName` TEXT NOT NULL, " +
                        "`totalQuestions` INTEGER NOT NULL, " +
                        "`correctCount` INTEGER NOT NULL, " +
                        "`wrongCount` INTEGER NOT NULL, " +
                        "`blankCount` INTEGER NOT NULL, " +
                        "`scorePercent` INTEGER NOT NULL, " +
                        "`sourceExamId` INTEGER)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_yds_exams_createdAt` ON `yds_exams` (`createdAt`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `yds_exam_questions` (" +
                        "`examId` INTEGER NOT NULL, " +
                        "`position` INTEGER NOT NULL, " +
                        "`itemId` TEXT NOT NULL, " +
                        "`bankGroupId` TEXT NOT NULL, " +
                        "`section` TEXT NOT NULL, " +
                        "`prompt` TEXT NOT NULL, " +
                        "`optionsJson` TEXT NOT NULL, " +
                        "`correctIndex` INTEGER NOT NULL, " +
                        "`selectedIndex` INTEGER NOT NULL, " +
                        "`explanation` TEXT NOT NULL, " +
                        "`passageTitle` TEXT, " +
                        "`passageText` TEXT, " +
                        "`wordId` INTEGER, " +
                        "`askedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`examId`, `position`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_yds_exam_questions_examId` ON `yds_exam_questions` (`examId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_yds_exam_questions_bankGroupId` ON `yds_exam_questions` (`bankGroupId`)"
                )
            }
        }

        /** Eş anlamlılar sütununu ekler; mevcut kullanıcı ilerlemesine dokunmaz, değerleri [ContentSync] doldurur. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `words` ADD COLUMN `synonyms` TEXT NOT NULL DEFAULT ''")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .addMigrations(
                    MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7,
                )
                .build()
    }
}
