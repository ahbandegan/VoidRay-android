package ir.amirhesambandegan.voidray.data.local.database

import androidx.room3.ColumnTypeConverters
import androidx.room3.Database
import androidx.room3.RoomDatabase
import ir.amirhesambandegan.voidray.data.local.database.dao.ServerProfileDao
import ir.amirhesambandegan.voidray.data.local.database.dao.SubscriptionDao
import ir.amirhesambandegan.voidray.data.local.database.dao.TrafficRecordDao
import ir.amirhesambandegan.voidray.data.local.database.entity.ServerProfileEntity
import ir.amirhesambandegan.voidray.data.local.database.entity.SubscriptionEntity
import ir.amirhesambandegan.voidray.data.local.database.entity.TrafficRecordEntity

@Database(
    entities = [
        ServerProfileEntity::class,
        SubscriptionEntity::class,
        TrafficRecordEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@ColumnTypeConverters(VoidRayTypeConverters::class)
abstract class VoidRayDatabase : RoomDatabase() {
    abstract fun serverProfileDao(): ServerProfileDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun trafficRecordDao(): TrafficRecordDao
}
