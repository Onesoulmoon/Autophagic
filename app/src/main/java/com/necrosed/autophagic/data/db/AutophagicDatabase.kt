package com.necrosed.autophagic.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.sqlcipher.database.SQLiteDatabase
import net.sqlcipher.database.SupportFactory
import com.necrosed.autophagic.data.db.dao.BiomassDao
import com.necrosed.autophagic.data.db.entity.*
import com.necrosed.autophagic.security.KeystoreManager

@Database(
    entities = [
        BiomassItemEntity::class,
        DuplicateGroupEntity::class,
        MetabolicCycleEntity::class,
        LedgerEntryEntity::class,
        ProjectClusterEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AutophagicDatabase : RoomDatabase() {
    abstract fun biomassDao(): BiomassDao

    companion object {
        private const val DB_NAME = "autophagic.db"
        @Volatile private var INSTANCE: AutophagicDatabase? = null

        fun getInstance(context: Context): AutophagicDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: build(context).also { INSTANCE = it }
            }

        private fun build(context: Context): AutophagicDatabase {
            val pass    = KeystoreManager.getOrCreatePassphrase(context)
            val factory = SupportFactory(SQLiteDatabase.getBytes(pass), null, false)
            KeystoreManager.wipe(pass)
            return Room.databaseBuilder(
                context.applicationContext, AutophagicDatabase::class.java, DB_NAME
            ).openHelperFactory(factory).fallbackToDestructiveMigration().build()
        }
    }
}
