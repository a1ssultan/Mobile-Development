package kz.example.splitbill.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * DTO (Data Transfer Object): mirrors the JSON returned by GET https://open.er-api.com/v6/latest/KZT
 *
 * {
 *   "result": "success",
 *   "base_code": "KZT",
 *   "time_last_update_unix": 1796083351,
 *   "time_next_update_unix": 1796171021,
 *   "rates": { "KZT": 1, "USD": 0.002188, "EUR": 0.002012, ... }
 * }
 *
 * "rates" means "1 KZT = x units of that currency". Fields we do not need are skipped
 * (the Json parser is configured with ignoreUnknownKeys = true).
 * On failure the API returns { "result": "error", "error-type": "unsupported-code" }.
 */
@Serializable
data class ExchangeRatesResponse(
    val result: String,
    @SerialName("base_code") val baseCode: String? = null,
    @SerialName("time_last_update_unix") val lastUpdateUnix: Long? = null,
    @SerialName("time_next_update_unix") val nextUpdateUnix: Long? = null,
    val rates: Map<String, Double> = emptyMap(),
    @SerialName("error-type") val errorType: String? = null
)
