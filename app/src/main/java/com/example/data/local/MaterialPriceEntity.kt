package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "material_prices")
data class MaterialPriceEntity(
    @PrimaryKey val materialKey: String,
    val unitPriceRial: Long,
    val updatedAt: Long = System.currentTimeMillis(),
)
