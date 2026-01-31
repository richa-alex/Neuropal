import android.util.Log
import com.example.neuropal.adultuser.SubTask
import com.example.neuropal.adultuser.Task
import com.example.neuropal.config.ApiConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.logging.HttpLoggingInterceptor
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

// ---------- Request Models ----------

@JsonClass(generateAdapter = true)
data class GeminiSplitRequest(
    val contents: List<Content>
) {
    @JsonClass(generateAdapter = true)
    data class Content(
        val parts: List<Part>
    )

    @JsonClass(generateAdapter = true)
    data class Part(
        val text: String
    )
}

// ---------- Gemini Raw Response ----------

@JsonClass(generateAdapter = true)
data class GeminiRawResponse(
    val candidates: List<Candidate>?
) {
    @JsonClass(generateAdapter = true)
    data class Candidate(
        val content: Content?
    ) {
        @JsonClass(generateAdapter = true)
        data class Content(
            val parts: List<Part>?
        ) {
            @JsonClass(generateAdapter = true)
            data class Part(
                val text: String?
            )
        }
    }
}

// ---------- Parsed Subtasks ----------

@JsonClass(generateAdapter = true)
data class GeminiSplitResponse(
    val subTasks: List<SubTask>
)

// ---------- API Call ----------
val apiKey = ApiConfig.GEMINI_API_KEY

suspend fun splitTaskWithAPI(
    task: Task,
    splitType: String,
    numSubTasks: Int
): Result<List<SubTask>> {
    return withContext(Dispatchers.IO) {
        try {
            // ----- Build Prompt -----
            val promptBuilder = StringBuilder().apply {
                append("Split this task into subtasks.\n")
                append("Task: ${task.title}\n")
                if (task.description.isNotBlank()) {
                    append("Description: ${task.description}\n")
                }
                append("Start time: ${task.startTime}\n")
                append("End time: ${task.endTime}\n")
                append("Priority: ${task.priority}\n")
                append("Split level: $splitType : means up to $numSubTasks tasks\n")
                append("Provide the output strictly as JSON with key \"subTasks\" which is a list of subtasks. ")
                append("Each subtask must have title, description, startTime, endTime, priority.\n")
                append("Use ISO 8601 format for non-daily tasks; use HH:mm for daily tasks.\n")
            }
            val prompt = promptBuilder.toString()

            // ----- Moshi Setup -----
            val moshi = Moshi.Builder()
                .add(KotlinJsonAdapterFactory())
                .build()
            val adapterRequest = moshi.adapter(GeminiSplitRequest::class.java)
            val adapterRawResponse = moshi.adapter(GeminiRawResponse::class.java)
            val adapterParsedResponse = moshi.adapter(GeminiSplitResponse::class.java)

            // ----- Build JSON Body -----
            val requestBodyJson = adapterRequest.toJson(
                GeminiSplitRequest(
                    contents = listOf(
                        GeminiSplitRequest.Content(
                            parts = listOf(GeminiSplitRequest.Part(prompt))
                        )
                    )
                )
            )

            val mediaTypeJson = "application/json; charset=utf-8".toMediaType()
            val body = RequestBody.create(mediaTypeJson, requestBodyJson)

            // ----- OkHttp Client -----
            val clientBuilder = OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
            val client = clientBuilder.build()

            // ----- API Request -----
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey")
                .post(body)
                .build()

            val response = client.newCall(request).execute()
            Log.d("API Response", "Raw response: $response")

            if (!response.isSuccessful) {
                return@withContext Result.failure(IOException("HTTP error code ${response.code}"))
            }

            val responseBody = response.body?.string()
            Log.d("API Response", "Raw response body: $responseBody")
            if (responseBody == null) {
                return@withContext Result.failure(IOException("Empty response body"))
            }

            // ----- Parse Gemini Raw JSON -----
            val rawParsed = adapterRawResponse.fromJson(responseBody)
            val textOutput = rawParsed?.candidates
                ?.firstOrNull()
                ?.content?.parts
                ?.firstOrNull()
                ?.text

            if (textOutput == null) {
                return@withContext Result.failure(IOException("No text output from Gemini"))
            }

            // ----- Parse JSON Inside Text -----
            val cleanJson = textOutput
                .replace("```json", "")
                .replace("```", "")
                .trim()
            val parsed = adapterParsedResponse.fromJson(cleanJson)
            Log.d("API Response", "Parsed response: $parsed")

            if (parsed == null) {
                return@withContext Result.failure(IOException("Failed to parse subtasks JSON from Gemini output"))
            }

// ----- Normalize Times -----
            val normalized = parsed.subTasks.map { st ->
                val start = parseFlexibleDateTime(st.startTime)
                val end = parseFlexibleDateTime(st.endTime)
                if (start != null && end != null) {
                    st.copy(
                        startTime = if (task.isDaily) start.toLocalTime()
                            .format(DateTimeFormatter.ofPattern("HH:mm"))
                        else start.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                        endTime = if (task.isDaily) end.toLocalTime()
                            .format(DateTimeFormatter.ofPattern("HH:mm"))
                        else end.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    )
                } else {
                    st // fallback to original if parse failed
                }
            }

            Result.success(normalized)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

private fun parseFlexibleDateTime(value: String): LocalDateTime? {
    Log.d("API Response timer", "Parsing date/time: $value")
    val formats = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE_TIME, // 2025-09-17T14:00:00
        DateTimeFormatter.ISO_OFFSET_DATE_TIME, // 2025-09-17T14:00:00Z or with +05:30
        DateTimeFormatter.ISO_INSTANT // epoch-like conversion
    )
    for (fmt in formats) {
        try {
            return LocalDateTime.parse(value, fmt)
        } catch (_: Exception) {
        }
    }
    return null
}


