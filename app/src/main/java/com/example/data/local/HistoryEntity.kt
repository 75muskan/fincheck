package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "search_history")
data class HistoryEntity(
    @PrimaryKey val id: String,
    val documentTitle: String,
    val queryInputText: String,
    val sourceLabel: String,
    val sourceType: String,
    val languageCode: String,
    val extractedText: String,
    val greenFlagsJson: String,
    val redFlagsJson: String,
    val threeLineSummaryJson: String,
    val createdAtMillis: Long
)
