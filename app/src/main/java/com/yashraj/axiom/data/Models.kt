package com.yashraj.axiom.data

enum class StartMode(
    val id: String,
    val title: String,
    val subtitle: String,
    val badgeLabel: String
) {
    ALL_OVER(
        id = "all_over",
        title = "All Over",
        subtitle = "Fresh start from line one — full walkthrough, derivations & exercises.",
        badgeLabel = "All Over"
    ),
    REVISE_COMPLETELY(
        id = "revise_completely",
        title = "Revise Completely",
        subtitle = "Full-chapter sweep — review every concept, formula & solved example.",
        badgeLabel = "Full Revision"
    ),
    SMART_FOCUS(
        id = "smart_focus",
        title = "Smart Focus",
        subtitle = "High-yield sprint — target weak spots, key traps & marked doubts.",
        badgeLabel = "Smart Focus"
    );

    companion object {
        fun fromId(id: String?): StartMode = entries.firstOrNull { it.id == id } ?: ALL_OVER
    }
}

enum class AppThemeMode(val id: String, val label: String) {
    DARK("dark", "Dark"),
    LIGHT("light", "Light"),
    SYSTEM("system", "System");

    companion object {
        fun fromId(id: String?): AppThemeMode = entries.firstOrNull { it.id == id } ?: DARK
    }
}

data class ZipSource(
    val id: String,
    val uriString: String,
    val displayName: String,
    val resolvedPath: String? = null
)

data class RagSource(
    val id: String,
    val uriString: String,
    val displayName: String,
    val isFolder: Boolean = false
)

data class ChapterItem(
    val id: String,
    val subject: String,
    val title: String,
    val subtitle: String,
    val zipSourceId: String?, // null means built-in starter asset
    val entryPath: String,    // path inside zip OR assets/starter_chapters/...
    val sourceLabel: String,
    val lastMode: StartMode? = null
)

data class ModelFileEntry(
    val name: String,
    val absolutePath: String,
    val sizeBytes: Long
) {
    val sizeFormatted: String
        get() {
            val gb = sizeBytes / (1024.0 * 1024.0 * 1024.0)
            if (gb >= 1.0) return String.format("%.2f GB", gb)
            val mb = sizeBytes / (1024.0 * 1024.0)
            return String.format("%.1f MB", mb)
        }
}

data class RagChunk(
    val id: String,
    val sourceName: String,
    val text: String,
    val tokens: Map<String, Int>,
    val length: Int
)

data class RagHit(
    val sourceName: String,
    val snippet: String,
    val score: Double
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val content: String,
    val ragHits: List<RagHit> = emptyList(),
    val isStreaming: Boolean = false
)

data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val showStarterChapters: Boolean = true,
    val modelFolderUri: String? = null,
    val modelFolderPath: String? = null,
    val selectedModelPath: String? = null,
    val selectedModelName: String? = null,
    val zipSources: List<ZipSource> = emptyList(),
    val ragSources: List<RagSource> = emptyList(),
    val nThreads: Int = 4,
    val nCtx: Int = 2048,
    val temperature: Float = 0.45f,
    val maxTokens: Int = 512,
    val ragTopK: Int = 4,
    val chapterLastModes: Map<String, String> = emptyMap()
)
