package com.waktu.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy

@Dao
interface AlarmDeliveryDao {
    /**
     * Returns the inserted row id, or -1 when the occurrence was already claimed.
     * The primary key and IGNORE conflict strategy make this an atomic single claim.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: AlarmDeliveryEntity): Long
}
