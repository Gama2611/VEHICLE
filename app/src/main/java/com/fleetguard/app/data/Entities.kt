package com.fleetguard.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "assets")
data class AssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val brand: String,
    val model: String,
    val year: Int?,
    val plate: String,
    val vin: String,
    val mileageKm: Double,
    val serviceIntervalKm: Double,
    val lastServiceKm: Double,
    val plcUrl: String,
    val plcToken: String,
    val createdAt: Long
)

@Entity(
    tableName = "maintenance",
    foreignKeys = [ForeignKey(
        entity = AssetEntity::class,
        parentColumns = ["id"],
        childColumns = ["assetId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("assetId")]
)
data class MaintenanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val assetId: Long,
    val title: String,
    val description: String,
    val part: String,
    val costUsd: Double,
    val severity: String,
    val resolved: Boolean,
    val preventive: Boolean,
    val mileageKm: Double,
    val createdAt: Long
)

@Entity(
    tableName = "fuel_logs",
    foreignKeys = [ForeignKey(
        entity = AssetEntity::class,
        parentColumns = ["id"],
        childColumns = ["assetId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("assetId")]
)
data class FuelLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val assetId: Long,
    val liters: Double,
    val pricePerLiter: Double,
    val mileageKm: Double,
    val station: String,
    val createdAt: Long
)

@Entity(
    tableName = "diagnostics",
    foreignKeys = [ForeignKey(
        entity = AssetEntity::class,
        parentColumns = ["id"],
        childColumns = ["assetId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("assetId")]
)
data class DiagnosticEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val assetId: Long,
    val source: String,
    val dtcCodes: String,
    val readings: String,
    val aiSummary: String,
    val createdAt: Long
)
