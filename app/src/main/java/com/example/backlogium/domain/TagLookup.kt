package com.example.backlogium.domain

/** How a run of the tag lookup ended. */
enum class TagLookupResult(
    /** A temporary problem. The answers so far are saved, and a later run goes on from there. */
    val isTemporary: Boolean = false,
    /** Nothing more is asked until the player acts. The answers so far stay in use. */
    val needsPlayer: Boolean = false,
) {
    /** Every game that was due has an answer or a refusal. */
    FINISHED,

    /** The player turned tags off or chose the other source, so there is nothing left to do. */
    STOPPED,

    STEAM_UNREACHABLE(isTemporary = true),
    TYPESAFE_UNREACHABLE(isTemporary = true),

    /** TypeSafe no longer accepts the player's key. */
    KEY_REJECTED(needsPlayer = true),

    /** TypeSafe refuses requests for another reason, for example because the credit is used up. */
    REFUSED(needsPlayer = true),
}

/** What the background job is doing. */
sealed interface TagLookupWork {
    data object Idle : TagLookupWork

    /** Queued, for example until there is a connection or before another attempt. */
    data object Waiting : TagLookupWork

    /** [total] is 0 until the job knows how many games are due. */
    data class Running(val done: Int, val total: Int) : TagLookupWork
}

/** The chosen source and the state of its lookup. */
data class TagLookupStatus(
    val source: TagSource = TagSource.OFF,
    val work: TagLookupWork = TagLookupWork.Idle,
    /** Why the latest lookup did not finish, or null when it did. */
    val problem: TagLookupResult? = null,
    /** When the source last answered for a game or refused one. */
    val lastLookupAt: Long? = null,
    /** A restore left games for Jev to look up, and the player has not confirmed what they cost. */
    val isOnHold: Boolean = false,
) {
    /** No lookup starts until the player acts on the Game tags page. */
    val needsPlayer: Boolean get() = isOnHold || problem?.needsPlayer == true
}
