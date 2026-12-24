package com.example.backlogium.domain

/** Where game tags come from. The player picks one, and sources are never mixed. */
enum class TagSource(
    /** The value that settings and the tag table store. */
    val key: String,
) {
    /** Game tags are turned off. */
    OFF("off"),

    /** Tags that Steam's players gave the game. */
    STEAM("steam"),

    /** Tags that Jev, an AI model, judged from the game's name and Store description. */
    JEV("jev"),
    ;

    companion object {
        /** An unset or unknown value means that the player has not chosen a source. */
        fun fromKey(key: String?): TagSource = entries.firstOrNull { it.key == key } ?: OFF
    }
}

/** One tag, such as Turn-Based. An [id] only means something within its own source. */
data class GameTag(
    val id: String,
    val label: String,
    /** Says how a game can be played, such as Co-op, and so nothing about how it was played. */
    val isParticipation: Boolean = false,
)

/**
 * A game's tags from the chosen source. A game without any [GameTags] has *unknown* tags, while one
 * whose lists are empty is known to have none.
 */
data class GameTags(
    val source: TagSource,
    /** The tags the source reported and the app uses, strongest first. */
    val reported: List<GameTag>,
    /** General tags that a reported one implies, such as Turn-Based for Turn-Based Tactics. */
    val implied: List<GameTag> = emptyList(),
    /** When the source last answered for this game. */
    val checkedAt: Long,
    /** What became of the player's latest request for a new answer. Only for [TagSource.JEV]. */
    val renewal: TagRenewal? = null,
) {
    /** Every tag that filters and comparisons count. */
    val matching: List<GameTag> get() = reported + implied
}

/** A new answer that the player asked Jev for. Until it arrives, the earlier one stays in use. */
enum class TagRenewal {
    WAITING,

    /** The request is over and brought nothing usable, so the tags have not changed. */
    NO_NEW_ANSWER,
}
