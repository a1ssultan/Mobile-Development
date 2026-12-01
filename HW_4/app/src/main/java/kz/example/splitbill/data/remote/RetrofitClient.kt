package kz.example.splitbill.data.remote

import kotlinx.serialization.json.Json
import okhttp3.MediaType
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * One Retrofit instance for the whole app (creating it is expensive, so it is built once, lazily).
 * The free ExchangeRate-API endpoint needs no API key and no registration.
 */
object RetrofitClient {
    private const val BASE_URL = "https://open.er-api.com/"

    /** The API sends many fields we do not use; ignore them instead of failing. */
    private val json = Json { ignoreUnknownKeys = true }

    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(json.asConverterFactory(MediaType.get("application/json")))
            .build()
    }

    val currencyApi: CurrencyApi by lazy { retrofit.create(CurrencyApi::class.java) }
}
