package com.santra.skor.data.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import retrofit2.HttpException
import java.io.IOException

/** Kullanıcıya gösterilen hata türleri: ne olduğu ve ne yapılabileceği. */
enum class AppError(val title: String, val text: String) {
    OFFLINE("Bağlantı kurulamadı", "İnternet bağlantını kontrol et. Bağlantı gelince otomatik yenilenir."),
    NO_SERVER("Veri sunucusu bağlı değil", "Gerçek skorlar için sunucu adresini gir ya da uygulamayı demo verisiyle gez."),
    NOT_CONFIGURED("Bu sporun verisi açık değil", "Sunucuda bu spor için veri anahtarı tanımlı değil."),
    AUTH("Veri anahtarı kabul edilmedi", "Sunucudaki API anahtarını kontrol et."),
    PLAN("Veri planı yetersiz", "Sağlayıcıdaki plan bu sezonu veya tarihi kapsamıyor."),
    QUOTA("Günlük veri sınırı doldu", "Sağlayıcının istek sınırına ulaşıldı. Bir süre sonra yeniden dene."),
    NOT_FOUND("Kayıt bulunamadı", "Bu içerik kaldırılmış ya da henüz yayımlanmamış olabilir."),
    SERVER("Veri alınamadı", "Sunucu şu anda yanıt veremiyor. Biraz sonra yeniden dene.");

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun of(e: Throwable): AppError = when (e) {
            is NoServerException -> NO_SERVER
            is NotFoundException -> NOT_FOUND
            is HttpException -> when (code(e)) {
                "SPORT_NOT_CONFIGURED" -> NOT_CONFIGURED
                "UPSTREAM_AUTH" -> AUTH
                "UPSTREAM_PLAN" -> PLAN
                "UPSTREAM_QUOTA", "RATE_LIMIT" -> QUOTA
                "NOT_FOUND" -> NOT_FOUND
                else -> SERVER
            }
            is SerializationException -> SERVER
            is IOException -> OFFLINE
            else -> SERVER
        }

        private fun code(e: HttpException): String? = runCatching {
            json.decodeFromString(ErrorBody.serializer(), e.response()?.errorBody()?.string().orEmpty()).error?.code
        }.getOrNull()
    }
}

@Serializable
data class ErrorBody(val error: ErrorInfo? = null)

@Serializable
data class ErrorInfo(val code: String? = null, val message: String? = null)

class NoServerException : IOException("Sunucu adresi tanımlı değil")
class NotFoundException : IOException("Kayıt yok")

/** İstekleri, ayarlarda kayıtlı güncel sunucu adresine yönlendirir. */
class ServerInterceptor(private val currentUrl: () -> String?) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val base = currentUrl()?.toHttpUrlOrNull() ?: throw NoServerException()
        val request = chain.request()
        val url = request.url.newBuilder()
            .scheme(base.scheme)
            .host(base.host)
            .port(base.port)
            .encodedPath(base.encodedPath.trimEnd('/') + request.url.encodedPath)
            .build()
        return chain.proceed(request.newBuilder().url(url).build())
    }
}
