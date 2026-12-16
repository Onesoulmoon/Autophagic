package com.necrosed.autophagic.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import net.sqlcipher.database.SQLiteDatabase
import net.sqlcipher.database.SupportFactory
import com.necrosed.autophagic.data.db.dao.BiomassDao
import com.necrosed.autophagic.data.db.dao.FsDao
import com.necrosed.autophagic.data.db.entity.*
import com.necrosed.autophagic.security.KeystoreManager

@Database(
    entities = [
        BiomassItemEntity::class,
        DuplicateGroupEntity::class,
        MetabolicCycleEntity::class,
        LedgerEntryEntity::class,
        ProjectClusterEntity::class,
        ScanSessionEntity::class,
        FsNodeEntity::class,
        ScanIssueEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AutophagicDatabase : RoomDatabase() {
    abstract fun biomassDao(): BiomassDao
    abstract fun fsDao(): FsDao

    companion object {
        private const val DB_NAME = "autophagic.db"
        @Volatile private var INSTANCE: AutophagicDatabase? = null

        // v2 → v3: adds the storage-map tables. Existing history is preserved.
        // Statements mirror what Room generates for FsEntities.kt.
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""CREATE TABLE IF NOT EXISTS `scan_sessions` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `started_at` INTEGER NOT NULL, `finished_at` INTEGER,
                    `mode` TEXT NOT NULL, `access` TEXT NOT NULL, `root_path` TEXT NOT NULL,
                    `status` TEXT NOT NULL, `file_count` INTEGER NOT NULL, `dir_count` INTEGER NOT NULL,
                    `total_bytes` INTEGER NOT NULL, `error_count` INTEGER NOT NULL,
                    `volume_total` INTEGER NOT NULL, `volume_free` INTEGER NOT NULL,
                    `pinned` INTEGER NOT NULL)""")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scan_sessions_started_at` ON `scan_sessions` (`started_at`)")

                db.execSQL("""CREATE TABLE IF NOT EXISTS `fs_nodes` (
                    `scan_id` INTEGER NOT NULL, `node_id` INTEGER NOT NULL, `parent_id` INTEGER NOT NULL,
                    `name` TEXT NOT NULL, `path` TEXT NOT NULL, `is_dir` INTEGER NOT NULL,
                    `size_bytes` INTEGER NOT NULL, `file_count` INTEGER NOT NULL, `dir_count` INTEGER NOT NULL,
                    `modified` INTEGER NOT NULL, `ext` TEXT NOT NULL, `category` TEXT NOT NULL,
                    `mime` TEXT NOT NULL, `uri` TEXT, `flags` INTEGER NOT NULL,
                    PRIMARY KEY(`scan_id`, `node_id`))""")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fs_nodes_scan_id_parent_id_size_bytes` ON `fs_nodes` (`scan_id`, `parent_id`, `size_bytes`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fs_nodes_scan_id_size_bytes` ON `fs_nodes` (`scan_id`, `size_bytes`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fs_nodes_scan_id_path` ON `fs_nodes` (`scan_id`, `path`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fs_nodes_scan_id_category` ON `fs_nodes` (`scan_id`, `category`)")

                db.execSQL("""CREATE TABLE IF NOT EXISTS `scan_issues` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `scan_id` INTEGER NOT NULL, `path` TEXT NOT NULL, `reason` TEXT NOT NULL)""")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scan_issues_scan_id` ON `scan_issues` (`scan_id`)")
            }
        }

        fun getInstance(context: Context): AutophagicDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: build(context.applicationContext).also { INSTANCE = it }
            }

        private fun build(context: Context): AutophagicDatabase {
            val first = open(context)
            first.db?.let { return it }

            // The file could not be opened (key lost after a Keystore reset, or a schema
            // mismatch). Start a fresh database rather than crash-looping on launch.
            // Everything in it is derived data and is rebuilt by the next scan.
            com.necrosed.autophagic.CrashReporter.logNonFatal(context, "database open (1st try, recreating)", first.error!!)
            context.deleteDatabase(DB_NAME)
            KeystoreManager.reset(context)
            val second = open(context)
            return second.db ?: throw IllegalStateException(
                "AUTOPHAGIC: database could not be created: ${second.error?.javaClass?.simpleName}: ${second.error?.message}",
                second.error
            )
        }

        private class OpenResult(val db: AutophagicDatabase?, val error: Throwable?)

        private fun open(context: Context): OpenResult = try {
            SQLiteDatabase.loadLibs(context)
            val pass = KeystoreManager.getOrCreatePassphrase(context)
            val factory = SupportFactory(SQLiteDatabase.getBytes(pass))
            val db = Room.databaseBuilder(context, AutophagicDatabase::class.java, DB_NAME)
                .openHelperFactory(factory)
                .addMigrations(MIGRATION_2_3)
                // Only the pre-release v1 schema may be dropped. Never wipe history on upgrade.
                .fallbackToDestructiveMigrationFrom(1)
                .fallbackToDestructiveMigrationOnDowngrade()
                .build()
            db.openHelper.writableDatabase   // force open now so failures surface here
            OpenResult(db, null)
        } catch (t: Throwable) {
            OpenResult(null, t)
        }
    }
}
