package com.example.core.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SipAccountDao {
    @Query("SELECT * FROM sip_accounts ORDER BY priority ASC, id ASC")
    fun observeAll(): Flow<List<SipAccountEntity>>

    @Query("SELECT * FROM sip_accounts ORDER BY priority ASC, id ASC")
    suspend fun getAll(): List<SipAccountEntity>

    @Query("SELECT * FROM sip_accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SipAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(account: SipAccountEntity): Long

    @Update
    suspend fun update(account: SipAccountEntity)

    @Delete
    suspend fun delete(account: SipAccountEntity)

    @Query("DELETE FROM sip_accounts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE sip_accounts SET isDefault = CASE WHEN id = :id THEN 1 ELSE 0 END")
    suspend fun setDefaultAccount(id: Long)

    @Query("""
        UPDATE sip_accounts
        SET lastRegStatus = :status,
            lastRegError = :error,
            lastRegSuccessAt = COALESCE(:successAt, lastRegSuccessAt),
            lastRegLatencyMs = COALESCE(:latencyMs, lastRegLatencyMs)
        WHERE id = :id
    """)
    suspend fun updateRegistrationStatus(
        id: Long,
        status: String,
        error: String?,
        successAt: Long?,
        latencyMs: Long?
    )

    @Query("""
        UPDATE sip_accounts
        SET lastBalanceAmount = :amount,
            lastBalanceCurrency = :currency,
            lastBalanceRemainingCredit = :credit,
            lastBalanceUpdatedAt = :updatedAt,
            lastBalanceError = :error
        WHERE id = :id
    """)
    suspend fun updateBalance(
        id: Long,
        amount: Double?,
        currency: String?,
        credit: String?,
        updatedAt: Long,
        error: String?
    )
}

@Dao
interface CallRecordDao {
    @Query("SELECT * FROM call_records ORDER BY timestamp DESC LIMIT 500")
    fun observeAll(): Flow<List<CallRecordEntity>>

    @Query("SELECT * FROM call_records WHERE origin = 'APP_OWNED' ORDER BY timestamp DESC")
    suspend fun getAppOwnedRecords(): List<CallRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: CallRecordEntity): Long

    @Query("DELETE FROM call_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM call_records WHERE origin = 'APP_OWNED'")
    suspend fun clearAppOwned()

    @Query("SELECT COALESCE(SUM(durationSec), 0) FROM call_records WHERE sipAccountId = :accountId")
    fun observeTotalDurationForAccount(accountId: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(durationSec), 0) FROM call_records WHERE sipAccountId = :accountId AND direction = 'INCOMING'")
    fun observeIncomingDurationForAccount(accountId: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(durationSec), 0) FROM call_records WHERE sipAccountId = :accountId AND direction = 'OUTGOING'")
    fun observeOutgoingDurationForAccount(accountId: Long): Flow<Long>

    @Query("SELECT COUNT(*) FROM call_records WHERE direction = 'MISSED'")
    fun observeMissedCount(): Flow<Int>
}

@Dao
interface ContactPreferenceDao {
    @Query("SELECT * FROM contact_preferences")
    fun observeAll(): Flow<List<ContactPreferenceEntity>>

    @Query("SELECT * FROM contact_preferences WHERE lookupKey = :key LIMIT 1")
    suspend fun getByLookupKey(key: String): ContactPreferenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pref: ContactPreferenceEntity)

    @Query("DELETE FROM contact_preferences WHERE lookupKey = :key")
    suspend fun deleteByLookupKey(key: String)
}

@Dao
interface BlockedNumberDao {
    @Query("SELECT * FROM blocked_numbers ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BlockedNumberEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM blocked_numbers WHERE normalizedNumber = :normalized)")
    suspend fun isBlocked(normalized: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: BlockedNumberEntity)

    @Query("DELETE FROM blocked_numbers WHERE normalizedNumber = :normalized")
    suspend fun delete(normalized: String)
}

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<RecordingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(recording: RecordingEntity): Long

    @Query("UPDATE recordings SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteById(id: Long)
}
