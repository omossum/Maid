package com.cherry.butler.core.generation

import com.cherry.butler.core.data.Lesson
import com.cherry.butler.core.data.LessonChange
import com.cherry.butler.core.data.LessonDiff
import com.cherry.butler.core.data.LessonsStore
import com.cherry.butler.core.data.OocNotes
import com.cherry.butler.core.data.OpenRouterOptions
import com.cherry.butler.core.data.OpenRouterOptionsStore
import com.cherry.butler.core.data.ProfileRepository
import com.cherry.butler.core.data.SettingsRepository
import com.cherry.butler.core.data.Writer
import com.cherry.butler.core.data.WriterPrefs
import com.cherry.butler.core.data.local.ButlerDatabase
import com.cherry.butler.core.network.ApiError
import com.cherry.butler.core.network.ButlerUserAgent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.cherry.butler.core.data.local.MessageEntity

data class Fact(val text: String, val knows: List<String>)

/** Who knows what, per chat. An object so the send pipeline can read it as it is. */
object Knowledge {
    private var app: android.content.Context? = null
    var version by mutableIntStateOf(0)
        private set
    var problem: String? = null
        private set
    var progress by mutableIntStateOf(-1)

    fun load(c: android.content.Context) { app = c.applicationContext }
    private fun prefs() = app?.getSharedPreferences("butler_knowledge", android.content.Context.MODE_PRIVATE)

    fun on(chatId: Long) = prefs()?.getBoolean("on$chatId", false) == true
    fun setOn(chatId: Long, on: Boolean) { prefs()?.edit()?.putBoolean("on$chatId", on)?.apply(); version++ }
    fun seen(chatId: Long) = prefs()?.getString("seen$chatId", null)
    fun setSeen(chatId: Long, mark: String) { prefs()?.edit()?.putString("seen$chatId", mark)?.apply() }
    fun report(message: String?) { problem = message; version++ }

    /** One fact per line: the names, a tab, the fact. */
    fun facts(chatId: Long): List<Fact> = prefs()?.getString("facts$chatId", null).orEmpty().lines()
        .filter { '\t' in it }
        .map { line -> Fact(line.substringAfter('\t'), names(line.substringBefore('\t'))) }

    fun names(typed: String) = typed.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    fun save(chatId: Long, facts: List<Fact>) {
        val text = facts.joinToString("\n") { f -> f.knows.joinToString(",") + "\t" + f.text.replace('\n', ' ').replace('\t', ' ') }
        prefs()?.edit()?.putString("facts$chatId", text)?.apply()
        version++
    }

    fun forBot(chatId: Long): String? {
        if (!on(chatId)) return null
        return buildString {
            append("Keep each character's knowledge separate. A character may speak of, hint at, react to or act suspicious about only what they saw, heard or were told. ")
            append("Nobody can read another's private thoughts, or knows what happened where they were not. ")
            append("A character can find something out only through an event shown in the story.")
            val facts = facts(chatId).takeLast(40)
            if (facts.isNotEmpty()) append("\nKnown only to the people named; everyone else is unaware:")
            facts.forEach { append("\n- ").append(it.text).append(" (").append(it.knows.joinToString(", ").ifEmpty { "nobody" }).append(")") }
        }
    }
}

