package com.example.backlogium.domain

import com.example.backlogium.gamification.Gamification
import com.example.backlogium.gamification.RuleConfig
import com.example.backlogium.gamification.XpState

/**
 * The Backlogium level for [totalXp] under [config], exactly as every surface presents it.
 *
 * Same ceiling GamificationUpdater recomputes under: a legacy above-ceiling levelBase bypasses
 * Settings validation, so the raw persisted config cannot reach the engine here
 * (auditfix-session-ledger-integrity, #114). One helper keeps Home and the player profile from
 * each carrying their own copy of that coercion.
 */
fun backlogiumLevelState(totalXp: Long, config: RuleConfig): XpState =
    Gamification.levelState(totalXp, config.coercedToSafeCeilings())
