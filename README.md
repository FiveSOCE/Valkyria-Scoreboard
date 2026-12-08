# ValkyriaScoreboard

Central configurable in-game sidebar for Valkyria Factions.

## Downloads

Target: Paper 1.21.11–26.3. Java 21 baseline; Paper 26.3 requires Java 25.

[Modern release JAR](https://github.com/FiveSOCE/Valkyria-Scoreboard/releases/download/valkyria-modern-1.21.11-26.3/ValkyriaScoreboard_1.21.11-26.3.jar).

**Build status:** Source `5f45473` passed [CI run 47959783001](https://github.com/FiveSOCE/Valkyria-Scoreboard/actions/runs/47959783001); published asset SHA-256: `4d272eb6d7d04c53f6cd7dd2914cfd4df4d60a2675d87c385dedda7cb6c67681`.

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

## Sidebar and nametag stability hotfix — 8 December 2026

- Retains a private scoreboard per player and preserves the sidebar objective across layout changes and visibility toggles.
- Updates changed lines and team properties incrementally; prepares formatting before displaying new objectives or adding team entries.
- Caches last known rank and suffix metadata and attempts to resolve equipped ValkyriaTags suffixes through the Core service registry.
- Detects external scoreboard replacements, foreign teams and sidebar conflicts. External replacement triggers a ten-second ownership backoff; warnings are rate-limited to 30 seconds per player.
- Retains existing Ethereal and vanish visibility handling and does not overwrite foreign teams.

No new permissions or configuration settings are required. Stop the server, replace the old ValkyriaScoreboard JAR and restart. If flashing persists, inspect the console for `Scoreboard conflict for` messages. The build and release are confirmed; resolution of the live flickering symptom has not yet been established.