/** After a reply, asks a model what was learned and by whom, and adds it to [Knowledge]. */
@Singleton
class KnowledgeTracker @Inject constructor(
    client: OkHttpClient,
    private val json: Json,
    private val settings: SettingsRepository,
    private val profiles: ProfileRepository,
    private val openRouter: OpenRouterOptionsStore,
) {
    private val http = client.newBuilder()
        .apply { interceptors().clear(); networkInterceptors().clear() }
        .addInterceptor(ButlerUserAgent)
        .cookieJar(okhttp3.CookieJar.NO_COOKIES)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    suspend fun update(chatId: Long, recent: List<MessageEntity>, character: String) {
        try {
            merge(chatId, ask(chatId, recent, character))
            Knowledge.report(null)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Knowledge.report(e.message ?: "The update didn't work.")
        }
    }

    private suspend fun ask(chatId: Long, recent: List<MessageEntity>, character: String): String = withContext(Dispatchers.IO) {
        // The proxy you chat with; on JanitorLLM, the first saved one with a key.
        val profile = profiles.profile()
        val ai = settings.load()
        val id = ai.selectedProxy?.let { it.clientId ?: it.id } ?: ai.proxies.firstOrNull { it.hasKey }?.let { it.clientId ?: it.id }
        val proxy = id?.let { profiles.proxy(profile, it) } ?: error("Tracking needs a saved proxy or API key in Settings, Model.")
        val model = proxy.model ?: ai.proxies.firstOrNull { id in it.ids }?.model.orEmpty()
        val known = Knowledge.facts(chatId).mapIndexed { i, f -> "${i + 1}. ${f.text} (${f.knows.joinToString()})" }.joinToString("\n")
        val story = recent.joinToString("\n\n") { (if (it.isBot) "STORY ($character): " else "USER: ") + it.text.take(4000) }
        var payload = buildJsonObject {
            put("model", model)
            put("stream", false)
            put("temperature", 0.1)
            put("max_tokens", 3_000)
            put("messages", buildJsonArray {
                add(buildJsonObject { put("role", "system"); put("content", INSTRUCTION) })
                add(buildJsonObject { put("role", "user"); put("content", "KNOWN ALREADY:\n$known\n\nNEW TEXT:\n$story") })
            })
        }
        payload = openRouter.get(id).applyTo(payload, OpenRouterOptions.isOpenRouter(proxy.url))
        val claude = ClaudeApi.isClaude(proxy.url)
        val request = if (claude) ClaudeApi.post(proxy.url, proxy.key, ClaudeApi.body(payload, thinking = false)) else Request.Builder()
            .url(proxy.url)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .header("Authorization", "Bearer ${proxy.key}")
            .build()
        com.cherry.butler.core.network.PlainProxies.client(http, proxy.url).newCall(request).execute().use { r ->
            if (!r.isSuccessful) error("The proxy answered ${r.code}.")
            val root = json.parseToJsonElement(r.body?.string().orEmpty()).jsonObject.let { if (claude) ClaudeApi.asOpenAi(it) else it }
            val message = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("message") as? JsonObject
            (message?.get("content") as? JsonPrimitive)?.contentOrNull ?: error("The model's answer was empty.")
        }
    }

    private fun merge(chatId: Long, answer: String) {
        val o = json.parseToJsonElement(answer.substring(answer.indexOf('{'), answer.lastIndexOf('}') + 1)).jsonObject
        fun words(e: Any?) = (e as? JsonPrimitive)?.contentOrNull.orEmpty()
        // Read again here, so an edit made while the model was thinking is kept.
        val facts = Knowledge.facts(chatId).toMutableList()
        (o["learn"] as? JsonArray)?.forEach { item ->
            val learn = item as? JsonObject ?: return@forEach
            val i = words(learn["n"]).toIntOrNull()?.minus(1) ?: return@forEach
            val who = words(learn["who"])
            if (i in facts.indices && who.isNotBlank()) facts[i] = facts[i].copy(knows = (facts[i].knows + who).distinct())
        }
        (o["add"] as? JsonArray)?.forEach { item ->
            val add = item as? JsonObject ?: return@forEach
            val text = words(add["fact"]).trim()
            val who = (add["knows"] as? JsonArray)?.map { words(it) }.orEmpty()
            if (text.isNotEmpty() && facts.none { it.text.equals(text, ignoreCase = true) }) facts += Fact(text, who)
        }
        Knowledge.save(chatId, facts)
    }

    private companion object {
        const val INSTRUCTION = "You track who knows what in a roleplay. Be strict: list ONLY a real secret or a hidden matter " +
            "that other characters could be wrong or unaware about: a hidden identity, a plan, a lie, a stolen or hidden object, " +
            "a private conversation, a character's private thoughts, a crime, a betrayal. Do NOT list ordinary events, greetings, " +
            "meals, travel, weather, small talk, feelings everyone can see, or anything every character present witnessed. " +
            "When in doubt, leave it out; most passages add nothing. Name exactly who knows each secret, " +
            "and call the user's character User. Also say who has now learned an already known secret through an event shown in the story. " +
            "Answer with JSON only: " +
            "{\"add\":[{\"fact\":\"...\",\"knows\":[\"name\"]}],\"learn\":[{\"n\":1,\"who\":\"name\"}]}"
    }
}
