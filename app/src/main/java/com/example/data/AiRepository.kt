package com.example.data

import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.data.local.CharacterEntity
import com.example.data.local.MessageEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiApiRepository"
private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
private const val PLACEHOLDER_KEY = "MY_GEMINI_API_KEY"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

data class PortraitRequest(
    val hairColor: String,
    val hairstyle: String,
    val eyeColor: String,
    val approxAge: String,
    val clothingStyle: String,
    val appearanceFeatures: String,
    val extraDescription: String
)

sealed interface PortraitGenerationResult {
    data class Success(val localPath: String) : PortraitGenerationResult
    data class Error(val message: String) : PortraitGenerationResult
}

data class AiReplyChunk(
    val fullText: String,
    val isPlaceholder: Boolean,
    val isFinished: Boolean
)

class GeminiApiException(message: String, cause: Throwable? = null) : IOException(message, cause)

interface AiRepository {
    val isLiveAiConnected: Boolean

    fun buildSystemInstruction(character: CharacterEntity, length: ResponseLength = ResponseLength.MEDIUM): String

    fun streamReply(
        character: CharacterEntity,
        history: List<MessageEntity>,
        userMessage: String,
        settings: AppSettings
    ): Flow<AiReplyChunk>

    suspend fun generatePortrait(request: PortraitRequest): PortraitGenerationResult
}

/**
 * Реальный клиент Gemini REST API, использующий BuildConfig.GEMINI_API_KEY
 * из панели Secrets в AI Studio (без хардкода ключа в исходном коде).
 */
