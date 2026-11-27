package com.fleetguard.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    // ---- Activos ----
    @Query("SELECT * FROM assets ORDER BY createdAt DESC")
    fun assets(): Flow<List<AssetEntity>>

    @Query("SELECT * FROM assets WHERE id = :id")
    fun asset(id: Long): Flow<AssetEntity?>

    @Query("SELECT * FROM assets WHERE id = :id")
    suspend fun assetOnce(id: Long): AssetEntity?

    @Insert
    suspend fun insertAsset(a: AssetEntity): Long

    @Update
    suspend fun updateAsset(a: AssetEntity)

    @Query("DELETE FROM assets WHERE id = :id")
    suspend fun deleteAsset(id: Long)

    // ---- Mantenimiento ----
    @Query("SELECT * FROM maintenance WHERE assetId = :assetId ORDER BY createdAt DESC")
    fun maintenance(assetId: Long): Flow<List<MaintenanceEntity>>

    @Query("SELECT * FROM maintenance WHERE assetId = :assetId ORDER BY createdAt DESC LIMIT :limit")
    suspend fun recentMaintenance(assetId: Long, limit: Int): List<MaintenanceEntity>

    @Query("SELECT * FROM maintenance WHERE resolved = 0 ORDER BY createdAt DESC")
    fun openMaintenance(): Flow<List<MaintenanceEntity>>

    @Insert
    suspend fun insertMaintenance(m: MaintenanceEntity): Long

    @Query("UPDATE maintenance SET resolved = :resolved WHERE id = :id")
    suspend fun setResolved(id: Long, resolved: Boolean)

    @Query("DELETE FROM maintenance WHERE id = :id")
    suspend fun deleteMaintenance(id: Long)

    // ---- Combustible ----
    @Query("SELECT * FROM fuel_logs WHERE assetId = :assetId ORDER BY mileageKm DESC, createdAt DESC")
    fun fuelLogs(assetId: Long): Flow<List<FuelLogEntity>>

    @Query("SELECT * FROM fuel_logs")
    fun allFuel(): Flow<List<FuelLogEntity>>

    @Insert
    suspend fun insertFuel(f: FuelLogEntity): Long

    @Query("DELETE FROM fuel_logs WHERE id = :id")
    suspend fun deleteFuel(id: Long)

    // ---- Diagnósticos ----
    @Query("SELECT * FROM diagnostics WHERE assetId = :assetId ORDER BY createdAt DESC")
    fun diagnostics(assetId: Long): Flow<List<DiagnosticEntity>>

    @Query("SELECT * FROM diagnostics WHERE assetId = :assetId ORDER BY createdAt DESC LIMIT 1")
    suspend fun lastDiagnostic(assetId: Long): DiagnosticEntity?

    @Insert
    suspend fun insertDiagnostic(d: DiagnosticEntity): Long

    @Query("DELETE FROM diagnostics WHERE id = :id")
    suspend fun deleteDiagnostic(id: Long)
}
