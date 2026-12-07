package me.leugim.com;

import com.cryptomorin.xseries.XMaterial;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class BedWarsPlugin extends JavaPlugin implements Listener {
    private final Map<String, Arena> arenas = new LinkedHashMap<String, Arena>();
    private final Map<UUID, Arena> players = new HashMap<UUID, Arena>();
    private final Map<UUID, Snapshot> snapshots = new HashMap<UUID, Snapshot>();
    private final Map<UUID, Long> respawning = new HashMap<UUID, Long>();

    private enum State { WAITING, COUNTDOWN, RUNNING, ENDING }
    private enum Team {
        RED("vermelho", ChatColor.RED, (short) 14), BLUE("azul", ChatColor.BLUE, (short) 11);
        final String id;
        final ChatColor color;
        final short wool;
        Team(String id, ChatColor color, short wool) { this.id = id; this.color = color; this.wool = wool; }
        static Team parse(String text) {
            for (Team team : values()) if (team.id.equalsIgnoreCase(text)) return team;
            return null;
        }
    }
    private static final class Arena {
        final String name;
        State state = State.WAITING;
        final Map<UUID, Team> members = new LinkedHashMap<UUID, Team>();
        final Set<UUID> eliminated = new HashSet<UUID>();
        final Map<Team, Boolean> beds = new HashMap<Team, Boolean>();
        final Map<String, BlockState> original = new LinkedHashMap<String, BlockState>();
        final Set<String> placed = new HashSet<String>();
        final Set<UUID> drops = new HashSet<UUID>();
        int timer;
        int elapsed;
        Arena(String name) { this.name = name; }
    }
    private static final class Snapshot {
        final Location location;
        final ItemStack[] contents;
        final ItemStack[] armor;
        final GameMode mode;
        final double health;
        final int food;
        final float exp;
        final int level;
        final List<PotionEffect> effects;
        Snapshot(Player p) {
            location = p.getLocation().clone(); contents = p.getInventory().getContents().clone();
            armor = p.getInventory().getArmorContents().clone(); mode = p.getGameMode();
            health = p.getHealth(); food = p.getFoodLevel(); exp = p.getExp(); level = p.getLevel();
            effects = new ArrayList<PotionEffect>(p.getActivePotionEffects());
        }
    }
    private static final class ShopHolder implements InventoryHolder {
        private Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }
    private static final class Offer {
        final String material, currency, name;
        final int amount, price;
        final short data;
        Offer(String material, int amount, short data, String currency, int price, String name) {
            this.material = material; this.amount = amount; this.data = data; this.currency = currency; this.price = price; this.name = name;
        }
    }
    private static final Offer[] OFFERS = {
        new Offer("WOOL", 16, (short) -1, "IRON_INGOT", 4, "La da equipe"),
        new Offer("SANDSTONE", 16, (short) 0, "IRON_INGOT", 12, "Arenito"),
        new Offer("OAK_PLANKS", 16, (short) 0, "GOLD_INGOT", 4, "Madeira"),
        new Offer("END_STONE", 12, (short) 0, "IRON_INGOT", 24, "Pedra do fim"),
        new Offer("STONE_SWORD", 1, (short) 0, "IRON_INGOT", 10, "Espada de pedra"),
        new Offer("IRON_SWORD", 1, (short) 0, "GOLD_INGOT", 7, "Espada de ferro"),
        new Offer("DIAMOND_SWORD", 1, (short) 0, "EMERALD", 4, "Espada de diamante"),
        new Offer("STONE_PICKAXE", 1, (short) 0, "IRON_INGOT", 10, "Picareta de pedra"),
        new Offer("IRON_PICKAXE", 1, (short) 0, "GOLD_INGOT", 6, "Picareta de ferro"),
        new Offer("SHEARS", 1, (short) 0, "IRON_INGOT", 20, "Tesoura"),
        new Offer("BOW", 1, (short) 0, "GOLD_INGOT", 12, "Arco"),
        new Offer("ARROW", 8, (short) 0, "GOLD_INGOT", 2, "Flechas"),
        new Offer("GOLDEN_APPLE", 1, (short) 0, "GOLD_INGOT", 3, "Maca dourada"),
        new Offer("CHAINMAIL_CHESTPLATE", 1, (short) 0, "IRON_INGOT", 40, "Peitoral de malha"),
        new Offer("IRON_CHESTPLATE", 1, (short) 0, "GOLD_INGOT", 12, "Peitoral de ferro"),
        new Offer("DIAMOND_CHESTPLATE", 1, (short) 0, "EMERALD", 6, "Peitoral de diamante")
    };

    @Override public void onEnable() {
        saveDefaultConfig();
        ConfigurationSection section = getConfig().getConfigurationSection("arenas");
        if (section != null) for (String name : section.getKeys(false)) arenas.put(name.toLowerCase(Locale.ROOT), new Arena(name));
        Bukkit.getPluginManager().registerEvents(this, this);
        new BukkitRunnable() { @Override public void run() { tick(); } }.runTaskTimer(this, 20L, 20L);
    }
    @Override public void onDisable() {
        for (Arena arena : arenas.values()) reset(arena);
    }
    private Material material(String name) { return XMaterial.matchXMaterial(name).map(XMaterial::parseMaterial).orElse(null); }
    private String prefix() { return ChatColor.GOLD + "[BedWars] " + ChatColor.RESET; }
    private void message(CommandSender sender, String text) { sender.sendMessage(prefix() + ChatColor.translateAlternateColorCodes('&', text)); }
    private String path(Arena a) { return "arenas." + a.name + "."; }
    private Location location(Arena a, String key) {
        String p = path(a) + key;
        String world = getConfig().getString(p + ".world");
        World w = world == null ? null : Bukkit.getWorld(world);
        if (w == null) return null;
        return new Location(w, getConfig().getDouble(p + ".x"), getConfig().getDouble(p + ".y"), getConfig().getDouble(p + ".z"), (float) getConfig().getDouble(p + ".yaw"), (float) getConfig().getDouble(p + ".pitch"));
    }
    private void saveLocation(Arena a, String key, Location l) {
        String p = path(a) + key;
        getConfig().set(p + ".world", l.getWorld().getName()); getConfig().set(p + ".x", l.getX());
        getConfig().set(p + ".y", l.getY()); getConfig().set(p + ".z", l.getZ());
        getConfig().set(p + ".yaw", l.getYaw()); getConfig().set(p + ".pitch", l.getPitch()); saveConfig();
    }
    private boolean inside(Arena a, Location l) {
        Location x = location(a, "pos1"), y = location(a, "pos2");
        return x != null && y != null && x.getWorld().equals(y.getWorld()) && x.getWorld().equals(l.getWorld())
            && l.getBlockX() >= Math.min(x.getBlockX(), y.getBlockX()) && l.getBlockX() <= Math.max(x.getBlockX(), y.getBlockX())
            && l.getBlockY() >= Math.min(x.getBlockY(), y.getBlockY()) && l.getBlockY() <= Math.max(x.getBlockY(), y.getBlockY())
            && l.getBlockZ() >= Math.min(x.getBlockZ(), y.getBlockZ()) && l.getBlockZ() <= Math.max(x.getBlockZ(), y.getBlockZ());
    }
    private boolean ready(Arena a) {
        Location p1 = location(a, "pos1"), p2 = location(a, "pos2"), lobby = location(a, "lobby");
        if (p1 == null || p2 == null || lobby == null || !p1.getWorld().equals(p2.getWorld())) return false;
        for (Team t : Team.values()) {
            Location spawn = location(a, t.id + ".spawn"), bed = location(a, t.id + ".bed"), gen = location(a, t.id + ".generator");
            if (spawn == null || bed == null || gen == null || !inside(a, spawn) || !inside(a, bed) || !inside(a, gen) || !isBed(bed.getBlock())) return false;
        }
        for (String gen : Arrays.asList("diamond", "emerald")) {
            Location l = location(a, "generator." + gen);
            if (l != null && !inside(a, l)) return false;
        }
        return true;
    }
    private boolean isBed(Block block) { return block.getType().name().contains("BED_BLOCK") || block.getType().name().equals("BED"); }
    private String key(Block b) { return b.getWorld().getName() + ":" + b.getX() + ":" + b.getY() + ":" + b.getZ(); }
    private void remember(Arena a, Block b) { if (!a.original.containsKey(key(b))) a.original.put(key(b), b.getState()); }
    private void broadcast(Arena a, String text) { for (UUID id : new ArrayList<UUID>(a.members.keySet())) { Player p = Bukkit.getPlayer(id); if (p != null) message(p, text); } }
    private int count(Arena a, Team t) { int n = 0; for (Team team : a.members.values()) if (team == t) n++; return n; }
    private int capacity() { return Math.max(1, getConfig().getInt("max-players-per-team", 4)); }
    private int minimum() { return Math.max(2, getConfig().getInt("min-players", 2)); }
    private boolean canStart(Arena a) { return a.members.size() >= minimum() && count(a, Team.RED) > 0 && count(a, Team.BLUE) > 0; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("ajuda")) {
            message(sender, "&e/bw listar, entrar <arena>, sair, time <vermelho|azul>, loja");
            if (sender.hasPermission("bedwars.admin")) {
                message(sender, "&e/bw criar <nome>, remover <nome>, set <arena> <lobby|pos1|pos2|spawn|cama|gerador> [time|diamante|esmeralda]");
                message(sender, "&e/bw iniciar <arena>, parar <arena>, info <arena>");
            }
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("listar")) {
            if (arenas.isEmpty()) message(sender, "&cNenhuma arena cadastrada.");
            for (Arena a : arenas.values()) message(sender, "&e" + a.name + " &7- " + a.state + " - " + a.members.size() + "/" + (capacity() * 2) + (ready(a) ? "" : " (incompleta)"));
            return true;
        }
        if (sub.equals("entrar") || sub.equals("sair") || sub.equals("time") || sub.equals("loja")) {
            if (!(sender instanceof Player)) { message(sender, "&cApenas jogadores."); return true; }
            Player p = (Player) sender;
            Arena a = players.get(p.getUniqueId());
            if (sub.equals("entrar")) {
                if (args.length < 2) { message(p, "&cUse /bw entrar <arena>."); return true; }
                Arena target = arenas.get(args[1].toLowerCase(Locale.ROOT));
                if (a != null) message(p, "&cSaia da partida atual primeiro.");
                else if (target == null || !ready(target)) message(p, "&cArena inexistente ou incompleta.");
                else if (target.state != State.WAITING && target.state != State.COUNTDOWN) message(p, "&cPartida em andamento.");
                else if (target.members.size() >= capacity() * 2) message(p, "&cArena cheia.");
                else join(p, target);
            } else if (a == null) message(p, "&cVoce nao esta em uma arena.");
            else if (sub.equals("sair")) leave(p, true);
            else if (sub.equals("loja")) {
                if (a.state != State.RUNNING || a.eliminated.contains(p.getUniqueId()) || respawning.containsKey(p.getUniqueId())) message(p, "&cA loja so pode ser usada durante a partida.");
                else openShop(p);
            } else if (a.state != State.WAITING && a.state != State.COUNTDOWN) message(p, "&cNao e possivel trocar de equipe agora.");
            else {
                Team team = args.length < 2 ? null : Team.parse(args[1]);
                if (team == null) message(p, "&cUse /bw time <vermelho|azul>.");
                else if (a.members.get(p.getUniqueId()) == team) message(p, "&cVoce ja esta nessa equipe.");
                else if (count(a, team) >= capacity()) message(p, "&cEquipe cheia.");
                else { a.members.put(p.getUniqueId(), team); broadcast(a, "&e" + p.getName() + " entrou no time " + team.color + team.id + "&e."); }
            }
            return true;
        }
        if (!sender.hasPermission("bedwars.admin")) { message(sender, "&cSem permissao."); return true; }
        if (args.length < 2) { message(sender, "&cInforme o nome da arena. Use /bw ajuda."); return true; }
        String name = args[1].toLowerCase(Locale.ROOT);
        Arena a = arenas.get(name);
        if (sub.equals("criar")) {
            if (!name.matches("[a-z0-9_-]{1,24}")) message(sender, "&cUse apenas letras, numeros, - e _, ate 24 caracteres.");
            else if (a != null) message(sender, "&cArena ja existe.");
            else { a = new Arena(name); arenas.put(name, a); getConfig().set(path(a) + "created", true); saveConfig(); message(sender, "&aArena criada. Configure-a com /bw set."); }
            return true;
        }
        if (a == null) { message(sender, "&cArena inexistente."); return true; }
        if (sub.equals("info")) {
            message(sender, "&e" + a.name + " - " + a.state + " - pronta: " + ready(a));
            for (String s : Arrays.asList("lobby", "pos1", "pos2", "vermelho.spawn", "vermelho.bed", "vermelho.generator", "azul.spawn", "azul.bed", "azul.generator", "generator.diamond", "generator.emerald")) message(sender, "&7" + s + ": " + (location(a, s) == null ? "&cnao definido" : "&adefinido"));
        } else if (sub.equals("remover")) {
            reset(a); arenas.remove(name); getConfig().set("arenas." + a.name, null); saveConfig(); message(sender, "&aArena removida.");
        } else if (sub.equals("parar")) {
            reset(a); message(sender, "&aArena reiniciada.");
        } else if (sub.equals("iniciar")) {
            if (a.state != State.WAITING && a.state != State.COUNTDOWN) message(sender, "&cPartida ja iniciada.");
            else if (!ready(a) || !canStart(a)) message(sender, "&cArena incompleta ou jogadores insuficientes nas duas equipes.");
            else { start(a); message(sender, "&aPartida iniciada."); }
        } else if (sub.equals("set")) {
            if (!(sender instanceof Player)) { message(sender, "&cApenas jogadores."); return true; }
            if (a.state != State.WAITING || !a.members.isEmpty()) { message(sender, "&cEsvazie a arena antes de configura-la."); return true; }
            if (args.length < 3) { message(sender, "&cUse /bw ajuda para ver os pontos."); return true; }
            Player p = (Player) sender;
            String type = args[2].toLowerCase(Locale.ROOT), setting = null;
            Location l = p.getLocation();
            if (type.equals("lobby") || type.equals("pos1") || type.equals("pos2")) setting = type;
            else if (args.length >= 4 && (type.equals("spawn") || type.equals("cama") || type.equals("gerador"))) {
                Team team = Team.parse(args[3]);
                if (team != null) setting = team.id + "." + (type.equals("spawn") ? "spawn" : type.equals("cama") ? "bed" : "generator");
                else if (type.equals("gerador") && (args[3].equalsIgnoreCase("diamante") || args[3].equalsIgnoreCase("esmeralda"))) setting = "generator." + (args[3].equalsIgnoreCase("diamante") ? "diamond" : "emerald");
                if (type.equals("cama") && setting != null) {
                    Block target = p.getTargetBlock((Set<Material>) null, 6);
                    if (!isBed(target)) { message(p, "&cOlhe para um bloco de cama a ate 6 blocos."); return true; }
                    l = target.getLocation();
                }
            }
            if (setting == null) message(p, "&cPonto invalido. Use /bw ajuda.");
            else { saveLocation(a, setting, l); message(p, "&aPonto " + setting + " salvo para " + a.name + "."); }
        } else message(sender, "&cComando desconhecido. Use /bw ajuda.");
        return true;
    }

    private void join(Player p, Arena a) {
        snapshots.put(p.getUniqueId(), new Snapshot(p));
        Team t = count(a, Team.RED) <= count(a, Team.BLUE) ? Team.RED : Team.BLUE;
        a.members.put(p.getUniqueId(), t); players.put(p.getUniqueId(), a);
        clearPlayer(p); p.setGameMode(GameMode.ADVENTURE); p.teleport(location(a, "lobby"));
        broadcast(a, "&e" + p.getName() + " entrou na arena (" + a.members.size() + "/" + capacity() * 2 + "). Time: " + t.color + t.id);
    }
    private void clearPlayer(Player p) {
        p.closeInventory(); p.getInventory().clear(); p.getInventory().setArmorContents(new ItemStack[4]);
        for (PotionEffect effect : p.getActivePotionEffects()) p.removePotionEffect(effect.getType());
        p.setHealth(Math.min(20.0, p.getMaxHealth())); p.setFoodLevel(20); p.setFireTicks(0); p.setExp(0); p.setLevel(0);
    }
    private void restore(Player p) {
        Snapshot s = snapshots.remove(p.getUniqueId());
        if (s == null) return;
        clearPlayer(p); p.setGameMode(s.mode); p.getInventory().setContents(s.contents); p.getInventory().setArmorContents(s.armor);
        p.setHealth(Math.min(s.health, p.getMaxHealth())); p.setFoodLevel(s.food); p.setExp(s.exp); p.setLevel(s.level);
        for (PotionEffect effect : s.effects) p.addPotionEffect(effect);
        p.teleport(s.location); p.updateInventory();
    }
    private void leave(Player p, boolean announce) {
        UUID id = p.getUniqueId(); Arena a = players.remove(id);
        if (a == null) return;
        a.members.remove(id); a.eliminated.remove(id); respawning.remove(id);
        restore(p);
        if (announce) { message(p, "&eVoce saiu da arena."); broadcast(a, "&e" + p.getName() + " saiu da arena."); }
        if (a.state == State.RUNNING) checkWin(a);
        else if (a.members.isEmpty() && a.state == State.ENDING) reset(a);
    }
    private void tick() {
        for (Arena a : arenas.values()) {
            if (a.state == State.WAITING && ready(a) && canStart(a)) {
                a.state = State.COUNTDOWN; a.timer = Math.max(1, getConfig().getInt("countdown-seconds", 30));
                broadcast(a, "&aPartida iniciando em " + a.timer + " segundos!");
            } else if (a.state == State.COUNTDOWN) {
                if (!ready(a) || !canStart(a)) { a.state = State.WAITING; broadcast(a, "&cContagem cancelada: jogadores insuficientes."); }
                else if (--a.timer <= 0) start(a);
                else if (a.timer <= 5 || a.timer % 10 == 0) broadcast(a, "&eIniciando em " + a.timer + " segundos.");
            } else if (a.state == State.RUNNING) {
                a.elapsed++;
                for (Team t : Team.values()) {
                    generate(a, location(a, t.id + ".generator"), "IRON_INGOT", "iron-seconds");
                    generate(a, location(a, t.id + ".generator"), "GOLD_INGOT", "gold-seconds");
                }
                generate(a, location(a, "generator.diamond"), "DIAMOND", "diamond-seconds");
                generate(a, location(a, "generator.emerald"), "EMERALD", "emerald-seconds");
                if (a.elapsed >= Math.max(1, getConfig().getInt("match-minutes", 30)) * 60) { broadcast(a, "&eTempo esgotado! Empate."); end(a); }
            } else if (a.state == State.ENDING && --a.timer <= 0) reset(a);
        }
    }
    private void generate(Arena a, Location l, String item, String interval) {
        if (l == null || a.elapsed % Math.max(1, getConfig().getInt("generators." + interval, 1)) != 0) return;
        Material m = material(item); if (m == null) return;
        int nearby = 0;
        for (Entity e : l.getWorld().getNearbyEntities(l, 2, 2, 2)) if (e instanceof Item) nearby += ((Item) e).getItemStack().getAmount();
        if (nearby >= Math.max(1, getConfig().getInt("generators.max-nearby-items", 32))) return;
        Item drop = l.getWorld().dropItem(l, new ItemStack(m)); drop.setVelocity(new Vector(0, 0, 0)); a.drops.add(drop.getUniqueId());
    }
    private void start(Arena a) {
        a.state = State.RUNNING; a.elapsed = 0; a.eliminated.clear();
        for (Team t : Team.values()) a.beds.put(t, true);
        for (UUID id : a.members.keySet()) {
            Player p = Bukkit.getPlayer(id); if (p == null) continue;
            clearPlayer(p); p.setGameMode(GameMode.SURVIVAL); p.teleport(location(a, a.members.get(id).id + ".spawn")); kit(p);
        }
        broadcast(a, "&aPartida iniciada! Proteja sua cama e destrua a inimiga. Use /bw loja.");
    }
    private void kit(Player p) {
        Material sword = material("WOODEN_SWORD"); if (sword != null) p.getInventory().addItem(new ItemStack(sword));
        for (String name : Arrays.asList("LEATHER_HELMET", "LEATHER_CHESTPLATE", "LEATHER_LEGGINGS", "LEATHER_BOOTS")) {
            Material m = material(name); if (m == null) continue;
            ItemStack item = new ItemStack(m);
            if (name.endsWith("HELMET")) p.getInventory().setHelmet(item);
            else if (name.endsWith("CHESTPLATE")) p.getInventory().setChestplate(item);
            else if (name.endsWith("LEGGINGS")) p.getInventory().setLeggings(item);
            else p.getInventory().setBoots(item);
        }
    }
    private void checkWin(Arena a) {
        if (a.state != State.RUNNING) return;
        Set<Team> alive = new HashSet<Team>();
        for (Map.Entry<UUID, Team> e : a.members.entrySet()) if (!a.eliminated.contains(e.getKey())) alive.add(e.getValue());
        if (alive.size() <= 1) {
            if (alive.isEmpty()) broadcast(a, "&ePartida encerrada sem vencedor.");
            else { Team winner = alive.iterator().next(); broadcast(a, "&aVitoria da equipe " + winner.color + winner.id + "&a!"); }
            end(a);
        }
    }
    private void end(Arena a) { a.state = State.ENDING; a.timer = 10; }
    private void reset(Arena a) {
        a.state = State.WAITING;
        for (UUID id : new ArrayList<UUID>(a.members.keySet())) {
            Player p = Bukkit.getPlayer(id); if (p != null) leave(p, false); else { players.remove(id); snapshots.remove(id); respawning.remove(id); }
        }
        a.members.clear(); a.eliminated.clear(); a.beds.clear();
        List<BlockState> states = new ArrayList<BlockState>(a.original.values());
        for (int i = states.size() - 1; i >= 0; i--) states.get(i).update(true, false);
        a.original.clear(); a.placed.clear();
        for (UUID id : a.drops) for (World w : Bukkit.getWorlds()) for (Entity e : w.getEntities()) if (e.getUniqueId().equals(id)) e.remove();
        a.drops.clear();
    }

    private void openShop(Player p) {
        ShopHolder holder = new ShopHolder(); holder.inventory = Bukkit.createInventory(holder, 27, ChatColor.DARK_GREEN + "Loja BedWars");
        for (int i = 0; i < OFFERS.length; i++) {
            Offer offer = OFFERS[i]; Material m = material(offer.material); if (m == null) continue;
            ItemStack icon = new ItemStack(m, offer.amount, offer.data < 0 ? (short) 0 : offer.data);
            ItemMeta meta = icon.getItemMeta(); meta.setDisplayName(ChatColor.YELLOW + offer.name);
            meta.setLore(Arrays.asList(ChatColor.GRAY + "Preco: " + offer.price + " " + offer.currency, ChatColor.GREEN + "Clique para comprar"));
            icon.setItemMeta(meta); holder.inventory.setItem(i, icon);
        }
        p.openInventory(holder.inventory);
    }
    private void buy(Player p, Arena a, Offer offer) {
        Material currency = material(offer.currency), product = material(offer.material);
        if (currency == null || product == null) { message(p, "&cItem indisponivel nesta versao."); return; }
        int total = 0; for (ItemStack stack : p.getInventory().getContents()) if (stack != null && stack.getType() == currency) total += stack.getAmount();
        if (total < offer.price) { message(p, "&cRecursos insuficientes: precisa de " + offer.price + " " + offer.currency + "."); return; }
        ItemStack result = new ItemStack(product, offer.amount, offer.data < 0 ? a.members.get(p.getUniqueId()).wool : offer.data);
        PlayerInventory inv = p.getInventory();
        ItemStack[] before = inv.getContents().clone();
        int left = offer.price;
        for (int i = 0; i < before.length && left > 0; i++) {
            ItemStack stack = inv.getItem(i); if (stack == null || stack.getType() != currency) continue;
            int take = Math.min(left, stack.getAmount()); left -= take;
            if (take == stack.getAmount()) inv.setItem(i, null); else { stack.setAmount(stack.getAmount() - take); inv.setItem(i, stack); }
        }
        if (!inv.addItem(result).isEmpty()) { inv.setContents(before); message(p, "&cInventario cheio."); return; }
        message(p, "&aComprou " + offer.name + "!");
    }
    @EventHandler public void onClick(InventoryClickEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof ShopHolder) {
            e.setCancelled(true);
            if (!(e.getWhoClicked() instanceof Player) || e.getRawSlot() < 0 || e.getRawSlot() >= OFFERS.length) return;
            Player p = (Player) e.getWhoClicked(); Arena a = players.get(p.getUniqueId());
            if (a != null && a.state == State.RUNNING && !a.eliminated.contains(p.getUniqueId()) && !respawning.containsKey(p.getUniqueId())) buy(p, a, OFFERS[e.getRawSlot()]);
        }
    }
    @EventHandler public void onDrag(InventoryDragEvent e) { if (e.getView().getTopInventory().getHolder() instanceof ShopHolder) e.setCancelled(true); }
    @EventHandler public void onQuit(PlayerQuitEvent e) { if (players.containsKey(e.getPlayer().getUniqueId())) leave(e.getPlayer(), true); }
    @EventHandler public void onPlace(BlockPlaceEvent e) {
        Arena a = players.get(e.getPlayer().getUniqueId());
        if (a == null) { for (Arena other : arenas.values()) if (inside(other, e.getBlock().getLocation()) && other.state != State.WAITING) { e.setCancelled(true); return; } return; }
        if (a.state != State.RUNNING || a.eliminated.contains(e.getPlayer().getUniqueId()) || respawning.containsKey(e.getPlayer().getUniqueId()) || !inside(a, e.getBlock().getLocation())) { e.setCancelled(true); return; }
        String k = key(e.getBlock()); if (!a.original.containsKey(k)) a.original.put(k, e.getBlockReplacedState()); a.placed.add(k);
    }
    @EventHandler public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer(); Arena a = players.get(p.getUniqueId());
        if (a == null) { for (Arena other : arenas.values()) if (inside(other, e.getBlock().getLocation()) && other.state != State.WAITING) { e.setCancelled(true); return; } return; }
        if (a.state != State.RUNNING || a.eliminated.contains(p.getUniqueId()) || respawning.containsKey(p.getUniqueId()) || !inside(a, e.getBlock().getLocation())) { e.setCancelled(true); return; }
        Block block = e.getBlock();
        for (Team t : Team.values()) {
            Location bed = location(a, t.id + ".bed");
            if (bed != null && isBed(block) && block.getWorld().equals(bed.getWorld()) && block.getY() == bed.getBlockY() && Math.abs(block.getX() - bed.getBlockX()) + Math.abs(block.getZ() - bed.getBlockZ()) <= 1) {
                e.setCancelled(true);
                if (a.members.get(p.getUniqueId()) == t) { message(p, "&cVoce nao pode destruir sua propria cama."); return; }
                if (!Boolean.TRUE.equals(a.beds.get(t))) return;
                a.beds.put(t, false);
                Block configured = bed.getBlock(); remember(a, configured);
                for (int[] d : new int[][] {{1,0},{-1,0},{0,1},{0,-1}}) { Block part = configured.getRelative(d[0], 0, d[1]); if (isBed(part)) { remember(a, part); part.setType(material("AIR")); } }
                configured.setType(material("AIR"));
                broadcast(a, "&cA cama da equipe " + t.color + t.id + " &cfoi destruida por " + p.getName() + "!"); return;
            }
        }
        if (!a.placed.remove(key(block))) e.setCancelled(true);
    }
    @EventHandler public void onExplode(EntityExplodeEvent e) {
        for (Arena a : arenas.values()) if (a.state != State.WAITING && inside(a, e.getLocation())) { e.blockList().clear(); return; }
    }
    @EventHandler public void onInteract(PlayerInteractEvent e) {
        Arena a = players.get(e.getPlayer().getUniqueId()); if (a == null) return;
        if (a.state != State.RUNNING || a.eliminated.contains(e.getPlayer().getUniqueId()) || respawning.containsKey(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }
    @EventHandler public void onDrop(PlayerDropItemEvent e) {
        Arena a = players.get(e.getPlayer().getUniqueId()); if (a == null) return;
        if (a.state != State.RUNNING || a.eliminated.contains(e.getPlayer().getUniqueId()) || respawning.containsKey(e.getPlayer().getUniqueId())) e.setCancelled(true);
        else a.drops.add(e.getItemDrop().getUniqueId());
    }
    @EventHandler public void onPickup(PlayerPickupItemEvent e) {
        Arena a = players.get(e.getPlayer().getUniqueId());
        if (a != null && (a.state != State.RUNNING || a.eliminated.contains(e.getPlayer().getUniqueId()) || respawning.containsKey(e.getPlayer().getUniqueId()))) e.setCancelled(true);
    }
    @EventHandler public void onFood(FoodLevelChangeEvent e) { if (e.getEntity() instanceof Player && players.containsKey(e.getEntity().getUniqueId())) e.setCancelled(true); }
    @EventHandler public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        Arena a = players.get(e.getEntity().getUniqueId());
        if (a != null && (a.state != State.RUNNING || a.eliminated.contains(e.getEntity().getUniqueId()) || respawning.containsKey(e.getEntity().getUniqueId()))) e.setCancelled(true);
    }
    @EventHandler public void onPvP(EntityDamageByEntityEvent e) {
        Player attacker = null;
        if (e.getDamager() instanceof Player) attacker = (Player) e.getDamager();
        else if (e.getDamager() instanceof org.bukkit.entity.Projectile) {
            Object shooter = ((org.bukkit.entity.Projectile) e.getDamager()).getShooter(); if (shooter instanceof Player) attacker = (Player) shooter;
        }
        if (!(e.getEntity() instanceof Player) || attacker == null) return;
        Arena a = players.get(attacker.getUniqueId()), b = players.get(e.getEntity().getUniqueId());
        if (a != null || b != null) {
            if (a == null || a != b || a.state != State.RUNNING || a.eliminated.contains(attacker.getUniqueId()) || respawning.containsKey(attacker.getUniqueId()) || a.members.get(attacker.getUniqueId()) == a.members.get(e.getEntity().getUniqueId())) e.setCancelled(true);
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST) public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity(); Arena a = players.get(p.getUniqueId()); if (a == null) return;
        e.getDrops().clear(); e.setDroppedExp(0); e.setDeathMessage(null);
        if (a.state != State.RUNNING) return;
        Team team = a.members.get(p.getUniqueId());
        if (!Boolean.TRUE.equals(a.beds.get(team))) { a.eliminated.add(p.getUniqueId()); broadcast(a, "&c" + p.getName() + " foi eliminado definitivamente!"); checkWin(a); }
        else { respawning.put(p.getUniqueId(), System.currentTimeMillis()); broadcast(a, "&e" + p.getName() + " morreu."); }
    }
    @EventHandler public void onRespawn(PlayerRespawnEvent e) {
        final Player p = e.getPlayer(); final UUID id = p.getUniqueId(); final Arena a = players.get(id); if (a == null) return;
        Location lobby = location(a, "lobby"); if (lobby != null) e.setRespawnLocation(lobby);
        Bukkit.getScheduler().runTask(this, new Runnable() { @Override public void run() {
            if (players.get(id) != a) return;
            clearPlayer(p); p.setGameMode(GameMode.SPECTATOR);
            if (a.eliminated.contains(id) || a.state != State.RUNNING) { message(p, "&7Voce esta assistindo a partida."); return; }
            final Long token = respawning.get(id); if (token == null) return;
            int delay = Math.max(1, getConfig().getInt("respawn-seconds", 5)); message(p, "&eVoce renasce em " + delay + " segundos.");
            Bukkit.getScheduler().runTaskLater(BedWarsPlugin.this, new Runnable() { @Override public void run() {
                if (!p.isOnline() || players.get(id) != a || a.state != State.RUNNING || !token.equals(respawning.get(id))) return;
                respawning.remove(id); p.setGameMode(GameMode.SURVIVAL); clearPlayer(p); p.teleport(location(a, a.members.get(id).id + ".spawn")); kit(p); message(p, "&aVoce renasceu!");
            } }, delay * 20L);
        } });
    }
}