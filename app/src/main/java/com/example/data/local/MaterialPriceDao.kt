package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MaterialPriceDao {
    @Query("SELECT * FROM material_prices")
    fun getAllPrices(): Flow<List<MaterialPriceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPrice(price: MaterialPriceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(prices: List<MaterialPriceEntity>)

    @Query("DELETE FROM material_prices")
    suspend fun clearAll()
}
