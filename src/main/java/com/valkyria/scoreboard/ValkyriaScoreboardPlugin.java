package com.valkyria.scoreboard;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.*;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.util.*;
import java.util.regex.*;
import java.math.*;

public final class ValkyriaScoreboardPlugin extends JavaPlugin implements Listener, CommandExecutor {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();
    private static final Pattern TOKEN = Pattern.compile("%([^%]+)%");
    private final Map<UUID, Sidebar> views = new HashMap<>();
    private final Map<UUID, Boolean> preferences = new HashMap<>();
    private List<Layout> layouts = List.of();
    private BukkitTask task;
    private final Map<UUID,Scoreboard> nameBoards=new HashMap<>();
    private final Map<UUID,Map<UUID,String>> nameTeams=new HashMap<>();
    private File preferenceFile;
    private File streakFile;
    private final Map<UUID,Integer> streaks=new HashMap<>();
    private void saveStreaks(){
        YamlConfiguration data=new YamlConfiguration();
        streaks.forEach((id,count)->data.set(id.toString(),count));
        try{data.save(streakFile);}catch(java.io.IOException e){getLogger().warning("Killstreak save failed: "+e.getMessage());}
    }
    public void recordOfflineCombatDeath(UUID victim,UUID killer){
        streaks.remove(victim);
        if(killer!=null&&!killer.equals(victim))streaks.merge(killer,1,Integer::sum);
        saveStreaks();
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void onDeath(org.bukkit.event.entity.PlayerDeathEvent event){
        Player victim=event.getEntity(),killer=victim.getKiller();
        recordOfflineCombatDeath(victim.getUniqueId(),killer==null?null:killer.getUniqueId());
    }

    private record Layout(String id, int priority, String condition, String expected, String title, List<String> lines) {}
    private static final class Sidebar {
        Scoreboard board;
        Objective objective;
        Component title;
        final Map<Integer, Component> lines = new HashMap<>();
        Sidebar(Scoreboard board, Objective objective) { this.board = board; this.objective = objective; }
    }

    @Override public void onEnable() {
        saveDefaultConfig();
        preferenceFile = new File(getDataFolder(), "preferences.yml");
        streakFile=new File(getDataFolder(),"killstreaks.yml");
        YamlConfiguration streakData=YamlConfiguration.loadConfiguration(streakFile);
        for(String id:streakData.getKeys(false))try{streaks.put(UUID.fromString(id),Math.max(0,streakData.getInt(id)));}catch(IllegalArgumentException ignored){}
        YamlConfiguration data = YamlConfiguration.loadConfiguration(preferenceFile);
        for (String id : data.getKeys(false)) {
            try { preferences.put(UUID.fromString(id), data.getBoolean(id)); }
            catch (IllegalArgumentException ignored) {}
        }
        Objects.requireNonNull(getCommand("scoreboard")).setExecutor(this);
        Objects.requireNonNull(getCommand("scoreboardadmin")).setExecutor(this);
        getServer().getPluginManager().registerEvents(this, this);
        configure();
    }

    private void configure() {
        List<Layout> next = new ArrayList<>();
        var root = getConfig().getConfigurationSection("layouts");
        if (root != null) for (String id : root.getKeys(false)) {
            var s = root.getConfigurationSection(id);
            if (s == null || !s.getBoolean("enabled", true)) continue;
            next.add(new Layout(id, s.getInt("priority"), s.getString("condition", ""), s.getString("equals", "true"),
                s.getString("title", "&5&lVALKYRIA"), List.copyOf(s.getStringList("lines").stream().limit(15).toList())));
        }
        next.sort(Comparator.comparingInt(Layout::priority).reversed().thenComparing(Layout::id));
        layouts = List.copyOf(next);
        if (task != null) task.cancel();
        task = getServer().getScheduler().runTaskTimer(this, this::tick, 1L, Math.max(5L, getConfig().getLong("refresh-ticks",20)));
    }

    @Override public void onDisable() {
        if (task != null) task.cancel();
        for (Player p : Bukkit.getOnlinePlayers()) { remove(p); clearNames(p.getUniqueId()); }
        savePreferences();saveStreaks();
    }

    private void savePreferences() {
        if (preferenceFile == null) return;
        YamlConfiguration data = new YamlConfiguration();
        preferences.forEach((id, visible) -> data.set(id.toString(), visible));
        try {
            java.nio.file.Path path = preferenceFile.toPath();
            java.nio.file.Files.createDirectories(path.getParent());
            java.nio.file.Path temp = java.nio.file.Files.createTempFile(path.getParent(), "preferences", ".tmp");
            try {
                data.save(temp.toFile());
                java.nio.file.Files.move(temp,path,java.nio.file.StandardCopyOption.REPLACE_EXISTING,java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } finally { java.nio.file.Files.deleteIfExists(temp); }
        } catch (java.io.IOException ex) { getLogger().warning("Could not save preferences: " + ex.getMessage()); }
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("scoreboardadmin")) {
            if (!sender.hasPermission("valkyriascoreboard.admin")) return true;
            if (args.length != 1 || !args[0].equalsIgnoreCase("reload")) return false;
            reloadConfig(); configure();
            sender.sendMessage(LEGACY.deserialize(getConfig().getString("messages.reloaded","&aReloaded.")));
            return true;
        }
        if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
        if (!p.hasPermission("valkyriascoreboard.use")) return true;
        boolean enabled = !visible(p);
        preferences.put(p.getUniqueId(), enabled);
        savePreferences();
        if (!enabled) remove(p); else update(p);
        p.sendMessage(LEGACY.deserialize(getConfig().getString("messages."+(enabled?"enabled":"disabled"), enabled?"&aEnabled.":"&cDisabled.")));
        return true;
    }

    private boolean visible(Player p) { return preferences.getOrDefault(p.getUniqueId(),getConfig().getBoolean("default-visible",true)); }
    @EventHandler public void quit(PlayerQuitEvent event) { remove(event.getPlayer()); clearNames(event.getPlayer().getUniqueId()); }
    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            try { update(p); updateNames(p); } catch (RuntimeException ex) { remove(p); getLogger().warning("Sidebar update failed: "+ex.getMessage()); }
        }
    }

    private void clearNames(UUID id) {
        Scoreboard board=nameBoards.remove(id);
        Map<UUID,String> owned=nameTeams.remove(id);
        if(board!=null&&owned!=null)for(String name:owned.values()){
            Team team=board.getTeam(name);if(team!=null)team.unregister();
        }
    }
    private void updateNames(Player viewer) {
        UUID id=viewer.getUniqueId();
        if(!getConfig().getBoolean("nametags.enabled",true)){clearNames(id);return;}
        Scoreboard board=viewer.getScoreboard();
        if(board==Bukkit.getScoreboardManager().getMainScoreboard()){
            if(!board.getTeams().isEmpty()||!board.getObjectives().isEmpty()){clearNames(id);return;}
            board=Bukkit.getScoreboardManager().getNewScoreboard();viewer.setScoreboard(board);
        }
        for(Player other:Bukkit.getOnlinePlayers())if(!other.equals(viewer)&&other.getScoreboard()==board){clearNames(id);return;}
        if(nameBoards.get(id)!=board){clearNames(id);nameBoards.put(id,board);}
        Map<UUID,String> owned=nameTeams.computeIfAbsent(id,k->new HashMap<>());
        Set<UUID> present=new HashSet<>();
        for(Player target:Bukkit.getOnlinePlayers()){
            UUID tid=target.getUniqueId();present.add(tid);
            String entry=target.getName();
            String name=owned.get(tid);
            Team team=name==null?null:board.getTeam(name);
            Team existing=board.getEntryTeam(entry);
            if(existing!=null&&existing!=team){if(team!=null)team.unregister();owned.remove(tid);continue;}
            if(team==null){
                name="vn"+tid.toString().replace("-","").substring(0,12);
                if(board.getTeam(name)!=null)continue;
                team=board.registerNewTeam(name);team.addEntry(entry);owned.put(tid,name);
            }
            String prefix=metadata(target,"getPrefix"),suffix=metadata(target,"getSuffix");
            Component before=LEGACY.deserialize(prefix.replace('§','&'));
            Component after=LEGACY.deserialize(suffix.replace('§','&'));
            if(!before.equals(team.prefix()))team.prefix(before);
            if(!after.equals(team.suffix()))team.suffix(after);
            boolean ethereal=Boolean.TRUE.equals(pluginCall("ValkyriaEnchantments","etherealActive",target));
            boolean visible=viewer.canSee(target);
            if(ethereal){
                String relationship=Objects.toString(service("com.mira.factions.api.MiraFactionsApi","relation",new Class<?>[]{UUID.class,UUID.class},id,tid),"UNKNOWN");
                boolean allowed=id.equals(tid)||Set.of("MEMBER","OWN","ALLY","SAME","FACTION").contains(relationship);
                visible &= allowed;
            }
            Team.OptionStatus status=visible?Team.OptionStatus.ALWAYS:Team.OptionStatus.NEVER;
            if(team.getOption(Team.Option.NAME_TAG_VISIBILITY)!=status)team.setOption(Team.Option.NAME_TAG_VISIBILITY,status);
            team.setCanSeeFriendlyInvisibles(false);
        }
        var iterator=owned.entrySet().iterator();
        while(iterator.hasNext()){var e=iterator.next();if(!present.contains(e.getKey())){Team team=board.getTeam(e.getValue());if(team!=null)team.unregister();iterator.remove();}}
    }
    private String metadata(Player p,String method){
        Object manager=service("net.luckperms.api.LuckPerms","getUserManager",new Class<?>[]{});
        Object user=record(manager,"getUser",new Class<?>[]{UUID.class},p.getUniqueId());
        Object data=record(user,"getCachedData");Object meta=record(data,"getMetaData");
        Object result=record(meta,method);
        if(result!=null)return result.toString();
        String token=method.equals("getPrefix")?"luckperms_prefix":"luckperms_suffix";
        String fallback=external(p,token);return fallback==null||fallback.equals("%"+token+"%")?"":fallback;
    }
    private void remove(Player p) {
        Sidebar old = views.remove(p.getUniqueId());
        if (old != null && old.objective.getScoreboard() != null) old.objective.unregister();
    }

    private void update(Player p) {
        if (!getConfig().getBoolean("enabled",true) || !visible(p) || !p.hasPermission("valkyriascoreboard.use")) { remove(p); return; }
        Map<String,String> cache = new HashMap<>();
        Layout selected = null;
        for (Layout l : layouts) {
            if ((!l.id.equals("default") && !l.condition.isBlank() && render(p,l.condition,cache,false).equalsIgnoreCase(l.expected))) { selected=l; break; }
        }
        if (selected == null) selected = layouts.stream().filter(l -> l.id.equals("default")).findFirst().orElse(null);
        if (selected == null) { remove(p); return; }
        Scoreboard board = p.getScoreboard();
        for (Player other : Bukkit.getOnlinePlayers()) if (!other.equals(p) && other.getScoreboard() == board && board != Bukkit.getScoreboardManager().getMainScoreboard()) { remove(p); return; }
        // Main board is shared by everyone; never write personal data into it.
        // Only create a per-player board when there is no shared team state to preserve.
        if (board == Bukkit.getScoreboardManager().getMainScoreboard()) {
            if (!board.getTeams().isEmpty() || !board.getObjectives().isEmpty()) { remove(p); return; }
            board = Bukkit.getScoreboardManager().getNewScoreboard();
            p.setScoreboard(board);
        }
        Sidebar view = views.get(p.getUniqueId());
        if (view != null && (view.board != board || view.objective.getScoreboard()==null)) { remove(p); view=null; }
        Objective existing = board.getObjective(DisplaySlot.SIDEBAR);
        if (existing != null && (view == null || existing != view.objective)) {
            if (getConfig().getBoolean("respect-existing-sidebar",true)) { remove(p); return; }
            // Do not unregister another plugin's objective.
        }
        if (view == null) {
            String name = "vs"+p.getUniqueId().toString().replace("-","").substring(0,12);
            if (board.getObjective(name)!=null) return;
            Objective obj = board.registerNewObjective(name, Criteria.DUMMY, Component.empty());
            view = new Sidebar(board,obj);
            views.put(p.getUniqueId(),view);
        }
        if (view.objective.getDisplaySlot()!=DisplaySlot.SIDEBAR) view.objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        Component title = LEGACY.deserialize(render(p,selected.title,cache,true));
        if (!title.equals(view.title)) { view.objective.displayName(title); view.title=title; }
        for (int i=0;i<15;i++) {
            String key = ChatColor.COLOR_CHAR + Integer.toHexString(i);
            if (i>=selected.lines.size()) {
                if (view.lines.remove(i)!=null) view.objective.getScore(key).resetScore();
                continue;
            }
            Component line = LEGACY.deserialize(render(p,selected.lines.get(i),cache,true));
            if (!line.equals(view.lines.get(i))) {
                Score score = view.objective.getScore(key);
                score.setScore(15-i);
                score.customName(line);
                score.numberFormat(io.papermc.paper.scoreboard.numbers.NumberFormat.blank());
                view.lines.put(i,line);
            }
        }
    }

    private String render(Player p,String raw,Map<String,String> cache,boolean display) {
        Matcher m = TOKEN.matcher(raw);
        StringBuilder out = new StringBuilder();
        while(m.find()) {
            String token=m.group(1).trim();
            String value=cache.computeIfAbsent(token,k->resolve(p,k));
            m.appendReplacement(out,Matcher.quoteReplacement(value==null || value.equals("%"+token+"%") ? (display?"N/A":"") : value));
        }
        m.appendTail(out);
        return out.toString();
    }

    private String resolve(Player p,String token) {
        if(token.startsWith("compact:")) {
            String value=resolve(p,token.substring(8).trim());
            try { return compact(Double.parseDouble(value)); } catch(RuntimeException ex) { return "N/A"; }
        }
        return switch(token) {
            case "online" -> Long.toString(Bukkit.getOnlinePlayers().stream().filter(p::canSee).count());
            case "max_players" -> Integer.toString(Bukkit.getMaxPlayers());
            case "vault_rank" -> rank(p);
            case "vault_eco_balance" -> balance(p);
            case "killstreak" -> Integer.toString(streaks.getOrDefault(p.getUniqueId(),0));
            case "koth_active","koth_faction","koth_remaining","koth_status","koth_location" -> koth(p,token);
            case "kills" -> Integer.toString(p.getStatistic(Statistic.PLAYER_KILLS));
            case "deaths" -> Integer.toString(p.getStatistic(Statistic.DEATHS));
            case "player" -> p.getName();
            case "combat_active" -> Objects.toString(service("com.mira.combattag.api.CombatTagApi","inCombat",new Class<?>[]{UUID.class},p.getUniqueId()),"false");
            case "combat_seconds" -> { Object d=service("com.mira.combattag.api.CombatTagApi","remaining",new Class<?>[]{UUID.class},p.getUniqueId()); yield d instanceof java.time.Duration duration ? Long.toString(Math.max(0,duration.toSeconds())) : "N/A"; }
            case "combat_opponent" -> { Object o=service("com.mira.combattag.api.CombatTagApi","opponent",new Class<?>[]{UUID.class},p.getUniqueId()); yield o instanceof Optional<?> opt && opt.orElse(null) instanceof UUID id ? Objects.toString(Bukkit.getOfflinePlayer(id).getName(),"Unknown") : "N/A"; }
            case "faction" -> optional(service("com.mira.factions.api.MiraFactionsApi","factionName",new Class<?>[]{UUID.class},p.getUniqueId()));
            case "power" -> Objects.toString(service("com.mira.factions.api.MiraFactionsApi","playerPower",new Class<?>[]{UUID.class},p.getUniqueId()),"N/A");
            case "territory_owner" -> optional(service("com.mira.factions.api.MiraFactionsApi","territoryFaction",new Class<?>[]{Location.class},p.getLocation()));
            case "pearl_cooldown" -> cooldown(p,Material.ENDER_PEARL);
            case "apple_cooldown" -> cooldown(p,Material.GOLDEN_APPLE);
            case "staff_active" -> Objects.toString(service("gg.mira.staff.MiraStaffPlugin$StaffApi","isStaffMode",new Class<?>[]{UUID.class},p.getUniqueId()),"false");
            case "staff_vanished" -> Objects.toString(service("gg.mira.staff.MiraStaffPlugin$StaffApi","isVanished",new Class<?>[]{UUID.class},p.getUniqueId()),"N/A");
            case "enemy_territory" -> Boolean.toString(Set.of("NEUTRAL","ENEMY").contains(Objects.toString(service("com.mira.factions.api.MiraFactionsApi","flightTerritory",new Class<?>[]{Player.class,Location.class},p,p.getLocation()),"")));
            case "territory_status" -> territoryStatus(p);
            case "valkyriaseasons_current_name" -> Objects.toString(record(unwrap(service("com.mira.seasons.MiraSeasonsPlugin$MiraSeasonsApi","current",new Class<?>[]{})),"name"),"No active season");
            case "roam_active" -> Objects.toString(pluginCall("ValkyriaRoam","isRoaming",p),"false");
            case "roam_distance" -> { Object v=pluginCall("ValkyriaRoam","roamDistance",p); yield v instanceof Number n ? Long.toString(Math.round(n.doubleValue())):"N/A"; }
            case "roam_limit" -> Objects.toString(pluginCall("ValkyriaRoam","roamLimit",p),"N/A");
            case "duel_active","duel_opponent","duel_duration","duel_kit" -> { Object v=pluginCall("ValkyriaDuels","scoreboardSnapshot",p); yield v instanceof Map<?,?> map ? Objects.toString(map.get(token),"N/A"):external(p,token); }
            case "outpost_active","outpost_owner","outpost_progress" -> outpost(p,token);
            case "event_active","event_name","event_remaining" -> event(p,token);
            default -> external(p,token);
        };
    }
    private String rank(Player p) {
        Object userManager=service("net.luckperms.api.LuckPerms","getUserManager",new Class<?>[]{});
        Object user=record(userManager,"getUser",new Class<?>[]{UUID.class},p.getUniqueId());
        Object rank=record(user,"getPrimaryGroup");
        return rank==null?external(p,"vault_rank"):rank.toString();
    }
    private String balance(Player p) {
        Object amount=service("net.milkbowl.vault.economy.Economy","getBalance",new Class<?>[]{OfflinePlayer.class},p);
        return amount instanceof Number n?Double.toString(n.doubleValue()):external(p,"vault_eco_balance");
    }
    private String cooldown(Player p,Material material) {
        int ticks=p.getCooldown(material);return ticks<=0?"Ready":((ticks+19)/20)+"s";
    }
    private Object unwrap(Object value) { return value instanceof Optional<?> opt?opt.orElse(null):value; }
    private Object record(Object value,String method,Class<?>[] types,Object... args) {
        if(value==null)return null;
        try{var m=value.getClass().getMethod(method,types); if(!m.canAccess(value)&&!m.trySetAccessible())return null; return m.invoke(value,args); }
        catch(ReflectiveOperationException|RuntimeException ex){return null;}
    }
    private Object record(Object value,String method) { return record(value,method,new Class<?>[]{}); }
    private Object pluginCall(String name,String method,Player p) {
        var plugin=Bukkit.getPluginManager().getPlugin(name);
        return plugin!=null&&plugin.isEnabled()?record(plugin,method,new Class<?>[]{UUID.class},p.getUniqueId()):null;
    }
    private String territoryStatus(Player p) {
        // The existing API exposes relationship, not a faction ID by territory.
        return Objects.toString(service("com.mira.factions.api.MiraFactionsApi","flightTerritory",new Class<?>[]{Player.class,Location.class},p,p.getLocation()),"N/A");
    }
    private String koth(Player p,String token){
        String api="gg.mira.outposts.MiraOutpostsPlugin$OutpostsApi";
        Object all=service(api,"outposts",new Class<?>[]{});
        if(all instanceof Collection<?> items)for(Object item:items){
            if(!"loot".equalsIgnoreCase(Objects.toString(record(item,"channel"),""))||!Boolean.TRUE.equals(record(item,"running"))||!Boolean.TRUE.equals(record(item,"contains",new Class<?>[]{Location.class},p.getLocation())))continue;
            String id=Objects.toString(record(item,"id"),"");
            Object capture=unwrap(service(api,"capture",new Class<?>[]{String.class},id));
            Object elapsed=record(capture,"seconds"),required=record(item,"captureSeconds");
            return switch(token){
                case "koth_active" -> "true";
                case "koth_faction" -> Objects.toString(record(capture,"factionName"),"None");
                case "koth_remaining" -> required instanceof Number n ? Math.max(0,n.intValue()-(elapsed instanceof Number e?e.intValue():0))+"s":"N/A";
                case "koth_status" -> capture!=null?"Capturing":record(item,"ownerId")!=null?"Controlled":"Waiting";
                case "koth_location" -> id;
                default -> "N/A";
            };
        }
        String fallback=external(p,token);
        return token.equals("koth_active")&&fallback.equals("%"+token+"%")?"false":fallback;
    }
    private String outpost(Player p,String token) {
        String api="gg.mira.outposts.MiraOutpostsPlugin$OutpostsApi";
        Object all=service(api,"outposts",new Class<?>[]{});
        if(all instanceof Collection<?> items) for(Object item:items) {
            if(!Boolean.TRUE.equals(record(item,"running"))||!Boolean.TRUE.equals(record(item,"contains",new Class<?>[]{Location.class},p.getLocation())))continue;
            if(token.equals("outpost_active"))return "true";
            if(token.equals("outpost_owner"))return Objects.toString(record(item,"ownerName"),"Unclaimed");
            Object capture=unwrap(service(api,"capture",new Class<?>[]{String.class},Objects.toString(record(item,"id"),"")));
            Object progress=record(capture,"progress");
            return progress instanceof Number n?Math.round(n.doubleValue()*100)+"%":"0%";
        }
        return token.equals("outpost_active")?"false":"N/A";
    }
    private String event(Player p,String token) {
        // Events API has global schedules, no per-player participation. Use an explicit world opt-in.
        if(!getConfig().getStringList("event-worlds").contains(p.getWorld().getName()))return token.equals("event_active")?"false":"N/A";
        String api="com.mira.events.api.MiraEventsApi";
        Object active=service(api,"activeEventIds",new Class<?>[]{});
        if(active instanceof Set<?> ids&&!ids.isEmpty()) {
            String id=ids.stream().map(Object::toString).sorted().findFirst().orElse("");
            if(token.equals("event_active"))return "true";
            if(token.equals("event_name"))return Objects.toString(unwrap(service(api,"displayName",new Class<?>[]{String.class},id)),id);
            Object until=service(api,"activeUntil",new Class<?>[]{String.class},id);
            if(until instanceof OptionalLong time&&time.isPresent())return Math.max(0,(time.getAsLong()-System.currentTimeMillis()+999)/1000)+"s";
        }
        return token.equals("event_active")?"false":"N/A";
    }
    private String optional(Object value) {
        return value instanceof Optional<?> o ? Objects.toString(o.orElse(null),"None") : "N/A";
    }
    private Object service(String type,String method,Class<?>[] params,Object... args) {
        try {
            for (Class<?> api : Bukkit.getServicesManager().getKnownServices()) {
                if (!api.getName().equals(type)) continue;
                var reg = Bukkit.getServicesManager().getRegistration(api);
                if (reg != null && reg.getPlugin().isEnabled()) return api.getMethod(method,params).invoke(reg.getProvider(),args);
            }
        } catch (ReflectiveOperationException | RuntimeException ex) { return null; }
        return null;
    }
    private String external(Player p,String token) {
        if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) return "%"+token+"%";
        return me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(p,"%"+token+"%");
    }
    static String compact(double value) {
        if (!Double.isFinite(value)) return "N/A";
        BigDecimal n=BigDecimal.valueOf(value); int i=0;
        String[] suffix={"","K","M","B","T"};
        while(n.abs().compareTo(BigDecimal.valueOf(1000))>=0 && i<suffix.length-1) { n=n.movePointLeft(3);i++; }
        n=n.setScale(2,RoundingMode.HALF_UP);
        if(n.abs().compareTo(BigDecimal.valueOf(1000))>=0 && i<suffix.length-1) { n=n.movePointLeft(3).setScale(2,RoundingMode.HALF_UP);i++; }
        return n.stripTrailingZeros().toPlainString()+suffix[i];
    }
}
