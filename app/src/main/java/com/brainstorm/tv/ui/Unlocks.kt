package com.brainstorm.tv.ui

import com.brainstorm.engine.Achievement

/** The pictures anyone can pick. The ones after these in [Avatars] have to be earned. */
const val FREE_AVATARS = 13

private const val KNIGHT_NEEDS = 6

/** Whether a player who has [earned] these achievements may use this picture. */
fun avatarUnlocked(index: Int, earned: Set<String>): Boolean = when (Avatars.getOrNull(index)) {
    "tiger" -> Achievement.CHAMPION.id in earned
    "wizard" -> Achievement.FLAWLESS.id in earned
    "ghost" -> Achievement.ON_FIRE.id in earned
    "knight" -> earned.count { Achievement.byId(it) != null } >= KNIGHT_NEEDS
    else -> true
}

/** How to earn a picture that is still locked. */
fun avatarHint(index: Int): String = when (Avatars.getOrNull(index)) {
    "tiger" -> "Tiger: win a game"
    "wizard" -> "Wizard: get every question in a round right"
    "ghost" -> "Ghost: get five right in a row"
    "knight" -> "Knight: earn $KNIGHT_NEEDS achievements"
    else -> ""
}
