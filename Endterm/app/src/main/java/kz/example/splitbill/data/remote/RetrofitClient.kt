package kz.example.splitbill.data.remote

import kotlinx.serialization.json.Json
import okhttp3.MediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * One Retrofit instance for the whole app (creating it is expensive, so it is built once, lazily).
 * The free ExchangeRate-API endpoint needs no API key and no registration.
 */
object RetrofitClient {
    private const val BASE_URL = "https://open.er-api.com/"

    /** The API sends many fields we do not use; ignore them instead of failing. */
    private val json = Json { ignoreUnknownKeys = true }

    /** Without a limit for the whole call a very slow network could keep the loading indicator on the screen for minutes. */
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(httpClient)
            .addConverterFactory(json.asConverterFactory(MediaType.get("application/json")))
            .build()
    }

    val currencyApi: CurrencyApi by lazy { retrofit.create(CurrencyApi::class.java) }
}
