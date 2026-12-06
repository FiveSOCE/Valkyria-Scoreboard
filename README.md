# ValkyriaScoreboard

Central configurable in-game sidebar for Valkyria Factions.

## Downloads

Target: Paper 1.21.11–26.3. Java 21 baseline; Paper 26.3 requires Java 25.

[Modern release JAR](https://github.com/FiveSOCE/Valkyria-Scoreboard/releases/download/valkyria-modern-1.21.11-26.3/ValkyriaScoreboard_1.21.11-26.3.jar) becomes available after a successful [build and release](https://github.com/FiveSOCE/Valkyria-Scoreboard/actions).

## Commands

- /scoreboard (alias /sb): toggle personal sidebar; preference persists.
- /scoreboardadmin reload: reload layouts and refresh interval.

Permissions: valkyriascoreboard.use (default true), valkyriascoreboard.admin (operator).

## Configuration

Nine layouts: default, combat, duel, KOTH, outpost, event, territory, staff and roam. Highest priority matching condition wins. A layout has enabled, priority, condition, equals, title and lines (maximum 15). Legacy ampersand colours and PlaceholderAPI supported. Unresolved display tokens become N/A; unresolved conditions do not activate by default. Compact numbers: %compact: vault_eco_balance%.

Native combat tag and faction service lookups support combat_active, combat_seconds, combat_opponent, faction, power and territory_owner. Minecraft supplies kills, deaths, online and max_players. Other tokens need actual provider placeholders or future integration adapters; bundled placeholder names for these are integration targets, not guaranteed existing provider names. Roam is not yet built.

The sidebar writes to the player's existing private scoreboard when available; it avoids modifying shared main scoreboard teams. If the main board contains teams or another sidebar, it suspends rather than overriding them. Existing third-party sidebar is respected by default. Shared custom boards and live tab/nametag coexistence require staging verification.

## Status

Initial implementation. No live server testing yet. Full direct adapters for duel, KOTH, outpost, event, territory conditions, staff and roam are outstanding. Seasonal combat statistics and shared Core formatter integration remain outstanding.