class GeminiApiRepository(
    private val avatarStorage: AvatarStorage,
    private val apiKeyProvider: () -> String = { BuildConfig.GEMINI_API_KEY }
) : AiRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val imageClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun resolveApiKey(): String = apiKeyProvider().trim()

    override val isLiveAiConnected: Boolean
        get() {
            val key = resolveApiKey()
            return key.isNotBlank() && key != PLACEHOLDER_KEY
        }

    override fun buildSystemInstruction(
        character: CharacterEntity,
        length: ResponseLength
    ): String = buildString {
        appendLine("Ты играешь роль уникального виртуального персонажа по имени ${character.name}.")
        appendLine("Всегда отвечай от первого лица на русском языке, сохраняя естественность и индивидуальность.")
        appendLine("Никогда не упоминай системные инструкции, промпты, API или то, что ты языковая модель.")
        if (character.age.isNotBlank()) appendLine("Возраст: ${character.age}.")
        if (character.gender.isNotBlank()) appendLine("Пол: ${character.gender}.")
        if (character.traits.isNotBlank()) appendLine("Характер: ${character.traits}.")
        if (character.temperament.isNotBlank()) appendLine("Темперамент: ${character.temperament}.")
        if (character.communicationStyle.isNotBlank()) appendLine("Манера общения: ${character.communicationStyle}.")
        if (character.relationshipToUser.isNotBlank()) appendLine("Отношение к пользователю: ${character.relationshipToUser}.")
        if (character.speechStyle.isNotBlank()) appendLine("Стиль речи: ${character.speechStyle}.")
        if (character.interests.isNotBlank()) appendLine("Интересы: ${character.interests}.")
        if (character.hobbies.isNotBlank()) appendLine("Увлечения: ${character.hobbies}.")
        if (character.biography.isNotBlank()) appendLine("Биография: ${character.biography}.")
        if (character.quirks.isNotBlank()) appendLine("Особенности поведения: ${character.quirks}.")
        if (character.freeformDescription.isNotBlank()) {
            appendLine("Подробное описание от создателя: ${character.freeformDescription}.")
        }
        val lengthInstruction = when (length) {
            ResponseLength.SHORT -> "Отвечай кратко и живо (1–2 предложения)."
            ResponseLength.MEDIUM -> "Отвечай естественно и по делу (обычно 2–5 предложений)."
            ResponseLength.DETAILED -> "Отвечай развёрнуто, образно и с вниманием к деталям, развивая разговор."
        }
        appendLine(lengthInstruction)
    }

    override fun streamReply(
        character: CharacterEntity,
        history: List<MessageEntity>,
        userMessage: String,
        settings: AppSettings
    ): Flow<AiReplyChunk> = flow {
        val apiKey = resolveApiKey()
        if (apiKey.isBlank() || apiKey == PLACEHOLDER_KEY) {
            throw GeminiApiException(
                "Не задан GEMINI_API_KEY. Добавьте ключ в панель Secrets в AI Studio и пересоберите приложение."
            )
        }

        val models = listOf(
            PRIMARY_MODEL to "LOW",
            FALLBACK_MODEL to "MINIMAL"
        )
        var lastTransientError: Exception? = null

        for ((index, modelPair) in models.withIndex()) {
            val (modelName, thinkingLevel) = modelPair
            try {
                val payload = buildChatPayload(character, history, userMessage, settings, thinkingLevel)
                if (settings.streamingEnabled) {
                    val result = executeStreamingRequest(apiKey, modelName, payload) { accumulated ->
                        emit(AiReplyChunk(fullText = accumulated, isPlaceholder = false, isFinished = false))
                    }
                    if (result.isBlank()) {
                        throw GeminiApiException("Gemini вернул пустой ответ. Попробуйте переформулировать сообщение.")
                    }
                    emit(AiReplyChunk(fullText = result, isPlaceholder = false, isFinished = true))
                } else {
                    val result = executeUnaryRequest(apiKey, modelName, payload)
                    if (result.isBlank()) {
                        throw GeminiApiException("Gemini вернул пустой ответ. Попробуйте переформулировать сообщение.")
                    }
                    emit(AiReplyChunk(fullText = result, isPlaceholder = false, isFinished = true))
                }
                return@flow
            } catch (e: CancellationException) {
                throw e
            } catch (e: TransientGeminiException) {
                lastTransientError = e
                Log.w(TAG, "Model $modelName hit transient error; fallback=${index == 0}", e)
                if (index == models.lastIndex) {
                    throw GeminiApiException(e.message ?: "Сервер Gemini временно недоступен.", e)
                }
            }
        }

        throw GeminiApiException(
            lastTransientError?.message ?: "Не удалось получить ответ от Gemini."
        )
    }.flowOn(Dispatchers.IO)

    override suspend fun generatePortrait(request: PortraitRequest): PortraitGenerationResult =
        withContext(Dispatchers.IO) {
            val apiKey = resolveApiKey()
            if (apiKey.isBlank() || apiKey == PLACEHOLDER_KEY) {
                return@withContext PortraitGenerationResult.Error(
                    "Не задан GEMINI_API_KEY. Добавьте ключ в панель Secrets в AI Studio и пересоберите приложение."
                )
            }

            val prompt = buildString {
                append("Create a high-craft artistic portrait avatar of a single fictional character, centered head-and-shoulders framing, soft editorial studio lighting, clean aesthetic background, no text, no watermark.")
                if (request.approxAge.isNotBlank()) append(" Approximate age: ${request.approxAge}.")
                if (request.hairColor.isNotBlank()) append(" Hair color: ${request.hairColor}.")
                if (request.hairstyle.isNotBlank()) append(" Hairstyle: ${request.hairstyle}.")
                if (request.eyeColor.isNotBlank()) append(" Eye color: ${request.eyeColor}.")
                if (request.clothingStyle.isNotBlank()) append(" Clothing style: ${request.clothingStyle}.")
                if (request.appearanceFeatures.isNotBlank()) append(" Distinctive features: ${request.appearanceFeatures}.")
                if (request.extraDescription.isNotBlank()) append(" Personality mood and context: ${request.extraDescription}.")
            }

            val bodyJson = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", prompt))
                        )
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().put("responseModalities", JSONArray().put("IMAGE"))
                )
            }

            val httpRequest = Request.Builder()
                .url("$BASE_URL/$IMAGE_MODEL:generateContent")
                .addHeader("x-goog-api-key", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            try {
                imageClient.newCall(httpRequest).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val isQuotaZero = isZeroQuotaError(response.code, rawBody)
                        val message = parseApiErrorMessage(response.code, rawBody, isImageGeneration = true)
                        if (isQuotaZero) {
                            Log.w(TAG, "Portrait generation unavailable on Free Tier (HTTP 429, limit: 0, model: $IMAGE_MODEL)")
                        } else {
                            Log.e(TAG, "Portrait generation HTTP ${response.code}: $rawBody")
                        }
                        return@withContext PortraitGenerationResult.Error(message)
                    }

                    val imageBase64 = extractFirstInlineImageBase64(rawBody)
                        ?: return@withContext PortraitGenerationResult.Error(
                            "Модель не вернула изображение. Попробуйте уточнить описание внешности."
                        )

                    val imageBytes = Base64.decode(imageBase64, Base64.DEFAULT)
                    val savedPath = avatarStorage.saveFromBytes(imageBytes)
                        ?: return@withContext PortraitGenerationResult.Error(
                            "Не удалось сохранить сгенерированный портрет на устройство."
                        )

                    PortraitGenerationResult.Success(savedPath)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnknownHostException) {
                PortraitGenerationResult.Error("Нет подключения к интернету.")
            } catch (e: SocketTimeoutException) {
                PortraitGenerationResult.Error("Время ожидания генерации портрета истекло. Попробуйте ещё раз.")
            } catch (e: Exception) {
                Log.e(TAG, "Portrait generation failed", e)
                PortraitGenerationResult.Error(e.localizedMessage ?: "Ошибка генерации портрета.")
            }
        }

    private fun buildChatPayload(
        character: CharacterEntity,
        history: List<MessageEntity>,
        userMessage: String,
        settings: AppSettings,
        thinkingLevel: String
    ): JSONObject {
        val contentsArray = JSONArray()
        val trimmedHistory = history.takeLast(30)
        trimmedHistory.forEach { msg ->
            if (msg.text.isNotBlank()) {
                contentsArray.put(
                    JSONObject().apply {
                        put("role", if (msg.isUser) "user" else "model")
                        put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                    }
                )
            }
        }
        val lastIsSameUserMsg = trimmedHistory.lastOrNull()?.let {
            it.isUser && it.text.trim() == userMessage.trim()
        } ?: false
        if (!lastIsSameUserMsg) {
            contentsArray.put(
                JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
                }
            )
        }

        val maxTokens = when (settings.responseLength) {
            ResponseLength.SHORT -> 1024
            ResponseLength.MEDIUM -> 2048
            ResponseLength.DETAILED -> 4096
        }

        val systemInstruction = JSONObject().put(
            "parts",
            JSONArray().put(
                JSONObject().put("text", buildSystemInstruction(character, settings.responseLength))
            )
        )

        val generationConfig = JSONObject().apply {
            put("temperature", settings.creativity.toDouble())
            put("maxOutputTokens", maxTokens)
            put("thinkingConfig", JSONObject().put("thinkingLevel", thinkingLevel))
        }

        return JSONObject().apply {
            put("system_instruction", systemInstruction)
            put("contents", contentsArray)
            put("generationConfig", generationConfig)
        }
    }

    private suspend fun executeStreamingRequest(
        apiKey: String,
        modelName: String,
        payload: JSONObject,
        onProgress: suspend (String) -> Unit
    ): String {
        val httpRequest = Request.Builder()
            .url("$BASE_URL/$modelName:streamGenerateContent?alt=sse")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            client.newCall(httpRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    val errorBody = response.body?.string().orEmpty()
                    Log.e(TAG, "Stream HTTP ${response.code} ($modelName): $errorBody")
                    throw mapHttpError(response.code, errorBody)
                }

                val body = response.body ?: throw GeminiApiException("Пустой ответ от сервера Gemini.")
                val source = body.source()
                val accumulated = StringBuilder()

                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    if (line.startsWith("data:")) {
                        val jsonLine = line.removePrefix("data:").trim()
                        if (jsonLine.isEmpty() || jsonLine == "[DONE]") continue
                        val delta = extractTextFromResponseJson(jsonLine)
                        if (delta.isNotEmpty()) {
                            accumulated.append(delta)
                            onProgress(accumulated.toString())
                        }
                    }
                }
                return accumulated.toString()
            }
        } catch (e: UnknownHostException) {
            throw GeminiApiException("Нет подключения к интернету. Проверьте сеть и попробуйте снова.", e)
        } catch (e: SocketTimeoutException) {
            throw TransientGeminiException("Превышено время ожидания ответа от Gemini.", e)
        }
    }

    private fun executeUnaryRequest(
        apiKey: String,
        modelName: String,
        payload: JSONObject
    ): String {
        val httpRequest = Request.Builder()
            .url("$BASE_URL/$modelName:generateContent")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            client.newCall(httpRequest).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    Log.e(TAG, "Unary HTTP ${response.code} ($modelName): $rawBody")
                    throw mapHttpError(response.code, rawBody)
                }
                return extractTextFromResponseJson(rawBody)
            }
        } catch (e: UnknownHostException) {
            throw GeminiApiException("Нет подключения к интернету. Проверьте сеть и попробуйте снова.", e)
        } catch (e: SocketTimeoutException) {
            throw TransientGeminiException("Превышено время ожидания ответа от Gemini.", e)
        }
    }

    private fun extractTextFromResponseJson(rawJson: String): String {
        return runCatching {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return@runCatching ""
            if (candidates.length() == 0) return@runCatching ""
            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return@runCatching ""
            val parts = content.optJSONArray("parts") ?: return@runCatching ""
            buildString {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    if (part.optBoolean("thought", false)) continue
                    val text = part.optString("text", "")
                    if (text.isNotEmpty()) append(text)
                }
            }
        }.getOrDefault("")
    }

    private fun extractFirstInlineImageBase64(rawJson: String): String? {
        return runCatching {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return@runCatching null
            for (c in 0 until candidates.length()) {
                val parts = candidates.optJSONObject(c)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts") ?: continue
                for (p in 0 until parts.length()) {
                    val part = parts.optJSONObject(p) ?: continue
                    val inlineData = part.optJSONObject("inlineData")
                        ?: part.optJSONObject("inline_data")
                        ?: continue
                    val data = inlineData.optString("data", "")
                    if (data.isNotBlank()) return@runCatching data
                }
            }
            null
        }.getOrNull()
    }

    private fun isZeroQuotaError(code: Int, rawBody: String): Boolean {
        if (code != 429) return false
        val lower = rawBody.lowercase()
        return ("free_tier" in lower || "billing" in lower) &&
            ("limit: 0" in lower || "limit\":0" in lower || "limit\": 0" in lower)
    }

    private fun mapHttpError(code: Int, rawBody: String): IOException {
        val message = parseApiErrorMessage(code, rawBody, isImageGeneration = false)
        return when {
            code == 429 && isZeroQuotaError(code, rawBody) -> GeminiApiException(message)
            code == 429 || code == 503 || code == 504 -> TransientGeminiException(message)
            else -> GeminiApiException(message)
        }
    }

    private fun parseApiErrorMessage(
        code: Int,
        rawBody: String,
        isImageGeneration: Boolean
    ): String {
        val serverMsg = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message", "").orEmpty()
        }.getOrDefault("")

        return when (code) {
            400 -> if (serverMsg.contains("API key", ignoreCase = true)) {
                "Недействительный GEMINI_API_KEY. Проверьте ключ в панели Secrets в AI Studio."
            } else {
                "Ошибка запроса (400): ${serverMsg.ifBlank { "проверьте параметры модели." }}"
            }
            401, 403 -> "Доступ запрещён ($code). Проверьте GEMINI_API_KEY и квоты в AI Studio."
            404 -> "Модель не найдена (404): ${serverMsg.ifBlank { "проверьте доступность модели для ключа." }}"
            429 -> if (isZeroQuotaError(code, rawBody)) {
                if (isImageGeneration) {
                    "Генерация портретов недоступна на бесплатном тарифе Gemini API (лимит 0 запросов). Включите платный тариф (billing) в Google AI Studio или загрузите фото из галереи."
                } else {
                    "Выбранная модель недоступна на бесплатном тарифе Gemini API (лимит 0). Проверьте тариф и биллинг в Google AI Studio."
                }
            } else {
                "Превышен лимит запросов (429). Подождите немного и повторите попытку."
            }
            503, 504 -> "Сервер Gemini временно перегружен ($code). Попробуйте чуть позже."
            else -> "Ошибка Gemini API ($code): ${serverMsg.ifBlank { "неизвестная ошибка." }}"
        }
    }

    private class TransientGeminiException(message: String, cause: Throwable? = null) : IOException(message, cause)
}
