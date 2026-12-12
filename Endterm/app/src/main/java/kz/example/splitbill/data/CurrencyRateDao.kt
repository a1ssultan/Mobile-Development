package kz.example.splitbill.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CurrencyRateDao {
    @Query("SELECT * FROM currency_rates ORDER BY code") fun rates(): Flow<List<CurrencyRateEntity>>
    @Query("SELECT MIN(expiresAt) FROM currency_rates") suspend fun expiresAt(): Long?
    @Query("DELETE FROM currency_rates") suspend fun clear()
    @Insert suspend fun insertAll(rates: List<CurrencyRateEntity>)

    /** One transaction: observers see either the old set of rates or the new one, never an empty or mixed table. */
    @Transaction
    suspend fun replaceAll(rates: List<CurrencyRateEntity>) {
        clear()
        insertAll(rates)
    }
}
