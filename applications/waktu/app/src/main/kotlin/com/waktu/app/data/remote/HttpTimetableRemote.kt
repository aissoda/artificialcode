package com.waktu.app.data.remote

import com.waktu.app.data.timetable.EsolatUrls
import com.waktu.app.data.timetable.TimetableException
import com.waktu.app.data.timetable.TimetableRemote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.POST
import retrofit2.http.Query
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate
import java.util.concurrent.TimeUnit

internal interface EsolatApi {
    @FormUrlEncoded
    @POST("index.php?r=esolatApi/takwimsolat&period=duration")
    suspend fun timetable(
        @Query("zone") zone: String,
        @Field("datestart") start: String,
        @Field("dateend") end: String,
    ): Response<ResponseBody>
}

class HttpTimetableRemote(
    baseUrl: String = EsolatUrls.ORIGIN,
    private val maxResponseBytes: Int = MAX_RESPONSE_BYTES,
) : TimetableRemote {
    private val client = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", EsolatUrls.USER_AGENT)
                .build()
            chain.proceed(request)
        }
        .build()

    private val api: EsolatApi = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .build()
        .create(EsolatApi::class.java)

    override suspend fun fetch(zone: String, start: LocalDate, end: LocalDate): String =
        withContext(Dispatchers.IO) {
            val response = api.timetable(zone, start.toString(), end.toString())
            if (!response.isSuccessful) {
                response.errorBody()?.close()
                throw TimetableException.Network("JAKIM memulangkan HTTP ${response.code()}.")
            }
            val body = response.body()
                ?: throw TimetableException.InvalidPayload("JAKIM memulangkan respons kosong.")
            val text = body.use { payload ->
                payload.byteStream().use { stream ->
                    readBoundedUtf8(stream, maxResponseBytes)
                }
            }
            if (text.isBlank()) {
                throw TimetableException.InvalidPayload("JAKIM memulangkan respons kosong.")
            }
            text
        }

    companion object {
        const val MAX_RESPONSE_BYTES = 1_048_576
        private const val CONNECT_TIMEOUT_SECONDS = 10L
        private const val READ_TIMEOUT_SECONDS = 30L
        private const val CALL_TIMEOUT_SECONDS = 45L
    }
}

/** Reads at most [maxBytes] UTF-8 bytes; oversized JAKIM responses are rejected. */
internal fun readBoundedUtf8(stream: InputStream, maxBytes: Int): String {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0
    while (true) {
        val read = stream.read(buffer)
        if (read == -1) break
        total += read
        if (total > maxBytes) {
            throw TimetableException.InvalidPayload("Respons JAKIM melebihi had saiz.")
        }
        output.write(buffer, 0, read)
    }
    return output.toString(Charsets.UTF_8.name())
}
