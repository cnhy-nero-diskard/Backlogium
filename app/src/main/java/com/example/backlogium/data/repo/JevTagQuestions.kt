package com.example.backlogium.data.repo

import com.example.backlogium.domain.GameTag

/** A tag that Jev can judge, and the yes-or-no question that decides it. */
data class JevTagQuestion(val id: String, val label: String, val question: String)

/**
 * What the app asks Jev about every game. The wording was checked on known games, see `tag-check.md`
 * in issue270-gametags-1. Raise [VERSION] with any change: it is saved with each answer.
 */
object JevTagQuestions {
    const val VERSION = 1

    /** Pinned, because a newer model could move answers across the line in [JevTagRules]. */
    const val MODEL = "jev-1.16.0"

    val all: List<JevTagQuestion> = listOf(
        JevTagQuestion("first_person", "First-Person", "Is this game mainly played from a first-person view?"),
        JevTagQuestion(
            "third_person", "Third Person",
            "Is this game mainly played from a third-person view that follows the character?",
        ),
        JevTagQuestion("top_down", "Top-Down", "Is this game mainly played from a top-down or isometric view?"),
        JevTagQuestion("side_view", "Side View", "Is this game mainly played from a side view, like a 2D platformer?"),
        JevTagQuestion("turn_based", "Turn-Based", "Is this game's combat or main play turn-based?"),
        JevTagQuestion(
            "real_time_strategy", "Real-Time Strategy",
            "Is this a strategy game where players command units or an empire in real time?",
        ),
        JevTagQuestion(
            "tactical", "Tactical",
            "Is planning and positioning a squad or units in battle a main part of this game?",
        ),
        JevTagQuestion("shooter", "Shooter", "Is this a shooter, where the player aims and fires in real time?"),
        JevTagQuestion("souls_like", "Souls-like", "Is this a Souls-like game?"),
        JevTagQuestion("stealth", "Stealth", "Is staying undetected a main part of this game?"),
        JevTagQuestion(
            "bullet_hell", "Bullet Hell",
            "Is dodging dense patterns of enemy projectiles a main part of this game?",
        ),
        JevTagQuestion("fighting", "Fighting", "Is this a fighting game built around matches between fighters?"),
        JevTagQuestion("card_game", "Card Game", "Is playing cards or building a deck a main part of this game?"),
        JevTagQuestion("tower_defense", "Tower Defense", "Is this a tower defense game?"),
        JevTagQuestion("puzzle", "Puzzle", "Is solving puzzles a main part of this game?"),
        JevTagQuestion("platformer", "Platformer", "Is jumping between platforms a main part of this game?"),
        JevTagQuestion("rhythm", "Rhythm", "Is acting in time with music a main part of this game?"),
        JevTagQuestion(
            "open_world", "Open World",
            "Is this an open-world game, where the player can roam one large world freely?",
        ),
        JevTagQuestion("sandbox", "Sandbox", "Is this a sandbox game, where players mostly set their own goals?"),
        JevTagQuestion("roguelike", "Roguelike", "Is this game a roguelike or roguelite?"),
        JevTagQuestion("metroidvania", "Metroidvania", "Is this a Metroidvania?"),
        JevTagQuestion(
            "survival", "Survival",
            "Is managing needs such as food, health or shelter to stay alive a main part of this game?",
        ),
        JevTagQuestion("crafting", "Crafting", "Is gathering materials and crafting items a main part of this game?"),
        JevTagQuestion(
            "base_building", "Base Building",
            "Is building and improving a base or settlement a main part of this game?",
        ),
        JevTagQuestion(
            "management", "Management",
            "Is running a city, business, colony or team a main part of this game?",
        ),
        JevTagQuestion("automation", "Automation", "Is building automated production a main part of this game?"),
        JevTagQuestion(
            "choices_matter", "Choices Matter",
            "Are story choices with lasting consequences a main feature of this game?",
        ),
        JevTagQuestion("story_rich", "Story Rich", "Is a detailed story one of the main reasons to play this game?"),
        JevTagQuestion("visual_novel", "Visual Novel", "Is this a visual novel?"),
        JevTagQuestion("mystery", "Mystery", "Is investigating a mystery a main part of this game?"),
        JevTagQuestion("comedy", "Comedy", "Is this game mainly meant to be funny?"),
        JevTagQuestion("horror", "Horror", "Is this a horror game?"),
        JevTagQuestion("fantasy", "Fantasy", "Is this game set in a fantasy world?"),
        JevTagQuestion("sci_fi", "Sci-fi", "Is this a science-fiction game?"),
        JevTagQuestion("post_apocalyptic", "Post-apocalyptic", "Is this game set after the collapse of civilization?"),
        JevTagQuestion("cyberpunk", "Cyberpunk", "Does this game have a cyberpunk setting?"),
        JevTagQuestion("space", "Space", "Is this game set mainly in space or about space travel?"),
        JevTagQuestion("zombies", "Zombies", "Are zombies a main part of this game?"),
        JevTagQuestion("historical", "Historical", "Is this game set in a real historical period?"),
        JevTagQuestion("war", "War", "Is war or military combat the main subject of this game?"),
        JevTagQuestion("crime", "Crime", "Is crime the main subject of this game?"),
        JevTagQuestion("anime", "Anime", "Does this game have an anime art style?"),
        JevTagQuestion("hand_drawn", "Hand-drawn", "Does this game have hand-drawn art?"),
    )

    /** What Jev is told about a game, worded as in the check. */
    fun state(name: String, description: String): String = "Game: $name\nStore description: $description"
}

/** Turns saved answers into tags when they are read, so changing a rule costs no new lookup. */
object JevTagRules {
    /** From 50%, the check let two wrong tags through. From 70% none, for two more misses. */
    const val MIN_PROBABILITY = 0.70

    /** The most certain tags first. */
    fun reported(answer: JevAnswer): List<GameTag> = JevTagQuestions.all
        .mapNotNull { question -> answer.probabilities[question.id]?.let { question to it } }
        .filter { (_, probability) -> probability >= MIN_PROBABILITY }
        .sortedByDescending { (_, probability) -> probability }
        .map { (question, _) -> GameTag(question.id, question.label) }
}
