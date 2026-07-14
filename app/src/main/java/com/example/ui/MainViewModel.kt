package com.example.ui

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.Command
import com.example.data.CommandRepository
import com.example.network.Content
import com.example.network.GenerateContentRequest
import com.example.network.GenerationConfig
import com.example.network.Part
import com.example.network.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: CommandRepository
    private val sharedPrefs: SharedPreferences =
        application.getSharedPreferences("cmdnotes_prefs", Context.MODE_PRIVATE)

    val allCommands: StateFlow<List<Command>>
    
    private val _activeTag = MutableStateFlow("all")
    val activeTag: StateFlow<String> = _activeTag.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val geminiKey = MutableStateFlow(sharedPrefs.getString("gemini_key", "") ?: "")
    val geminiModel = MutableStateFlow(sharedPrefs.getString("gemini_model", "gemini-3.5-flash") ?: "gemini-3.5-flash")

    // Keep track of which command IDs are currently loading AI insights
    private val _aiLoadingStates = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val aiLoadingStates: StateFlow<Map<String, Boolean>> = _aiLoadingStates.asStateFlow()

    // Keep track of any temporary errors in AI generation
    private val _aiErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val aiErrors: StateFlow<Map<String, String>> = _aiErrors.asStateFlow()

    init {
        val database = AppDatabase.getDatabase(application)
        repository = CommandRepository(database.commandDao())
        
        allCommands = repository.allCommands.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

        // Whenever the API Key is loaded or changed, trigger AI generation for any commands missing insights
        viewModelScope.launch {
            combine(allCommands, geminiKey) { cmds, key -> Pair(cmds, key) }
                .collect { (cmds, key) ->
                    if (key.isNotEmpty()) {
                        cmds.filter { it.aiInsight == null && _aiLoadingStates.value[it.id] != true }.forEach { cmd ->
                            generateAiInsight(cmd)
                        }
                    }
                }
        }
    }

    val filteredCommands: StateFlow<List<Command>> = combine(
        allCommands,
        _activeTag,
        _searchQuery
    ) { commands, tag, query ->
        commands.filter { cmd ->
            val matchesTag = tag == "all" || cmd.tags.contains(tag)
            val matchesSearch = if (query.trim().isEmpty()) {
                true
            } else {
                val q = query.trim().lowercase()
                cmd.title.lowercase().contains(q) ||
                        cmd.command.lowercase().contains(q) ||
                        (cmd.description?.lowercase()?.contains(q) ?: false) ||
                        cmd.tags.any { it.lowercase().contains(q) }
            }
            matchesTag && matchesSearch
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allTags: StateFlow<List<Pair<String, Int>>> = allCommands.map { commands ->
        val tagCounts = mutableMapOf<String, Int>()
        commands.forEach { cmd ->
            cmd.tags.forEach { tag ->
                tagCounts[tag] = (tagCounts[tag] ?: 0) + 1
            }
        }
        tagCounts.entries.map { Pair(it.key, it.value) }.sortedBy { it.first }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun setActiveTag(tag: String) {
        _activeTag.value = tag
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun saveGeminiSettings(key: String, model: String) {
        sharedPrefs.edit()
            .putString("gemini_key", key)
            .putString("gemini_model", model.ifEmpty { "gemini-3.5-flash" })
            .apply()
        geminiKey.value = key
        geminiModel.value = model.ifEmpty { "gemini-3.5-flash" }
    }

    fun addCommand(commandText: String, titleText: String, descriptionText: String?, tagsList: List<String>) {
        viewModelScope.launch {
            val titleIsAuto = titleText.trim().isEmpty()
            val derivedTitle = if (titleIsAuto) deriveTitle(commandText) else titleText.trim()
            val command = Command(
                title = derivedTitle,
                command = commandText.trim(),
                description = descriptionText?.trim()?.ifEmpty { null },
                tags = tagsList.map { it.trim() }.filter { it.isNotEmpty() },
                titleIsAuto = titleIsAuto
            )
            repository.insert(command)
            
            // Trigger AI insight for the newly added command
            if (geminiKey.value.isNotEmpty()) {
                generateAiInsight(command)
            }
        }
    }

    fun updateCommand(id: String, commandText: String, titleText: String, descriptionText: String?, tagsList: List<String>) {
        viewModelScope.launch {
            val existing = allCommands.value.find { it.id == id } ?: return@launch
            val titleIsAuto = titleText.trim().isEmpty()
            
            val commandChanged = existing.command != commandText.trim()
            val derivedTitle = if (titleIsAuto) {
                if (commandChanged) deriveTitle(commandText) else existing.title
            } else {
                titleText.trim()
            }

            val updated = existing.copy(
                title = derivedTitle,
                command = commandText.trim(),
                description = descriptionText?.trim()?.ifEmpty { null },
                tags = tagsList.map { it.trim() }.filter { it.isNotEmpty() },
                titleIsAuto = titleIsAuto,
                aiInsight = if (commandChanged) null else existing.aiInsight
            )
            repository.update(updated)

            if (commandChanged && geminiKey.value.isNotEmpty()) {
                generateAiInsight(updated)
            }
        }
    }

    fun deleteCommand(id: String) {
        viewModelScope.launch {
            repository.deleteById(id)
        }
    }

    private fun deriveTitle(command: String): String {
        val firstLine = command.split("\n").firstOrNull()?.trim() ?: ""
        return if (firstLine.length > 60) {
            firstLine.take(57) + "..."
        } else {
            firstLine
        }
    }

    fun generateAiInsight(cmd: Command) {
        val key = geminiKey.value
        val model = geminiModel.value
        if (key.isEmpty()) return

        _aiLoadingStates.value = _aiLoadingStates.value + (cmd.id to true)
        _aiErrors.value = _aiErrors.value - cmd.id

        viewModelScope.launch(Dispatchers.IO) {
            val promptText = """
                You are a PowerShell expert helping organize someone's personal command notebook. Given the command below, respond with ONLY a compact JSON object (no markdown, no code fences) with exactly two fields:
                "title": a short, specific title (3-6 words, sentence case, no trailing punctuation) describing what the command does
                "usage": under 28 words, plain English, no markdown, the real-world scenario where this command is typically used and what it accomplishes

                Command:
                ${cmd.command}
            """.trimIndent()

            val request = GenerateContentRequest(
                contents = listOf(Content(parts = listOf(Part(text = promptText)))),
                generationConfig = GenerationConfig(responseMimeType = "application/json")
            )

            try {
                val response = RetrofitClient.service.generateContent(model, key, request)
                val responseText = response.candidates.firstOrNull()?.content?.parts?.firstOrNull()?.text?.trim()
                
                if (responseText != null) {
                    var cleanedText = responseText
                    // Remove potential markdown code fences
                    if (cleanedText.startsWith("```json")) {
                        cleanedText = cleanedText.removePrefix("```json")
                    } else if (cleanedText.startsWith("```")) {
                        cleanedText = cleanedText.removePrefix("```")
                    }
                    if (cleanedText.endsWith("```")) {
                        cleanedText = cleanedText.removeSuffix("```")
                    }
                    cleanedText = cleanedText.trim()

                    var suggestedTitle: String? = null
                    var suggestedUsage: String? = null

                    try {
                        val parsed = Json.parseToJsonElement(cleanedText).jsonObject
                        suggestedTitle = parsed["title"]?.jsonPrimitive?.content?.trim()
                        suggestedUsage = parsed["usage"]?.jsonPrimitive?.content?.trim()
                    } catch (e: Exception) {
                        // Fallback parsing if JSON is slightly malformed or custom formatted
                        val titleRegex = "\"title\"\\s*:\\s*\"([^\"]+)\"".toRegex()
                        val usageRegex = "\"usage\"\\s*:\\s*\"([^\"]+)\"".toRegex()
                        suggestedTitle = titleRegex.find(cleanedText)?.groups?.get(1)?.value?.trim()
                        suggestedUsage = usageRegex.find(cleanedText)?.groups?.get(1)?.value?.trim()

                        if (suggestedUsage == null) {
                            suggestedUsage = cleanedText // Just use raw text if json fails completely
                        }
                    }

                    if (!suggestedUsage.isNullOrEmpty()) {
                        val finalTitle = if (cmd.titleIsAuto && !suggestedTitle.isNullOrEmpty()) {
                            suggestedTitle.replace("^[\"']|[\"']$".toRegex(), "")
                        } else {
                            cmd.title
                        }
                        
                        val updated = cmd.copy(
                            title = finalTitle,
                            aiInsight = suggestedUsage
                        )
                        withContext(Dispatchers.Main) {
                            repository.update(updated)
                        }
                    } else {
                        throw Exception("No valid usage content returned from Gemini.")
                    }
                } else {
                    throw Exception("No response from Gemini API.")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    val msg = when {
                        e.message?.contains("API key not valid", ignoreCase = true) == true || e.message?.contains("API_KEY_INVALID", ignoreCase = true) == true -> {
                            "That API key looks invalid. Check it in settings."
                        }
                        e.message?.contains("no longer available", ignoreCase = true) == true || e.message?.contains("not found", ignoreCase = true) == true || e.message?.contains("NOT_FOUND", ignoreCase = true) == true -> {
                            "That model isn't available. Update model in settings."
                        }
                        else -> {
                            "Couldn't fetch AI insight: ${e.localizedMessage ?: e.message}"
                        }
                    }
                    _aiErrors.value = _aiErrors.value + (cmd.id to msg)
                }
            } finally {
                withContext(Dispatchers.Main) {
                    _aiLoadingStates.value = _aiLoadingStates.value - cmd.id
                }
            }
        }
    }
}
