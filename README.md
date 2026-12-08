# ValkyriaScoreboard

Central configurable in-game sidebar for Valkyria Factions.

## Downloads

Target: Paper 1.21.11–26.3. Java 21 baseline; Paper 26.3 requires Java 25.

[Modern release JAR](https://github.com/FiveSOCE/Valkyria-Scoreboard/releases/download/valkyria-modern-1.21.11-26.3/ValkyriaScoreboard_1.21.11-26.3.jar).

**Build status:** Source `37a793a` passed [CI run 47955732366](https://github.com/FiveSOCE/Valkyria-Scoreboard/actions/runs/47955732366); published asset SHA-256: `29d32ab005e4a6ee100c27b4d09a863a2dfb2072f1cc1a5f0f22ebd6abed01f2`.

## Commands

- /scoreboard (alias /sb): toggle personal sidebar; preference persists.
- /scoreboardadmin reload: reload layouts and refresh interval.

Permissions: valkyriascoreboard.use (default true), valkyriascoreboard.admin (operator).

## Configuration

Nine layouts: default, combat, duel, KOTH, outpost, event, territory, staff and roam. Highest priority matching condition wins. A layout has enabled, priority, condition, equals, title and lines (maximum 15). Legacy ampersand colours and PlaceholderAPI supported. Unresolved display tokens become N/A; unresolved conditions do not activate by default. Compact numbers: %compact: vault_eco_balance%.

Native lookups cover combat, faction territory, staff, seasons, roam, duels, outposts, events, Loot KOTH, Vault balance and LuckPerms metadata. Minecraft supplies kills and deaths. Persistent killstreaks increment on kills and reset on death, including combat logout settlement with the current CombatTag release. Loot KOTH displays the capturing faction, remaining time, location and status. PlaceholderAPI remains an optional fallback.

The sidebar writes to the player's existing private scoreboard when available; it avoids modifying shared main scoreboard teams. If the main board contains teams or another sidebar, it suspends rather than overriding them. Existing third-party sidebar is respected by default. Shared custom boards and live tab/nametag coexistence require staging verification.

## Nametags and integration

Private scoreboard teams use LuckPerms prefix/suffix and attempt to respect staff vanish and Ethereal faction relationship visibility. Foreign teams are not overwritten. Killstreaks are stored in killstreaks.yml. Install matching ValkyriaOutposts and ValkyriaCombatTag builds for native KOTH and logout streak support.
