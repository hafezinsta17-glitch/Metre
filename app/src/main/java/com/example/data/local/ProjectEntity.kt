package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val sourceFileName: String,
    val floors: Int,
    val columnCount: Int,
    val totalRebarKg: Double,
    val totalConcreteM3: Double,
    val totalFormworkM2: Double,
    val paramsJson: String,
    val updatedAt: Long = System.currentTimeMillis(),
)
