package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Purchase::class, Sale::class, Customer::class, PromoVariant::class, PromoImage::class],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun purchaseDao(): PurchaseDao
    abstract fun saleDao(): SaleDao
    abstract fun customerDao(): CustomerDao
    abstract fun promoVariantDao(): PromoVariantDao
    abstract fun promoImageDao(): PromoImageDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // Create customers table
                database.execSQL("CREATE TABLE IF NOT EXISTS `customers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT, `address` TEXT, `notes` TEXT)")
                
                // Add columns to purchases
                database.execSQL("ALTER TABLE `purchases` ADD COLUMN `trackingNumber` TEXT")
                database.execSQL("ALTER TABLE `purchases` ADD COLUMN `shippingAgency` TEXT")
                
                // Add columns to sales
                database.execSQL("ALTER TABLE `sales` ADD COLUMN `customerId` INTEGER")
                database.execSQL("ALTER TABLE `sales` ADD COLUMN `totalAmountUsd` REAL NOT NULL DEFAULT 0.0")
                database.execSQL("ALTER TABLE `sales` ADD COLUMN `amountPaidUsd` REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `purchases` ADD COLUMN `marketingCopy` TEXT")
            }
        }

        // Adds multi-promotion support (variants with their own copy and images).
        // Non destructive: existing purchases are kept and any previous marketingCopy
        // is migrated into a first promotion so no data is lost.
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `promo_variants` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`purchaseId` INTEGER NOT NULL, " +
                        "`label` TEXT, " +
                        "`copy` TEXT, " +
                        "`sortOrder` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`purchaseId`) REFERENCES `purchases`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_promo_variants_purchaseId` " +
                        "ON `promo_variants` (`purchaseId`)"
                )
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `promo_images` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`variantId` INTEGER NOT NULL, " +
                        "`photoBase64` TEXT NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`variantId`) REFERENCES `promo_variants`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_promo_images_variantId` " +
                        "ON `promo_images` (`variantId`)"
                )
                database.execSQL(
                    "INSERT INTO `promo_variants` (`purchaseId`, `label`, `copy`, `sortOrder`) " +
                        "SELECT `id`, 'Promoción', `marketingCopy`, 0 FROM `purchases` " +
                        "WHERE `marketingCopy` IS NOT NULL AND TRIM(`marketingCopy`) <> ''"
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "importmanager_database"
                )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
