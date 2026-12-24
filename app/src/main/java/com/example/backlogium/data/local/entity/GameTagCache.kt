package com.example.backlogium.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * What one tag source last said about one library game (issue270-gametags-1). Each source has its
 * own row, so switching between them loses nothing and Jev is not paid for twice.
 *
 * The row holds the source's answer as given. Which of its tags count is decided when it is read, so
 * an app update can change those rules without a new lookup.
 */
@Entity(
    tableName = "game_tag_cache",
    primaryKeys = ["source", "appId"],
    foreignKeys = [
        ForeignKey(
            entity = Game::class,
            parentColumns = ["appId"],
            childColumns = ["appId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("appId")],
)
data class GameTagCache(
    /** A [com.example.backlogium.domain.TagSource] key. */
    val source: String,
    val appId: Long,
    /** Null until the source has given a usable answer. An answer without tags is not null. */
    val answerJson: String? = null,
    val answeredAt: Long? = null,
    /** When the source last refused the game or, for Jev, when no description was found for it. */
    val declinedAt: Long? = null,
    /** When the player asked for a new answer that has not arrived yet. Only Jev uses it. */
    val askAgainAt: Long? = null,
    /** A restore left this game for Jev to look up, and the player has not confirmed the cost yet. */
    @ColumnInfo(defaultValue = "0") val isOnHold: Boolean = false,
)
