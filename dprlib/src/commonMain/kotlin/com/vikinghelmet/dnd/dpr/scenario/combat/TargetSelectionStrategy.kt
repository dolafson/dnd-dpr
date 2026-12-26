package com.vikinghelmet.dnd.dpr.scenario.combat

enum class TargetSelectionStrategy {
    onlyTarget,     // the opposing team has just one combatant that is not dead
    targetAttackingFriendWhoIsAlmostDead,
    targetWithHighDamageToAttacker,
    targetWithHighDamageToTeam,
    biggestTarget,
    easiestTarget,
    noTarget,
    closestTarget,
    ;
}