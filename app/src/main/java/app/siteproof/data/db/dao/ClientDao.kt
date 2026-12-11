package app.siteproof.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import app.siteproof.data.db.entity.ClientEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ClientDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(client: ClientEntity)

    @Update
    suspend fun update(client: ClientEntity): Int

    @Query("SELECT * FROM client WHERE id = :id")
    suspend fun getById(id: String): ClientEntity?

    @Query("SELECT * FROM client WHERE id = :id")
    fun observeById(id: String): Flow<ClientEntity?>

    @Query(
        "UPDATE client SET name = :name, phone = :phone, email = :email, address = :address, notes = :notes, " +
            "updated_at = :updatedAt WHERE id = :id AND deleted_at IS NULL",
    )
    suspend fun updateDetails(
        id: String,
        name: String,
        phone: String?,
        email: String?,
        address: String?,
        notes: String?,
        updatedAt: Long,
    ): Int

    @Query("SELECT * FROM client WHERE deleted_at IS NULL ORDER BY name COLLATE NOCASE")
    fun observeLive(): Flow<List<ClientEntity>>

    @Query("UPDATE client SET deleted_at = :deletedAt, updated_at = :deletedAt WHERE id = :id")
    suspend fun softDelete(id: String, deletedAt: Long): Int

    @Query("UPDATE client SET deleted_at = NULL, updated_at = :restoredAt WHERE id = :id")
    suspend fun restore(id: String, restoredAt: Long): Int

    /** Permanent removal; jobs keep existing with client_id set to null. */
    @Query("DELETE FROM client WHERE id = :id")
    suspend fun deletePermanently(id: String): Int
}
