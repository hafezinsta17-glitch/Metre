package com.example.data.repository

import com.example.data.local.MaterialPriceDao
import com.example.data.local.MaterialPriceEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class MaterialPriceRepository(private val dao: MaterialPriceDao) {
    val priceMapFlow: Flow<Map<String, Long>> = dao.getAllPrices().map { list ->
        list.associate { it.materialKey to it.unitPriceRial }
    }

    suspend fun setPrice(materialKey: String, unitPriceRial: Long) {
        dao.upsertPrice(
            MaterialPriceEntity(
                materialKey = materialKey,
                unitPriceRial = unitPriceRial.coerceAtLeast(0L),
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun setPrices(prices: Map<String, Long>) {
        val now = System.currentTimeMillis()
        dao.upsertAll(
            prices.map { (key, value) ->
                MaterialPriceEntity(
                    materialKey = key,
                    unitPriceRial = value.coerceAtLeast(0L),
                    updatedAt = now,
                )
            }
        )
    }

    suspend fun clearAll() {
        dao.clearAll()
    }
}
