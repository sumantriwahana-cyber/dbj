package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        CustomerEntity::class,
        MenuCategoryEntity::class,
        MenuItemEntity::class,
        MenuVariantEntity::class,
        OrderEntity::class,
        OrderItemEntity::class,
        PaymentEntity::class,
        ReminderEntity::class,
        AppSettingsEntity::class,
        StaffMemberEntity::class,
        SyncOutboxEntity::class,
        SyncStateEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class DapurBumbuJawaDatabase : RoomDatabase() {
    abstract fun customerDao(): CustomerDao
    abstract fun menuDao(): MenuDao
    abstract fun orderDao(): OrderDao
    abstract fun paymentDao(): PaymentDao
    abstract fun reminderDao(): ReminderDao
    abstract fun appSettingsDao(): AppSettingsDao
    abstract fun staffMemberDao(): StaffMemberDao
    abstract fun syncOutboxDao(): SyncOutboxDao
    abstract fun syncStateDao(): SyncStateDao

    companion object {
        @Volatile
        private var INSTANCE: DapurBumbuJawaDatabase? = null

        fun getInstance(context: Context): DapurBumbuJawaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(appContext: Context): DapurBumbuJawaDatabase {
            lateinit var db: DapurBumbuJawaDatabase
            db = Room.databaseBuilder(
                appContext,
                DapurBumbuJawaDatabase::class.java,
                "dapur_bumbu_jawa.db"
            )
                .fallbackToDestructiveMigration(true)
                .addCallback(object : Callback() {
                    override fun onCreate(sqliteDb: SupportSQLiteDatabase) {
                        super.onCreate(sqliteDb)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedInitialData(db)
                        }
                    }
                })
                .build()
            return db
        }

        suspend fun seedInitialData(db: DapurBumbuJawaDatabase) {
            val menuDao = db.menuDao()
            val settingsDao = db.appSettingsDao()
            val staffDao = db.staffMemberDao()

            if (settingsDao.getSettings() == null) {
                settingsDao.upsert(AppSettingsEntity())
            }

            if (staffDao.getByCloudId("staff_owner_default") == null) {
                staffDao.upsert(
                    StaffMemberEntity(
                        cloudId = "staff_owner_default",
                        fullName = "Owner Dapur Bumbu Jawa",
                        email = "sumantri.wahana@gmail.com",
                        role = UserRole.OWNER,
                        active = true,
                        syncStatus = SyncStatus.PENDING_CREATE
                    )
                )
            }

            val existingCats = menuDao.getAllCategories().associateBy { it.name }.toMutableMap()
            suspend fun ensureCategory(name: String, cloudId: String, sortOrder: Int): Long {
                existingCats[name]?.let { return it.categoryId }
                val insertedId = menuDao.insertCategory(
                    MenuCategoryEntity(cloudId = cloudId, name = name, sortOrder = sortOrder)
                )
                val finalId = if (insertedId > 0L) insertedId else menuDao.getAllCategories().first { it.name == name }.categoryId
                existingCats[name] = MenuCategoryEntity(categoryId = finalId, cloudId = cloudId, name = name, sortOrder = sortOrder)
                return finalId
            }

            val foodCatId = ensureCategory("Makanan", "cat_makanan", 1)
            val paketCatId = ensureCategory("Paket & Tumpeng", "cat_paket_tumpeng", 2)
            val hampersCatId = ensureCategory("Hampers & Hantaran", "cat_hampers_hantaran", 3)
            val drinkCatId = ensureCategory("Minuman", "cat_minuman", 4)

            suspend fun ensureMenu(
                cloudId: String,
                categoryId: Long,
                categoryName: String,
                name: String,
                description: String,
                priceRupiah: Long,
                photoKey: String,
                variants: List<Triple<String, String, Long>> = emptyList()
            ) {
                if (menuDao.getItemByCloudId(cloudId) != null) return
                val itemId = menuDao.insertMenuItem(
                    MenuItemEntity(
                        cloudId = cloudId,
                        categoryId = categoryId,
                        categoryName = categoryName,
                        name = name,
                        description = description,
                        priceRupiah = priceRupiah,
                        photoKey = photoKey,
                        available = true,
                        syncStatus = SyncStatus.PENDING_CREATE
                    )
                )
                if (variants.isNotEmpty()) {
                    menuDao.insertVariants(
                        variants.mapIndexed { idx, (vName, vSize, vDelta) ->
                            MenuVariantEntity(
                                cloudId = "${cloudId}_var_${idx + 1}",
                                menuItemId = itemId,
                                name = vName,
                                sizeLabel = vSize,
                                priceDeltaRupiah = vDelta
                            )
                        }
                    )
                }
            }

            ensureMenu(
                cloudId = "menu_ayam_bakar_utuh",
                categoryId = foodCatId,
                categoryName = "Makanan",
                name = "Ayam Bakar Utuh 1 Ekor",
                description = "Ayam bakar utuh dengan pilihan sambal khas Dapur Bumbu Jawa.",
                priceRupiah = 95_000L,
                photoKey = "img_ayam_bakar",
                variants = listOf(
                    Triple("Sambal Kecombrang", "1 Ekor", 0L),
                    Triple("Sambal Ijo", "1 Ekor", 0L),
                    Triple("Kombinasi Sambal Kecombrang & Sambal Ijo", "1 Ekor", 5_000L)
                )
            )
            ensureMenu(
                cloudId = "menu_ayam_bakar_potongan",
                categoryId = foodCatId,
                categoryName = "Makanan",
                name = "Ayam Bakar Potongan",
                description = "Potongan dada atau paha ayam bakar bumbu kecap manis karamel khas Jawa.",
                priceRupiah = 28_000L,
                photoKey = "img_ayam_bakar_potongan",
                variants = listOf(
                    Triple("Paha Bawah / Atas", "1 Potong", 0L),
                    Triple("Dada", "1 Potong", 2_000L)
                )
            )
            ensureMenu(
                cloudId = "menu_ayam_bakar_kampung",
                categoryId = foodCatId,
                categoryName = "Makanan",
                name = "Ayam Bakar Kampung",
                description = "Ayam kampung pilihan dibakar arang dengan bumbu rempah Jawa dan sambal bajak.",
                priceRupiah = 135_000L,
                photoKey = "img_ayam_bakar_kampung",
                variants = listOf(
                    Triple("1 Ekor Utuh", "Kampung", 0L),
                    Triple("Potong 4 Bagian", "Kampung", 0L)
                )
            )
            ensureMenu(
                cloudId = "menu_ayam_goreng_lunak",
                categoryId = foodCatId,
                categoryName = "Makanan",
                name = "Ayam Goreng Lunak",
                description = "Ayam goreng presto tulang lunak dengan taburan kremesan renyah dan sambal terasi.",
                priceRupiah = 30_000L,
                photoKey = "img_ayam_goreng_lunak",
                variants = listOf(
                    Triple("Kremes Original", "1 Potong", 0L),
                    Triple("Sambal Bajak", "1 Potong", 2_000L)
                )
            )
            ensureMenu(
                cloudId = "menu_paket_nasi_ayam_bakar",
                categoryId = paketCatId,
                categoryName = "Paket & Tumpeng",
                name = "Paket Nasi Ayam Bakar",
                description = "Nasi putih pulen, ayam bakar potong, tempe bacem/orek, lalapan segar, dan sambal.",
                priceRupiah = 35_000L,
                photoKey = "img_paket_nasi_ayam_bakar"
            )
            ensureMenu(
                cloudId = "menu_paket_nasi_ayam_terasi",
                categoryId = paketCatId,
                categoryName = "Paket & Tumpeng",
                name = "Paket Nasi Ayam Terasi",
                description = "Nasi putih hangat, ayam bakar/goreng sambal terasi khas, tahu goreng, dan kemangi.",
                priceRupiah = 36_000L,
                photoKey = "img_paket_nasi_ayam_terasi"
            )
            ensureMenu(
                cloudId = "menu_tumpeng_nasi_kuning",
                categoryId = paketCatId,
                categoryName = "Paket & Tumpeng",
                name = "Tumpeng Nasi Kuning",
                description = "Tumpeng nasi kuning gurih lengkap dengan ayam bakar, perkedel, urap, telur balado, dan kering tempe.",
                priceRupiah = 450_000L,
                photoKey = "img_tumpeng_nasi_kuning",
                variants = listOf(
                    Triple("Standar", "10 Porsi", 0L),
                    Triple("Besar", "20 Porsi", 350_000L)
                )
            )
            ensureMenu(
                cloudId = "menu_tumpeng_nasi_putih",
                categoryId = paketCatId,
                categoryName = "Paket & Tumpeng",
                name = "Tumpeng Nasi Putih",
                description = "Tumpeng nasi putih tradisional lengkap dengan ayam ingkung/bakar, sambal goreng, urap, dan rempeyek.",
                priceRupiah = 425_000L,
                photoKey = "img_tumpeng_nasi_putih",
                variants = listOf(
                    Triple("Standar", "10 Porsi", 0L),
                    Triple("Besar", "20 Porsi", 325_000L)
                )
            )
            ensureMenu(
                cloudId = "menu_hampers",
                categoryId = hampersCatId,
                categoryName = "Hampers & Hantaran",
                name = "Hampers Spesial Dapur Bumbu Jawa",
                description = "Besek bambu eksklusif pita maroon-gold berisi ayam bakar utuh, toples sambal terasi, sambal bajak, dan serundeng.",
                priceRupiah = 165_000L,
                photoKey = "img_hampers"
            )
            ensureMenu(
                cloudId = "menu_hantaran",
                categoryId = hampersCatId,
                categoryName = "Hampers & Hantaran",
                name = "Hantaran Kenduri Jawa",
                description = "Kotak hantaran kenduri lengkap berisi ayam ingkung utuh, nasi kuning, urap, sambal goreng, dan telur.",
                priceRupiah = 295_000L,
                photoKey = "img_hantaran"
            )
            ensureMenu(
                cloudId = "menu_sari_kedelai",
                categoryId = drinkCatId,
                categoryName = "Minuman",
                name = "Sari Kedelai",
                description = "Sari kedelai murni segar buatan Dapur Bumbu Jawa.",
                priceRupiah = 12_000L,
                photoKey = "img_sari_kedelai",
                variants = listOf(
                    Triple("Original", "250 ml", 0L),
                    Triple("Pandan", "500 ml", 10_000L),
                    Triple("Gula Aren", "1 Liter", 28_000L)
                )
            )
        }
    }
}
