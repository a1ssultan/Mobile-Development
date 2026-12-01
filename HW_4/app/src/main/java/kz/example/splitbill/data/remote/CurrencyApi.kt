package kz.example.splitbill.data.remote

import retrofit2.http.GET
import retrofit2.http.Path

/**
 * Retrofit service. Retrofit generates the implementation of this interface at runtime.
 * `suspend` lets us call it from a coroutine: the request runs on a background thread
 * and the coroutine resumes with the parsed response (or throws an exception).
 */
interface CurrencyApi {

    /** Example: getLatestRates("KZT") → GET https://open.er-api.com/v6/latest/KZT */
    @GET("v6/latest/{base}")
    suspend fun getLatestRates(@Path("base") base: String): ExchangeRatesResponse
}
