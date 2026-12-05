package com.example.data

import com.example.data.local.HistoryDao
import com.example.data.local.HistoryEntity
import com.example.model.AppLanguage
import com.example.model.FintechAnalysisReport
import com.example.model.FlagSeverity
import com.example.model.GreenFlagItem
import com.example.model.RedFlagItem
import com.example.model.SourceType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class HistoryRepository(private val dao: HistoryDao) {

    companion object {
        const val RETENTION_DAYS = 30L
        const val RETENTION_MILLIS = RETENTION_DAYS * 24L * 60L * 60L * 1000L
    }

    fun observeValidHistory(): Flow<List<FintechAnalysisReport>> {
        val cutoff = System.currentTimeMillis() - RETENTION_MILLIS
        return dao.observeRecentHistory(cutoff).map { entities ->
            entities.mapNotNull { entity ->
                if (entity.createdAtMillis < cutoff) null else entity.toDomain()
            }
        }
    }

    suspend fun purgeExpiredEntries() {
        val cutoff = System.currentTimeMillis() - RETENTION_MILLIS
        dao.deleteOlderThan(cutoff)
    }

    suspend fun saveReport(report: FintechAnalysisReport) {
        purgeExpiredEntries()
        dao.insert(report.toEntity())
    }

    suspend fun deleteEntry(id: String) {
        dao.deleteById(id)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }

    private fun FintechAnalysisReport.toEntity(): HistoryEntity {
        val greenJson = JSONArray().apply {
            greenFlags.forEach { item ->
                put(
                    JSONObject().apply {
                        put("title", item.title)
                        put("detail", item.detail)
                        put("clauseReference", item.clauseReference)
                    }
                )
            }
        }.toString()

        val redJson = JSONArray().apply {
            redFlags.forEach { item ->
                put(
                    JSONObject().apply {
                        put("title", item.title)
                        put("detail", item.detail)
                        put("severity", item.severity.name)
                        put("clauseReference", item.clauseReference)
                    }
                )
            }
        }.toString()

        val summaryJson = JSONArray().apply {
            threeLineSummary.forEach { put(it) }
        }.toString()

        return HistoryEntity(
            id = id,
            documentTitle = documentTitle,
            queryInputText = queryInputText,
            sourceLabel = sourcePreviewLabel,
            sourceType = sourceType.name,
            languageCode = language.name,
            extractedText = extractedText,
            greenFlagsJson = greenJson,
            redFlagsJson = redJson,
            threeLineSummaryJson = summaryJson,
            createdAtMillis = analyzedAtMillis
        )
    }

    private fun HistoryEntity.toDomain(): FintechAnalysisReport {
        val greenList = buildList {
            val arr = runCatching { JSONArray(greenFlagsJson) }.getOrNull()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        GreenFlagItem(
                            title = obj.optString("title"),
                            detail = obj.optString("detail"),
                            clauseReference = obj.optString("clauseReference")
                        )
                    )
                }
            }
        }

        val redList = buildList {
            val arr = runCatching { JSONArray(redFlagsJson) }.getOrNull()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        RedFlagItem(
                            title = obj.optString("title"),
                            detail = obj.optString("detail"),
                            severity = FlagSeverity.fromString(obj.optString("severity")),
                            clauseReference = obj.optString("clauseReference")
                        )
                    )
                }
            }
        }

        val summaryList = buildList {
            val arr = runCatching { JSONArray(threeLineSummaryJson) }.getOrNull()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val line = arr.optString(i)
                    if (line.isNotBlank()) add(line)
                }
            }
        }

        return FintechAnalysisReport(
            id = id,
            documentTitle = documentTitle,
            language = AppLanguage.fromCode(languageCode),
            greenFlags = greenList,
            redFlags = redList,
            threeLineSummary = summaryList,
            sourcePreviewLabel = sourceLabel,
            sourceType = SourceType.fromCode(sourceType),
            queryInputText = queryInputText,
            extractedText = extractedText,
            analyzedAtMillis = createdAtMillis
        )
    }
}
