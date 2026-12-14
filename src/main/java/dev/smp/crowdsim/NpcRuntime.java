package dev.smp.crowdsim;

import dev.smp.crowdsim.scene.Acting;
import dev.smp.crowdsim.net.ActorLoadoutPackets;
import dev.smp.crowdsim.ai.ActorSpatialGrid;
import dev.smp.crowdsim.world.ChunkCollisionListener;
import dev.smp.crowdsim.world.CollisionWorldCache;
import dev.smp.crowdsim.combat.CombatGenomeRules;
import dev.smp.crowdsim.combat.CombatHitRules;
import dev.smp.crowdsim.combat.CombatRules;
import dev.smp.crowdsim.combat.CreeperTech;
import dev.smp.crowdsim.state.CrowdArena;
import dev.smp.crowdsim.state.CrowdSpawner;
import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.combat.DamageKind;
import dev.smp.crowdsim.combat.DeathMessages;
import dev.smp.crowdsim.combat.DeathRules;
import dev.smp.crowdsim.world.EnvironmentRules;
import dev.smp.crowdsim.world.EnvironmentSampler;
import dev.smp.crowdsim.state.Explain;
import dev.smp.crowdsim.state.GenomeTraits;
import dev.smp.crowdsim.world.Ground;
import dev.smp.crowdsim.world.GroundLootIndex;
import dev.smp.crowdsim.combat.HazardRules;
import dev.smp.crowdsim.net.HitDebugState;
import dev.smp.crowdsim.ai.HumanMovementKernel;
import dev.smp.crowdsim.kit.ItemKinds;
import dev.smp.crowdsim.kit.KitImport;
import dev.smp.crowdsim.kit.KitYamlStore;
import dev.smp.crowdsim.combat.KnockbackRules;
import dev.smp.crowdsim.director.Leaderboard;
import dev.smp.crowdsim.kit.LoadoutRegistry;
import dev.smp.crowdsim.ai.LootScavengingRules;
import dev.smp.crowdsim.net.MpscHitQueue;
import dev.smp.crowdsim.state.NameRegistry;
import dev.smp.crowdsim.net.NativeHitDeduplicator;
import dev.smp.crowdsim.net.NativeNpcHitRouter;
import dev.smp.crowdsim.net.NettyHitBridge;
import dev.smp.crowdsim.net.NmsPacketFactory;
import dev.smp.crowdsim.combat.NpcDamage;
import dev.smp.crowdsim.state.NpcRoleRules;
import dev.smp.crowdsim.net.NpcTeamPackets;
import dev.smp.crowdsim.ai.NullOrder;
import dev.smp.crowdsim.scene.NullSummoner;
import dev.smp.crowdsim.combat.OrbitalCannon;
import dev.smp.crowdsim.ai.PearlFlight;
import dev.smp.crowdsim.state.Persona;
import dev.smp.crowdsim.combat.PlayerMelee;
import dev.smp.crowdsim.ai.PlayerSnapshot;
import dev.smp.crowdsim.ai.PlayerTargeting;
import dev.smp.crowdsim.state.Profiles;
import dev.smp.crowdsim.net.RelativeMoveDelta;
import dev.smp.crowdsim.ai.RingPlan;
import dev.smp.crowdsim.state.RuntimeCapacity;
import dev.smp.crowdsim.scene.Scene;
import dev.smp.crowdsim.state.SkillTier;
import dev.smp.crowdsim.combat.SpokeCannon;
import dev.smp.crowdsim.ai.SpokeGuard;
import dev.smp.crowdsim.ai.SpokeOrder;
import dev.smp.crowdsim.kit.Supplies;
import dev.smp.crowdsim.scene.Take;
import dev.smp.crowdsim.world.TemporaryBlockRollbackQueue;
import dev.smp.crowdsim.world.TemporaryWaterRegistry;
import dev.smp.crowdsim.ai.UtilityPlacementRules;
import dev.smp.crowdsim.ai.Vendetta;
import dev.smp.crowdsim.net.ViewerPrefs;
import dev.smp.crowdsim.net.ViewerResync;
import dev.smp.crowdsim.net.ViewerScheduler;
import dev.smp.crowdsim.net.ViewerState;
import dev.smp.crowdsim.state.VirtualEntityIds;
import dev.smp.crowdsim.combat.WorldDamageRouter;
import java.util.UUID;
import java.util.ArrayList;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.core.registries.Registries;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.bukkit.craftbukkit.entity.CraftPlayer;

public final class NpcRuntime {

    public static final int CAPACITY = RuntimeCapacity.DEFAULT;
    public static final int MAX_CAPACITY = RuntimeCapacity.MAXIMUM;
    private static final int MAX_VIEWERS = 128;
    private static final int ENTITY_BASE = 1_500_000_000;
    private final Plugin plugin;
    private final ChunkCollisionListener terrain;
    private final int capacity;
    private final CrowdArena arena;
    private final CrowdSpawner spawner = new CrowdSpawner();
    private final HumanMovementKernel kernel;
    private final ActorSpatialGrid viewerGrid;
    private final PlayerSnapshot players = new PlayerSnapshot(MAX_VIEWERS);
    private final CollisionWorldCache[] worlds = new CollisionWorldCache[64];
    private final Player[] viewers = new Player[MAX_VIEWERS];
    private final ViewerState[] viewerStates = new ViewerState[MAX_VIEWERS];
    private final ViewerScheduler[] viewerSchedulers = new ViewerScheduler[MAX_VIEWERS];
    private int resyncTicks = 0;
    private final java.util.Set<java.util.UUID> debugViewers = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final double[][] sentX = new double[MAX_VIEWERS][];
    private final double[][] sentY = new double[MAX_VIEWERS][];
    private final double[][] sentZ = new double[MAX_VIEWERS][];
    private final long[][] lastExactTick = new long[MAX_VIEWERS][];
    private final NmsPacketFactory packets = new NmsPacketFactory();
    private LoadoutRegistry loadouts = new LoadoutRegistry();
    private Profiles profiles = Profiles.empty();

    private final Profiles.Profile[] actorProfile;
    private Profiles.Profile pendingProfile;
    private NullSummoner summoner;
    private Leaderboard leaderboard;
    private OrbitalCannon cannon;
    private Acting acting;
    private final java.util.BitSet gliding = new java.util.BitSet();
    private NullOrder.Kind orderKind = NullOrder.Kind.FREE;
    private java.util.UUID followed;
    private org.bukkit.World followedWorld;
    private double anchorX, anchorZ;
    private float anchorYaw;
    private int formationSize, ringed = -1;
    private java.util.UUID victim, spokeVictim;
    private final NameRegistry names;
    private final NpcTeamPackets teamPackets = new NpcTeamPackets();
    private final ActorLoadoutPackets[] actorLoadoutPackets;
    private final LoadoutRegistry.Kit[] actorKits;
    private final long[] lastTrapTick;

    private final Component[] killerNames, weaponNames, creditNames;
    private final long[] creditTick;
    private final int[] creditSlot, creditEntity;
    private final byte[] sharedFlagsSent;
    private final float[] digProgress;
    private final byte[] digLastStage;
    private final int[] digTargetX, digTargetY, digTargetZ;
    private final byte[] digPrevHotbar;
    private final boolean[] digShowingTool;
    private final EnvironmentSampler environment = new EnvironmentSampler();
    private final ServerLevel[] levels = new ServerLevel[64];
    private final PlayerMelee melee = new PlayerMelee(this);
    private final WorldDamageRouter router = new WorldDamageRouter(this);
    private boolean deathMessages = true;
    private int attackingSlot = -1;
    private final boolean[] viewerTeamReady = new boolean[MAX_VIEWERS];
    private final MpscHitQueue hits = new MpscHitQueue(4_096);
    private final MpscHitQueue.Hit hit = new MpscHitQueue.Hit();
    private final NativeHitDeduplicator nativeHits = new NativeHitDeduplicator(4_096);
    private NativeHitDeduplicator fallbackHits = new NativeHitDeduplicator(256);
    private NativeHitDeduplicator earlierFallbackHits = new NativeHitDeduplicator(256);
    private final HitDebugState hitDebug = new HitDebugState();
    private final TemporaryBlockRollbackQueue temporaryBlocks = new TemporaryBlockRollbackQueue();
    private final TemporaryBlockRollbackQueue.Entry temporaryBlockEntry = new TemporaryBlockRollbackQueue.Entry();
    private int websPerLife;
    private final java.util.Map<Integer, Long> lastWebbed = new java.util.HashMap<>();

    private final java.util.ArrayDeque<long[]> pearlsInFlight = new java.util.ArrayDeque<>();
    private final java.util.ArrayDeque<long[]> handsToRestore = new java.util.ArrayDeque<>();
    private static final int PILLAR_BLOCK_TICKS = 600;
    private static final double CONVERT_REACH = 48.0;
    private int pearlIds;

    private final java.util.List<Object[]> arrowsOut = new java.util.ArrayList<>();
    public static final String ARROW_TAG = "crowdsim_arrow";    private final java.util.List<Cart> burningCarts = new java.util.ArrayList<>();
    private float cartPower = 4.0f;
    private static final int CRYSTAL_OBSIDIAN_TICKS = 200;
    private final java.util.List<Crystal> crystals = new java.util.ArrayList<>();
    private float crystalPower = 6.0f;
    private static final float ANCHOR_POWER = 5.0f;
    private boolean crystalBreaksBlocks, nullSparesNull = true, nullVendetta = true;
    private int spokeGuards = 6;
    private boolean cartBreaksBlocks;

    private boolean permanentBlocks = true;

    private static volatile boolean hunterOfFliers = true;
    private int wraithSpawnParity;

    private int maceBreach = 4;

    private static final class Cart {
        public int slot, actorId, worldIndex;
        public double x, y, z;
        public long start, railTick;
        public boolean bowMode, crossbowMode, arrowShot, railPlaced, cartSpawned, firePlaced;
        public int fireX, fireY, fireZ;
        public org.bukkit.entity.minecart.ExplosiveMinecart realCart;
    }

    private final java.util.HashMap<Integer, Long> playerPopTicks = new java.util.HashMap<>();

    public void notePlayerPop(int playerEntityId) {
        playerPopTicks.put(playerEntityId, tick);
    }
    private final TemporaryWaterRegistry temporaryWater;
    private final TemporaryWaterRegistry.Cell temporaryWaterCell = new TemporaryWaterRegistry.Cell();
    private final boolean[] waterMlgActive;
    private final boolean[] waterMlgIsWebDrain;
    private final long[] waterMlgScoopTick;
    private final long[] waterMlgPlacedTick;
    private final int[] waterMlgPlaceX, waterMlgPlacementY, waterMlgPlaceZ;
    private final byte[] waterMlgSourceSlot;
    private final byte[] waterMlgEmptySlot;
    private final byte[] pendingHitWebTicks;
    private final int[] pendingHitWebPlayerId;
    private final long[] lastHitWebTick, lastDefWebTick, lastAntiDrainTick;
    private final byte[] pendingWebDrainTicks;
    private final int[] pendingWebDrainX, pendingWebDrainY, pendingWebDrainZ;
    private final long[] webDrainCooldown;
    private final NettyHitBridge hitBridge;
    private BukkitTask task;
    private long tick, lastTickNanos;
    private int visibleCap;
    private final String[] nullSkin = readNullSkin();
    private boolean nullSoldiers;

    private SkillTier.Mix tierMix, nullTierMix;
    public static final String DEFAULT_TIERS = "lt5:5, ht5:10, lt4:20, ht4:25, lt3:20, ht3:12, lt2:5, ht2:2, lt1:0.8, ht1:0.2";    public static final String DEFAULT_NULL_TIERS = "ht4:20, lt3:30, ht3:30, lt2:15, ht2:4, lt1:1";    private double viewDistance = 64.0;
    private int nametagLimit = 40;
    private boolean glint;
    private final boolean[] namesShown = new boolean[MAX_VIEWERS];

    private final int[] effectsSent = new int[MAX_VIEWERS];
    private static final int EFFECTS_PER_TICK = 6;
    private static final double EFFECT_DISTANCE = 32.0;
    private double spawnRadius = 24.0;
    private double bandwidthMultiplier = 1.0;
    private double fullRateRadius = HumanMovementKernel.DEFAULT_FULL_RATE_RADIUS;
    private int teamMode;
    private boolean spawnPvp;
    private boolean randomKitPool;
    private boolean paused;
    private short selectedKitId;
    private boolean nametagsVisible = true;
    private boolean mortal = true;
    private int respawnDelayTicks = -1;
    private int spawnEpoch;
    private int lootScanCursor;

    public NpcRuntime(Plugin plugin, ChunkCollisionListener terrain) {
        this.plugin = plugin; this.terrain = terrain;

        int asked = RuntimeCapacity.parse(plugin.getConfig().get("npc-cap"), RuntimeCapacity.MAXIMUM);
        capacity = RuntimeCapacity.fit(asked, Runtime.getRuntime().maxMemory());
        if (capacity < asked) plugin.getLogger().warning("Only " + capacity + " of " + asked
                + " NPCs fit in this server's memory; start it with a larger -Xmx for more.");
        temporaryWater = new TemporaryWaterRegistry(Math.max(4_096, Math.min(100_000, capacity * 4)));
        terrain.setTemporaryWaterRegistry(temporaryWater);
        waterMlgActive = new boolean[capacity];
        waterMlgIsWebDrain = new boolean[capacity];
        waterMlgScoopTick = new long[capacity];
        waterMlgPlacedTick = new long[capacity];
        waterMlgPlaceX = new int[capacity];
        waterMlgPlacementY = new int[capacity];
        waterMlgPlaceZ = new int[capacity];
        waterMlgSourceSlot = new byte[capacity];
        waterMlgEmptySlot = new byte[capacity];
        pendingHitWebTicks = new byte[capacity];
        pendingHitWebPlayerId = new int[capacity];
        lastHitWebTick = new long[capacity];
        lastDefWebTick = new long[capacity];
        lastAntiDrainTick = new long[capacity];
        pendingWebDrainTicks = new byte[capacity];
        pendingWebDrainX = new int[capacity];
        pendingWebDrainY = new int[capacity];
        pendingWebDrainZ = new int[capacity];
        webDrainCooldown = new long[capacity];
        java.util.Arrays.fill(waterMlgScoopTick, -1L);
        java.util.Arrays.fill(waterMlgEmptySlot, (byte) -1);
        java.util.Arrays.fill(pendingHitWebPlayerId, -1);
        arena = new CrowdArena(capacity);
        kernel = new HumanMovementKernel(capacity);
        viewerGrid = new ActorSpatialGrid(capacity);
        actorLoadoutPackets = new ActorLoadoutPackets[capacity];
        actorKits = new LoadoutRegistry.Kit[capacity];
        actorProfile = new Profiles.Profile[capacity];
        lastTrapTick = new long[capacity];
        killerNames = new Component[capacity];
        weaponNames = new Component[capacity];
        creditNames = new Component[capacity];
        creditTick = new long[capacity];
        creditSlot = new int[capacity];
        creditEntity = new int[capacity];
        java.util.Arrays.fill(creditSlot, -1);
        sharedFlagsSent = new byte[capacity];
        digProgress = new float[capacity];
        digLastStage = new byte[capacity];
        java.util.Arrays.fill(digLastStage, (byte) -1);
        digTargetX = new int[capacity];
        digTargetY = new int[capacity];
        digTargetZ = new int[capacity];
        digPrevHotbar = new byte[capacity];
        java.util.Arrays.fill(digPrevHotbar, (byte) -1);
        digShowingTool = new boolean[capacity];

        tierMix = configuredMix("skill.tiers", DEFAULT_TIERS);
        nullTierMix = configuredMix("skill.null-tiers", DEFAULT_NULL_TIERS);

        visibleCap = Math.max(1, Math.min(capacity, plugin.getConfig().getInt("performance.max-visible", 150)));
        viewDistance = Math.max(16.0, plugin.getConfig().getDouble("performance.view-distance", 64.0));
        nametagLimit = plugin.getConfig().getInt("performance.nametag-limit", 40);
        glint = plugin.getConfig().getBoolean("performance.enchant-glint", false);
        plugin.getLogger().info("Crowd arena capacity: " + capacity + " NPCs");
        double configuredFullRateRadius = plugin.getConfig().getDouble("lod.full-rate-radius", fullRateRadius);
        if (Double.isFinite(configuredFullRateRadius) && configuredFullRateRadius >= 0.0
                && configuredFullRateRadius <= 512.0) fullRateRadius = configuredFullRateRadius;
        else plugin.getLogger().warning("lod.full-rate-radius must be between 0 and 512; using " + fullRateRadius);
        packets.setSkinTexture(plugin.getConfig().getString("skin-texture", ""), plugin.getConfig().getString("skin-signature", ""));
        java.io.File namesFile = new java.io.File(plugin.getDataFolder(), "names.yml");
        names = new NameRegistry(org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(namesFile).getStringList("names"), capacity);
        setNullSoldiers(plugin.getConfig().getBoolean("null-soldiers", false));
        mortal = plugin.getConfig().getBoolean("combat.mortal", true);

        deathMessages = plugin.getConfig().getBoolean("combat.death-messages", true);
        respawnDelayTicks = plugin.getConfig().getInt("combat.respawn-delay-ticks", -1);
        if (respawnDelayTicks < -1 || respawnDelayTicks > 72_000) respawnDelayTicks = -1;
        arena.current().mortal = arena.next().mortal = mortal;
        arena.current().respawnDelayTicks = arena.next().respawnDelayTicks = respawnDelayTicks;
        reloadKits();
        summoner = new NullSummoner(plugin, this);
        leaderboard = new Leaderboard(plugin);
        Bukkit.getPluginManager().registerEvents(summoner, plugin);
        Bukkit.getPluginManager().registerEvents(new ViewerRefresh(), plugin);
        cannon = new OrbitalCannon(plugin, terrain::markExternalBlockChange);
        acting = new Acting(plugin, this);
        plugin.getServer().getPluginManager().registerEvents(acting, plugin);
        Bukkit.getPluginManager().registerEvents(cannon, plugin);
        selectedKitId = loadouts.defaultKitId();
        crush = new HazardRules.CrushCounter(capacity);
        bodyRemoved = new boolean[capacity];
        offhandSent = new byte[capacity];
        @SuppressWarnings("unchecked") java.util.List<org.bukkit.inventory.ItemStack>[] stacks = new java.util.List[capacity];
        carried = stacks;
        dropItems = plugin.getConfig().getBoolean("combat.drop-items", true);
        setMaxAttackers(plugin.getConfig().getInt("combat.max-attackers-per-player", 3));
        setSwarmLonePlayer(plugin.getConfig().getBoolean("combat.swarm-lone-player", true));
        kernel.setSharpFighting(plugin.getConfig().getBoolean("combat.smart-fighting", true));
        kernel.setNoSlowdown(plugin.getConfig().getBoolean("combat.no-slowdown", false));
        kernel.setClimbWalls(plugin.getConfig().getBoolean("combat.climb-walls", false));
        kernel.setPearls(plugin.getConfig().getInt("combat.pearls", 4));
        websPerLife = Math.max(0, Math.min(Byte.MAX_VALUE, plugin.getConfig().getInt("combat.webs", 2)));
        kernel.setArrows(plugin.getConfig().getInt("combat.arrows", 4));
        kernel.setCarts(plugin.getConfig().getInt("combat.carts", 2));
        kernel.setCreepers(plugin.getConfig().getInt("combat.creeper-moves", 6));
        loadRegear();
        resyncTicks = Math.max(0, plugin.getConfig().getInt("viewer.resync-ticks", 0));
        kernel.setChaseSpread(plugin.getConfig().getBoolean("combat.chase-spread", true));
        kernel.setSmartTargeting(plugin.getConfig().getBoolean("combat.smart-targeting", true));
        kernel.setDigging(plugin.getConfig().getBoolean("combat.dig", true), plugin.getConfig().getInt("combat.dig-ticks", 6));
        digRestoreTicks = Math.max(0, plugin.getConfig().getInt("combat.dig-restore-seconds", 0)) * 20;
        cartPower = (float) Math.max(1.0, Math.min(8.0, plugin.getConfig().getDouble("combat.cart-power", 4.0)));
        cartBreaksBlocks = plugin.getConfig().getBoolean("combat.cart-terrain-damage", true);
        permanentBlocks = plugin.getConfig().getBoolean("combat.permanent-blocks", true);
        hunterOfFliers = plugin.getConfig().getBoolean("combat.wraiths-hunt-ely-macers", true);
        maceBreach = Math.max(0, Math.min(5, plugin.getConfig().getInt("combat.mace-breach", 4)));
        crystalPower = (float) Math.max(1.0, Math.min(8.0, plugin.getConfig().getDouble("combat.crystal-power", 6.0)));
        crystalBreaksBlocks = plugin.getConfig().getBoolean("combat.crystal-block-damage", false);

        nullSparesNull = !plugin.getConfig().getBoolean("combat.null-blasts-hurt-null", true);
        nullVendetta = plugin.getConfig().getBoolean("combat.null-vendetta", true);
        spokeGuards = Math.max(0, Math.min(32, plugin.getConfig().getInt("combat.null-spoke-guards", 6)));
        kernel.setPots(plugin.getConfig().getInt("combat.pots", 8));
        hitBridge = new NettyHitBridge(hits, this::slotForEntityId, hitDebug, id -> router.living.stab(id));
        router.living.mobsAttack = plugin.getConfig().getBoolean("combat.mobs-attack", true);
    }

    public void start() {
        Bukkit.getPluginManager().registerEvents(router, plugin);
        Bukkit.getPluginManager().registerEvents(new PlayerDeathNames(), plugin);
        router.trackExisting();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        leaderboard.start();
    }

    public CrowdState state() { return arena.current(); }    public int actorSlots() { return spawner.activeCount(); }    public ActorSpatialGrid grid() { return viewerGrid; }    public int worldIndex(ServerLevel level) { return terrain.worldIndexFor(level.getWorld()); }    public CollisionWorldCache collisionFor(ServerLevel level) { return terrain.cacheAt(worldIndex(level)); }
    public void attribute(int slot, Component killer, Component weapon) { attribute(slot, killer, weapon, true); }
    public void attribute(int slot, Component killer, Component weapon, boolean living) {        killerNames[slot] = killer;
        weaponNames[slot] = weapon;

        if (killer != null && living) {
            creditNames[slot] = killer;
            creditSlot[slot] = -1;
            creditTick[slot] = tick;
        }
    }

    public void flush(int slot) {        CrowdState state = arena.current();
        int events = state.damageEvents[slot];
        if (events == 0) return;
        state.damageEvents[slot] = 0;
        state.flags[slot] &= ~CrowdState.TOTEM_POP_PENDING;
        if ((events & NpcDamage.EVENT_RESPAWN) != 0) {
            respawnForViewers(state, slot);
            events &= ~NpcDamage.EVENT_RESPAWN;
            if (events == 0) return;
        }
        int attacker = state.attackerSlot[slot];
        if (attacker >= 0 && (events & NpcDamage.EVENT_HURT) != 0) {
            creditNames[slot] = null;
            creditSlot[slot] = attacker;
            creditEntity[slot] = state.entityId[attacker];
            creditTick[slot] = tick;
        }
        boolean dead = (events & NpcDamage.EVENT_DEATH) != 0;
        boolean drops = dead && dropsKit(state, slot);
        if (dead && nullVendetta) Vendetta.rouse(state, spawner.activeCount(), slot);
        if (dead && state.rank[slot] > 0 && state.calmTicks[slot] > 0) remember(state.provokerPlayer[slot]);

        if (dead && creditNames[slot] != null && tick - creditTick[slot] <= 100) leaderboard.credit(creditNames[slot]);
        int id = state.entityId[slot];
        if ((events & NpcDamage.EVENT_PEARL) != 0 && state.pearlTimer[slot] > 0) throwPearl(state, slot);
        if ((events & NpcDamage.EVENT_PEARL_LAND) != 0) {
            org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
            if (world != null) {
                world.spawnParticle(org.bukkit.Particle.PORTAL,
                        new org.bukkit.Location(world, state.x[slot], state.y[slot] + 0.8, state.z[slot]),
                        24, 0.35, 0.55, 0.35, 0.2);
            }
            forViewersOf(state, slot, viewer -> send(viewer,
                    packets.pearlLand(state.x[slot], state.y[slot], state.z[slot], tick * 31L + slot)));
        }
        if ((events & NpcDamage.EVENT_WIND_THROW) != 0) throwWindCharge(state, slot);
        if ((events & NpcDamage.EVENT_POT_HOLD) != 0) holdPotionInHand(state, slot);
        if ((events & NpcDamage.EVENT_POT_DRAW) != 0) throwPotion(state, slot);
        if ((events & NpcDamage.EVENT_BUFF_DRAW) != 0) throwBuff(state, slot);
        if ((events & NpcDamage.EVENT_POT) != 0) restoreHand(state, slot);
        if ((events & NpcDamage.EVENT_BOW_DRAW) != 0) showInHand(state, slot, shooter(slot));
        if ((events & NpcDamage.EVENT_SHOOT) != 0) shootArrow(state, slot);
        if ((events & NpcDamage.EVENT_CART) != 0 && state.cartTimer[slot] > 0) startCartCombo(state, slot);
        if ((events & NpcDamage.EVENT_CREEPER) != 0) startCreeperMove(state, slot);
        if ((events & NpcDamage.EVENT_WEB) != 0) layWeb(state, slot);
        if ((events & NpcDamage.EVENT_DIG) != 0) digBlock(state, slot);
        if ((events & NpcDamage.EVENT_PILLAR) != 0) placePillar(state, slot);
        if ((events & (NpcDamage.EVENT_CRIT | NpcDamage.EVENT_SWEEP)) != 0) {
            org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
            if (world != null) {
                double yawRad = Math.toRadians(state.yaw[slot]);
                if ((events & NpcDamage.EVENT_CRIT) != 0) {
                    org.bukkit.Location hitAt = new org.bukkit.Location(world,
                            state.x[slot] - Math.sin(yawRad) * 1.4, state.y[slot] + 1.1,
                            state.z[slot] + Math.cos(yawRad) * 1.4);
                    world.playSound(hitAt, org.bukkit.Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.25f, 1.0f);
                    world.spawnParticle(org.bukkit.Particle.CRIT, hitAt, 10, 0.25, 0.35, 0.25, 0.15);
                }
                if ((events & NpcDamage.EVENT_SWEEP) != 0) {
                    org.bukkit.Location sweepAt = new org.bukkit.Location(world,
                            state.x[slot] - Math.sin(yawRad), state.y[slot] + 1.1,
                            state.z[slot] + Math.cos(yawRad));
                    world.playSound(sweepAt, org.bukkit.Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.8f, 1.0f);
                    world.spawnParticle(org.bukkit.Particle.SWEEP_ATTACK, sweepAt, 1, 0.0, 0.0, 0.0, 0.0);
                }
            }
        }
        if ((events & (NpcDamage.EVENT_WIND | NpcDamage.EVENT_SMASH)) != 0) {
            org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
            if (world != null) {
                org.bukkit.Location at = new org.bukkit.Location(world, state.x[slot], state.y[slot], state.z[slot]);
                if ((events & NpcDamage.EVENT_SMASH) != 0)
                    world.playSound(at, org.bukkit.Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.0f, 1.0f);
                if ((events & NpcDamage.EVENT_WIND) != 0) {
                    world.playSound(at, org.bukkit.Sound.ENTITY_WIND_CHARGE_WIND_BURST, 1.0f, 1.0f);
                    world.spawnParticle(org.bukkit.Particle.GUST_EMITTER_SMALL, at, 1);
                }
            }
        }
        if ((events & NpcDamage.EVENT_CRYSTAL) != 0 && state.crystalTimer[slot] > 0) layObsidian(state, slot);
        if ((events & NpcDamage.EVENT_ROCKET) != 0) {
            org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
            if (world != null) world.playSound(new org.bukkit.Location(world, state.x[slot], state.y[slot], state.z[slot]),
                    org.bukkit.Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.5f, 1.0f);
            int fwId = 1_400_000_000 + (pearlIds++ & 0xffff);
            Packet<?>[] fwPackets = packets.firework(fwId, id, state.x[slot], state.y[slot] + 0.8, state.z[slot]);
            forViewersOf(state, slot, viewer -> {
                for (Packet<?> p : fwPackets) send(viewer, p);
            });
            pearlsInFlight.add(new long[] {fwId, tick + 20});
        }
        if ((events & NpcDamage.EVENT_ARMOR_BREAK) != 0) {
            byte justBroke = state.armorJustBrokeMask[slot];
            state.armorJustBrokeMask[slot] = 0;
            LoadoutRegistry.Kit kit = actorKits[slot];
            if (kit != null) kit.applyArmorFromMask(state, slot, state.armorBrokenMask[slot]);
            if (justBroke != 0) {
                org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
                if (world != null) {
                    org.bukkit.Location at = new org.bukkit.Location(world, state.x[slot], state.y[slot] + 1.0, state.z[slot]);
                    world.playSound(at, org.bukkit.Sound.ENTITY_ITEM_BREAK, 1.0f, 1.0f);
                    if (kit != null) {
                        for (int p = 0; p < 4; p++) {
                            if ((justBroke & (1 << p)) == 0) continue;
                            var brokenPiece = kit.armorItem(p);
                            if (brokenPiece != null && !brokenPiece.isEmpty()) {
                                world.spawnParticle(org.bukkit.Particle.ITEM, at, 10, 0.25, 0.35, 0.25, 0.1,
                                        org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(brokenPiece));
                            }
                        }
                    }
                }
                Packet<?> brokenPkt = brokenArmorPacket(id, justBroke);
                if (brokenPkt != null) forViewersOf(state, slot, viewer -> send(viewer, brokenPkt));
            }
        }
        for (int v = 0; v < MAX_VIEWERS; v++) {
            Player viewer = viewers[v];
            if (viewer == null || !viewer.isOnline() || viewerStates[v] == null
                    || !viewerStates[v].isVisible(slot, id)) continue;
            if ((events & NpcDamage.EVENT_BLOCKED) != 0)
                send(viewer, packets.shieldBlock(state.x[slot], state.y[slot] + 1.0, state.z[slot], tick * 31L + id));
            if ((events & NpcDamage.EVENT_TOTEM) != 0) send(viewer, packets.totemPop(id));
            if ((events & NpcDamage.EVENT_POT) != 0 && mayShowEffect(v, state, slot))
                send(viewer, packets.potionSplash(state.x[slot], state.y[slot], state.z[slot]));
            if ((events & (NpcDamage.EVENT_HURT | NpcDamage.EVENT_DEATH)) != 0) {
                send(viewer, packets.hurt(id, state.yaw[slot]));
                send(viewer, packets.hurtSound(state.x[slot], state.y[slot] + 1.0, state.z[slot], dead, tick * 31L + id));
            }
            if (dead) {
                send(viewer, teamPackets.membershipPacket(NpcTeamPackets.DEAD_TEAM, java.util.List.of(npcName(slot))));
                send(viewer, packets.deathPose(id));
                if (drops) send(viewer, packets.stripped(id));
            }
        }
        if (dead && deathMessages) announceDeath(state, slot);
        if (dead) dropInventory(state, slot);
    }

    private void holdPotionInHand(CrowdState state, int slot) {
        var nmsType = state.potTimer[slot] > 0
                ? net.minecraft.world.item.alchemy.Potions.STRONG_HEALING
                : switch (state.buffKind[slot]) {
                    case CrowdState.BUFF_STRENGTH -> net.minecraft.world.item.alchemy.Potions.STRONG_STRENGTH;
                    case CrowdState.BUFF_SPEED -> net.minecraft.world.item.alchemy.Potions.STRONG_SWIFTNESS;
                    default -> net.minecraft.world.item.alchemy.Potions.LONG_FIRE_RESISTANCE;
                };
        var nmsPotion = net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                net.minecraft.world.item.Items.SPLASH_POTION, nmsType);
        int id = state.entityId[slot];
        for (int v = 0; v < MAX_VIEWERS; v++) {
            Player viewer = viewers[v];
            if (viewer == null || !viewer.isOnline() || viewerStates[v] == null
                    || !viewerStates[v].isVisible(slot, id)) continue;
            send(viewer, packets.mainHand(id, nmsPotion));
        }
    }

    private void throwBuff(CrowdState state, int slot) {
        var nmsType = switch (state.buffKind[slot]) {
            case CrowdState.BUFF_STRENGTH -> net.minecraft.world.item.alchemy.Potions.STRONG_STRENGTH;
            case CrowdState.BUFF_SPEED -> net.minecraft.world.item.alchemy.Potions.STRONG_SWIFTNESS;
            default -> net.minecraft.world.item.alchemy.Potions.LONG_FIRE_RESISTANCE;
        };
        org.bukkit.potion.PotionType bukkitType = switch (state.buffKind[slot]) {
            case CrowdState.BUFF_STRENGTH -> org.bukkit.potion.PotionType.STRONG_STRENGTH;
            case CrowdState.BUFF_SPEED -> org.bukkit.potion.PotionType.STRONG_SWIFTNESS;
            default -> org.bukkit.potion.PotionType.LONG_FIRE_RESISTANCE;
        };
        launchSplashPotion(state, slot, nmsType, bukkitType);
    }

    private void throwPotion(CrowdState state, int slot) {
        launchSplashPotion(state, slot, net.minecraft.world.item.alchemy.Potions.STRONG_HEALING,
                org.bukkit.potion.PotionType.STRONG_HEALING);
    }

    private void launchSplashPotion(CrowdState state, int slot,
                                    net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion> nmsType,
                                    org.bukkit.potion.PotionType bukkitType) {
        org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
        if (world == null) return;
        var nmsPotion = net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                net.minecraft.world.item.Items.SPLASH_POTION, nmsType);
        org.bukkit.inventory.ItemStack bukkitPotion = new org.bukkit.inventory.ItemStack(org.bukkit.Material.SPLASH_POTION);
        if (bukkitPotion.getItemMeta() instanceof org.bukkit.inventory.meta.PotionMeta meta) {
            meta.setBasePotionType(bukkitType);
            bukkitPotion.setItemMeta(meta);
        }
        int id = state.entityId[slot];
        for (int v = 0; v < MAX_VIEWERS; v++) {
            Player viewer = viewers[v];
            if (viewer == null || !viewer.isOnline() || viewerStates[v] == null
                    || !viewerStates[v].isVisible(slot, id)) continue;
            send(viewer, packets.mainHand(id, nmsPotion));
            send(viewer, packets.swing(id));
        }
        handsToRestore.add(new long[] {slot, id, tick + 6});

        float throwPitch = Math.max(60.0f, Math.min(78.0f, state.pitch[slot]));
        double yawRad = Math.toRadians(state.yaw[slot]);
        double pitchRad = Math.toRadians(throwPitch);
        double cosPitch = Math.cos(pitchRad);
        double dirX = -Math.sin(yawRad);
        double dirZ = Math.cos(yawRad);
        double speed = 0.46;
        org.bukkit.Location spawnAt = new org.bukkit.Location(
                world, state.x[slot] + dirX * 0.25, state.y[slot] + 1.5, state.z[slot] + dirZ * 0.25,
                state.yaw[slot], throwPitch);
        org.bukkit.util.Vector velocity = new org.bukkit.util.Vector(
                dirX * cosPitch * speed + state.vx[slot] / 20.0 * 0.6,
                -Math.sin(pitchRad) * speed,
                dirZ * cosPitch * speed + state.vz[slot] / 20.0 * 0.6);
        world.spawn(spawnAt, org.bukkit.entity.SplashPotion.class, entity -> {
            entity.setItem(bukkitPotion);
            entity.setVelocity(velocity);
        });
        world.playSound(spawnAt, org.bukkit.Sound.ENTITY_SPLASH_POTION_THROW, 0.6f, 1.0f);
    }

    private void throwWindCharge(CrowdState state, int slot) {
        org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
        if (world == null) return;
        double yawRad = Math.toRadians(state.yaw[slot]);
        double nx = -Math.sin(yawRad), nz = Math.cos(yawRad);
        int tSlot = state.combatTargetSlot[slot];
        int tPid = state.combatTargetPlayerId[slot];
        double tx = 0.0, ty = 0.0, tz = 0.0;
        boolean hasTarget = false;
        if (tSlot >= 0 && tSlot < state.capacity && (state.flags[tSlot] & CrowdState.ACTIVE) != 0) {
            tx = state.x[tSlot] - state.x[slot];
            ty = state.y[tSlot] - state.y[slot];
            tz = state.z[tSlot] - state.z[slot];
            hasTarget = true;
        } else if (tPid >= 0) {
            int pIdx = dev.smp.crowdsim.ai.Perception.playerIndex(
                    players, players.count, tPid, state.worldIndex[slot], state.rank[slot]);
            if (pIdx >= 0) {
                tx = players.x[pIdx] - state.x[slot];
                ty = players.y[pIdx] - state.y[slot];
                tz = players.z[pIdx] - state.z[slot];
                hasTarget = true;
            }
        }
        double distXZ = Math.hypot(tx, tz);
        if (hasTarget && distXZ > 1.0e-4) {
            nx = tx / distXZ;
            nz = tz / distXZ;
        }
        boolean climbOrChaseBoost = hasTarget && (ty > 2.0 || distXZ > 5.0);
        double backOff = climbOrChaseBoost ? 0.38 : 0.16;
        double horizVel = climbOrChaseBoost ? 0.26 : 0.12;
        int id = state.entityId[slot];
        showInHand(state, slot, org.bukkit.Material.WIND_CHARGE);
        forViewersOf(state, slot, viewer -> send(viewer, packets.swing(id)));
        handsToRestore.add(new long[] {slot, id, tick + 4});
        org.bukkit.Location spawnAt = new org.bukkit.Location(
                world, state.x[slot] - nx * backOff, state.y[slot] + 0.38, state.z[slot] - nz * backOff,
                state.yaw[slot], 82.0f);
        final org.bukkit.util.Vector throwVel = new org.bukkit.util.Vector(-nx * horizVel, -1.32, -nz * horizVel);
        world.spawn(spawnAt, org.bukkit.entity.WindCharge.class, wc -> {
            wc.setVelocity(throwVel);
            wc.setPersistent(false);
        });
        world.playSound(spawnAt, org.bukkit.Sound.ENTITY_WIND_CHARGE_THROW, 0.8f, 1.0f);
    }

    private void restoreHand(CrowdState state, int slot) {
        var held = actorKits[slot] == null ? net.minecraft.world.item.ItemStack.EMPTY
                : actorKits[slot].hotbarItem(state.hotbarSlot[slot] & 0xff);
        var item = held == null ? net.minecraft.world.item.ItemStack.EMPTY : ActorLoadoutPackets.shown(held, glint);
        forViewersOf(state, slot, viewer -> send(viewer, packets.mainHand(state.entityId[slot], item)));
    }

    private int digRestoreTicks;

    private void clearDigProgress(CrowdState state, int slot) {
        if (digLastStage[slot] >= 0) {
            sendBlockDestruction(state.worldIndex[slot], state.entityId[slot],
                    digTargetX[slot], digTargetY[slot], digTargetZ[slot], -1);
            digLastStage[slot] = -1;
        }
        digProgress[slot] = 0.0f;
        if (digPrevHotbar[slot] >= 0) {
            byte prev = digPrevHotbar[slot];
            digPrevHotbar[slot] = -1;
            if ((state.hotbarSlot[slot] & 0xff) != (prev & 0xff)) {
                setDigHotbar(state, slot, prev & 0xff);
            }
        }
        if (digShowingTool[slot]) {
            digShowingTool[slot] = false;
            restoreHand(state, slot);
        }
    }

    private void setDigHotbar(CrowdState state, int slot, int hotbar) {
        state.hotbarSlot[slot] = (byte) hotbar;
        state.dirtyEquipmentMask[slot] |= 1;
        if (actorLoadoutPackets[slot] != null && (state.flags[slot] & CrowdState.DEAD) == 0) {
            int id = state.entityId[slot];
            for (int v = 0; v < MAX_VIEWERS; v++) {
                Player viewer = viewers[v];
                if (viewer != null && viewer.isOnline() && viewerStates[v] != null
                        && viewerStates[v].isVisible(slot, id)) {
                    send(viewer, actorLoadoutPackets[slot].hotbarPacket(hotbar));
                }
            }
        }
    }

    private void sendBlockDestruction(int worldIndex, int breakerId, int x, int y, int z, int stage) {
        org.bukkit.World world = terrain.worldAt(worldIndex);
        if (world == null) return;
        var pos = new net.minecraft.core.BlockPos(x, y, z);
        var packet = new net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket(breakerId, pos, stage);
        for (int v = 0; v < MAX_VIEWERS; v++) {
            Player viewer = viewers[v];
            if (viewer == null || !viewer.isOnline() || viewerStates[v] == null
                    || viewerStates[v].worldIndex != worldIndex) continue;
            send(viewer, packet);
        }
    }

    private static int efficiencyLevel(net.minecraft.world.item.ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        org.bukkit.enchantments.Enchantment eff = org.bukkit.Registry.ENCHANTMENT.get(
                org.bukkit.NamespacedKey.minecraft("efficiency"));
        if (eff == null) return 0;
        return stack.getOrDefault(net.minecraft.core.component.DataComponents.ENCHANTMENTS,
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY)
                .getLevel(org.bukkit.craftbukkit.enchantments.CraftEnchantment.bukkitToMinecraftHolder(eff));
    }

    private void tickDigging(CrowdState state, int slot) {
        if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE || state.digTimer[slot] == 0) {
            clearDigProgress(state, slot);
            return;
        }
        org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
        if (world == null) {
            clearDigProgress(state, slot);
            return;
        }
        int x = state.digX[slot], y = state.digY[slot], z = state.digZ[slot];
        if (!hasVanillaReachAndLos(state.x[slot], state.y[slot] + 1.62, state.z[slot], world, x, y, z, VANILLA_PLACE_REACH)) {
            clearDigProgress(state, slot);
            return;
        }
        if (!isLookingAtBlock(state, slot, x, y, z, 0.72)) {
            return;
        }
        org.bukkit.block.Block block = world.getBlockAt(x, y, z);
        org.bukkit.Material type = block.getType();
        if (type.isAir() || block.isLiquid()) {
            clearDigProgress(state, slot);
            return;
        }
        if (digLastStage[slot] >= 0 && (digTargetX[slot] != x || digTargetY[slot] != y || digTargetZ[slot] != z)) {
            sendBlockDestruction(state.worldIndex[slot], state.entityId[slot],
                    digTargetX[slot], digTargetY[slot], digTargetZ[slot], -1);
            digLastStage[slot] = -1;
            digProgress[slot] = 0.0f;
        }
        digTargetX[slot] = x;
        digTargetY[slot] = y;
        digTargetZ[slot] = z;

        net.minecraft.world.level.block.state.BlockState nmsState = ((org.bukkit.craftbukkit.block.CraftBlock) block).getBlockState();
        float hardness = nmsState.getDestroySpeed(((org.bukkit.craftbukkit.CraftWorld) world).getHandle(),
                new net.minecraft.core.BlockPos(x, y, z));
        if (hardness < 0.0f || type == org.bukkit.Material.BEDROCK) {
            state.digStuck[slot] = -100;
            clearDigProgress(state, slot);
            return;
        }

        // Select the fastest tool from hotbar, kit inventory, or guaranteed maxed digging tools.
        LoadoutRegistry.Kit kit = actorKits[slot];
        int currentHotbar = state.hotbarSlot[slot] & 0xff;
        net.minecraft.world.item.ItemStack heldStack = kit == null
                ? net.minecraft.world.item.ItemStack.EMPTY : kit.hotbarItem(currentHotbar);
        if (kit != null) {
            int bestHotbar = currentHotbar;
            net.minecraft.world.item.ItemStack bestTool = heldStack;
            float bestSpeed = heldStack.getDestroySpeed(nmsState);
            int bestEff = efficiencyLevel(heldStack);
            float bestScore = bestSpeed + (bestEff > 0 && bestSpeed > 1.0f ? bestEff * bestEff + 1.0f : 0.0f);
            for (int h = 0; h < CrowdState.HOTBAR_SIZE; h++) {
                net.minecraft.world.item.ItemStack cand = kit.hotbarItem(h);
                if (cand == null || cand.isEmpty()) continue;
                float s = cand.getDestroySpeed(nmsState);
                int eff = efficiencyLevel(cand);
                float score = s + (eff > 0 && s > 1.0f ? eff * eff + 1.0f : 0.0f);
                if (score > bestScore + 0.01f) {
                    bestScore = score;
                    bestHotbar = h;
                    bestTool = cand;
                }
            }
            for (int p = 0; p < kit.packSize(); p++) {
                net.minecraft.world.item.ItemStack cand = kit.packItem(p);
                if (cand == null || cand.isEmpty()) continue;
                float s = cand.getDestroySpeed(nmsState);
                int eff = efficiencyLevel(cand);
                float score = s + (eff > 0 && s > 1.0f ? eff * eff + 1.0f : 0.0f);
                if (score > bestScore + 0.01f) {
                    bestScore = score;
                    bestHotbar = -1;
                    bestTool = cand;
                }
            }
            for (net.minecraft.world.item.ItemStack cand : kit.digTools()) {
                if (cand == null || cand.isEmpty()) continue;
                float s = cand.getDestroySpeed(nmsState);
                int eff = efficiencyLevel(cand);
                float score = s + (eff > 0 && s > 1.0f ? eff * eff + 1.0f : 0.0f);
                if (score > bestScore + 0.01f) {
                    bestScore = score;
                    bestHotbar = -1;
                    bestTool = cand;
                }
            }
            heldStack = bestTool;
            if (bestHotbar >= 0) {
                if (bestHotbar != currentHotbar) {
                    if (digPrevHotbar[slot] < 0) digPrevHotbar[slot] = (byte) currentHotbar;
                    setDigHotbar(state, slot, bestHotbar);
                }
                digShowingTool[slot] = false;
            } else {
                if (!digShowingTool[slot]) {
                    showInHand(state, slot, bestTool);
                    digShowingTool[slot] = true;
                }
            }
        }

        float perTick;
        if (hardness == 0.0f) {
            perTick = 1.0f;
        } else {
            float speed = Math.max(1.0f, heldStack.getDestroySpeed(nmsState));
            int eff = efficiencyLevel(heldStack);
            float totalSpeed = speed + (eff > 0 && speed > 1.0f ? eff * eff + 1.0f : 0.0f);
            float hasteMult = state.hasteTicks[slot] > 0 ? 1.0f + 0.2f * (state.hasteAmplifier[slot] + 1) : 1.0f;
            double fatigueMult = state.miningFatigueTicks[slot] > 0
                    ? Math.pow(0.3, Math.min(4, state.miningFatigueAmplifier[slot] + 1)) : 1.0;
            boolean inWater = world.getBlockAt((int) Math.floor(state.x[slot]),
                    (int) Math.floor(state.y[slot] + 1.5), (int) Math.floor(state.z[slot])).getType() == org.bukkit.Material.WATER;
            float envMult = ((state.flags[slot] & CrowdState.GROUNDED) == 0 || inWater) ? 0.2f : 1.0f;
            boolean canHarvest = !nmsState.requiresCorrectToolForDrops() || heldStack.isCorrectToolForDrops(nmsState);
            perTick = (float) (totalSpeed * hasteMult * fatigueMult * envMult / hardness / (canHarvest ? 30.0 : 100.0));
        }

        digProgress[slot] += Math.max(0.0f, perTick);
        if (digProgress[slot] >= 1.0f) {
            sendBlockDestruction(state.worldIndex[slot], state.entityId[slot], x, y, z, -1);
            digLastStage[slot] = -1;
            digProgress[slot] = 0.0f;
            digBlock(state, slot);
            if (digPrevHotbar[slot] >= 0) {
                int restore = digPrevHotbar[slot] & 0xff;
                digPrevHotbar[slot] = -1;
                setDigHotbar(state, slot, restore);
            }
            if (digShowingTool[slot]) {
                digShowingTool[slot] = false;
                restoreHand(state, slot);
            }
            return;
        }

        byte stage = (byte) Math.max(0, Math.min(9, (int) (digProgress[slot] * 10.0f)));
        if (stage != digLastStage[slot]) {
            digLastStage[slot] = stage;
            sendBlockDestruction(state.worldIndex[slot], state.entityId[slot], x, y, z, stage);
        }
        if ((tick & 3L) == 0L) {
            org.bukkit.Location at = new org.bukkit.Location(world, x + 0.5, y + 0.5, z + 0.5);
            world.playSound(at, block.getBlockData().getSoundGroup().getHitSound(), 0.5f, 0.9f);
            world.spawnParticle(org.bukkit.Particle.BLOCK, at, 3, 0.25, 0.25, 0.25, block.getBlockData());
        }
    }

    private void digBlock(CrowdState state, int slot) {
        org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
        if (world == null) return;
        int x = state.digX[slot], y = state.digY[slot], z = state.digZ[slot];
        if (!hasVanillaReachAndLos(state.x[slot], state.y[slot] + 1.62, state.z[slot], world, x, y, z, VANILLA_PLACE_REACH)
                || !isLookingAtBlock(state, slot, x, y, z, 0.72)) return;
        org.bukkit.block.Block block = world.getBlockAt(x, y, z);
        org.bukkit.Material type = block.getType();
        if (type.isAir()) return;
        float hardness = type.getHardness();
        if (hardness < 0.0f || type == org.bukkit.Material.BEDROCK) {
            state.digStuck[slot] = -100;
            return;
        }
        if (digRestoreTicks > 0) temporaryBlocks.schedule(state.worldIndex[slot], x, y, z, (short) type.ordinal(),
                (short) org.bukkit.Material.AIR.ordinal(), (int) tick, digRestoreTicks);
        org.bukkit.Location at = new org.bukkit.Location(world, x + 0.5, y + 0.5, z + 0.5);
        world.spawnParticle(org.bukkit.Particle.BLOCK, at, 16, 0.3, 0.3, 0.3, block.getBlockData());
        world.playSound(at, block.getBlockData().getSoundGroup().getBreakSound(), 1.0f, 0.8f);
        block.setType(org.bukkit.Material.AIR, false);
        terrain.markExternalBlockChange(block);
        state.digCharged[slot] = 0;
    }

    private void placePillar(CrowdState state, int slot) {
        org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
        if (world == null || state.pitch[slot] < 45.0f) return;
        int x = (int) Math.floor(state.pillarX[slot]), y = (int) Math.floor(state.pillarY[slot]),
                z = (int) Math.floor(state.pillarZ[slot]);
        if (!canPlaceBlockAt(state, slot, world, x, y, z, true)) return;
        org.bukkit.block.Block block = world.getBlockAt(x, y, z);
        if (!block.getType().isAir() || !block.getRelative(0, -1, 0).getType().isSolid()
                || someoneIn(state, slot, world, x, y, z)) return;
        if (!permanentBlocks) temporaryBlocks.schedule(state.worldIndex[slot], x, y, z, (short) block.getType().ordinal(),
                (short) buildingBlock(slot).ordinal(), (int) tick, PILLAR_BLOCK_TICKS);
        block.setType(buildingBlock(slot), false);
        terrain.markExternalBlockChange(block);
        world.playSound(block.getLocation(), org.bukkit.Sound.BLOCK_STONE_PLACE, 1.0f, 0.8f);
        showInHand(state, slot, buildingBlock(slot));
        handsToRestore.add(new long[] {slot, state.entityId[slot], tick + 12});
    }

    private static boolean aabbOverlapsBlock(double ex, double ey, double ez, int bx, int by, int bz) {
        return ex + 0.3 > bx && ex - 0.3 < bx + 1.0
                && ey + 1.8 > by && ey < by + 1.0
                && ez + 0.3 > bz && ez - 0.3 < bz + 1.0;
    }

    private boolean someoneIn(CrowdState state, int placer, org.bukkit.World world, int x, int y, int z) {
        int worldIndex = placer >= 0 ? state.worldIndex[placer] : terrain.worldIndexFor(world);
        for (int i = 0; i < spawner.activeCount(); i++) {
            if ((state.flags[i] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE
                    || state.worldIndex[i] != worldIndex) continue;
            if (aabbOverlapsBlock(state.x[i], state.y[i], state.z[i], x, y, z)) return true;
        }
        for (Player player : world.getPlayers()) {
            org.bukkit.Location at = player.getLocation();
            if (aabbOverlapsBlock(at.getX(), at.getY(), at.getZ(), x, y, z)) return true;
        }
        return false;
    }

    private void restorePlacingHands() {
        while (!handsToRestore.isEmpty() && handsToRestore.peekFirst()[2] <= tick) {
            long[] hand = handsToRestore.pollFirst();
            CrowdState state = arena.current();
            if (state.entityId[(int) hand[0]] == (int) hand[1]) restoreHand(state, (int) hand[0]);
        }
    }

    private void shootArrow(CrowdState state, int slot) {
        restoreHand(state, slot);
        org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
        if (world == null || Double.isNaN(state.shotY[slot])) return;
        boolean isCrossbow = shooter(slot) == org.bukkit.Material.CROSSBOW;
        double dx = state.shotX[slot] - state.x[slot], dz = state.shotZ[slot] - state.z[slot];
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 1.0) return;

        double x = state.x[slot] + dx / flat * 0.9, y = state.y[slot] + 1.5, z = state.z[slot] + dz / flat * 0.9;
        if (!world.isChunkLoaded((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4)) return;
        double speed = isCrossbow ? 3.15 : 2.8;
        double ticks = Math.max(1.0, (flat - 0.9) / speed);

        org.bukkit.util.Vector velocity = new org.bukkit.util.Vector((state.shotX[slot] - x) / ticks,
                (state.shotY[slot] + 1.0 - y) / ticks + 0.025 * ticks, (state.shotZ[slot] - z) / ticks);
        if (isCrossbow && velocity.lengthSquared() > 1.0e-6) {
            velocity.normalize().multiply(3.15);
        } else {
            velocity.multiply(1.0 + 0.005 * ticks);
        }
        org.bukkit.entity.Arrow arrow = world.spawnArrow(new org.bukkit.Location(world, x, y, z), velocity,
                (float) (isCrossbow ? 3.15 : velocity.length()), spread(state, slot));
        net.minecraft.world.item.ItemStack bowNms = bowItemFor(slot);
        if (bowNms != null && !bowNms.isEmpty()) {
            org.bukkit.inventory.ItemStack bukkitBow = org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(bowNms);
            arrow.setWeapon(bukkitBow);
            int power = bukkitBow.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.POWER);
            if (power > 0) arrow.setDamage(2.0 + 0.5 * (power + 1));
            int punch = bukkitBow.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.PUNCH);
            if (punch > 0) arrow.setKnockbackStrength(punch);
            if (bukkitBow.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FLAME) > 0) arrow.setFireTicks(2000);
            int piercing = bukkitBow.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.PIERCING);
            if (piercing > 0) arrow.setPierceLevel(piercing);
        }
        arrow.setCritical(!isCrossbow);
        arrow.setPickupStatus(org.bukkit.entity.AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setPersistent(false);
        arrow.addScoreboardTag(ARROW_TAG);
        arrowsOut.add(new Object[] {arrow, tick + 100});
        if (isCrossbow) {
            world.playSound(new org.bukkit.Location(world, x, y, z), org.bukkit.Sound.ITEM_CROSSBOW_SHOOT, 1.0f, 1.0f);
        } else {
            forViewersOf(state, slot, viewer -> send(viewer, packets.bowShot(x, y, z, tick * 31L + slot)));
        }
    }

    private static float spread(CrowdState state, int slot) {
        SkillTier tier = SkillTier.of(state, slot);
        return tier == null ? 2.0f : (float) (7.0
                - 6.0 * tier.in(SkillTier.Discipline.BOW, state.combatSkillGenome[slot]).level());
    }

    private void startCartCombo(CrowdState state, int slot) {
        org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
        if (world == null) return;
        if (state.combatTargetPlayerId[slot] >= 0) playerPopTicks.remove(state.combatTargetPlayerId[slot]);
        int x = (int) Math.floor(state.cartX[slot]), y = (int) Math.floor(state.cartY[slot]),
                z = (int) Math.floor(state.cartZ[slot]);
        net.minecraft.world.item.ItemStack bow = bowItemFor(slot);
        org.bukkit.Material shooterMat = shooter(slot);
        boolean bowMode = state.flameBow[slot] != 0 || (!bow.isEmpty() && shooterMat == org.bukkit.Material.BOW);
        boolean crossbowMode = !bowMode && shooterMat == org.bukkit.Material.CROSSBOW && state.wraithMode[slot] == CrowdState.WRAITH_CART;
        Cart cart = new Cart();
        cart.slot = slot;
        cart.actorId = state.entityId[slot];
        cart.worldIndex = state.worldIndex[slot];
        cart.x = x + 0.5;
        cart.y = y;
        cart.z = z + 0.5;
        cart.start = tick;
        cart.bowMode = bowMode;
        cart.crossbowMode = crossbowMode;
        if (!bowMode) {
            if (!placeCartRail(state, cart, world)) return;
        } else {
            showInHand(state, slot, !bow.isEmpty() ? bow
                    : org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(new org.bukkit.inventory.ItemStack(org.bukkit.Material.BOW)));
        }
        burningCarts.add(cart);
    }

    private boolean placeCartRail(CrowdState state, Cart cart, org.bukkit.World world) {
        int x = (int) Math.floor(cart.x), y = (int) Math.floor(cart.y), z = (int) Math.floor(cart.z);
        if (!canPlaceBlockAt(state, cart.slot, world, x, y, z, true)) return false;
        org.bukkit.block.Block block = world.getBlockAt(x, y, z);
        if (!block.getType().isAir() || !block.getRelative(0, -1, 0).getType().isSolid()) return false;
        if (!permanentBlocks) temporaryBlocks.schedule(state.worldIndex[cart.slot], x, y, z, (short) block.getType().ordinal(),
                (short) org.bukkit.Material.RAIL.ordinal(), (int) tick, 200);
        block.setType(org.bukkit.Material.RAIL, false);
        terrain.markExternalBlockChange(block);
        world.playSound(block.getLocation(), org.bukkit.Sound.BLOCK_METAL_PLACE, 0.8f, 1.0f);
        forViewersOf(state, cart.slot, viewer -> send(viewer, packets.swing(state.entityId[cart.slot])));
        showInHand(state, cart.slot, org.bukkit.Material.RAIL);
        cart.railPlaced = true;
        cart.railTick = tick;
        return true;
    }

    private boolean placeCartFire(CrowdState state, Cart cart, org.bukkit.World world) {
        double dx = cart.x - state.x[cart.slot], dz = cart.z - state.z[cart.slot];
        double flat = Math.hypot(dx, dz);
        double off = flat > 1.0e-4 ? Math.min(0.45, flat * 0.25) : 0.0;
        double sx = flat > 1.0e-4 ? state.x[cart.slot] + dx / flat * off : state.x[cart.slot];
        double sy = state.y[cart.slot] + 1.55;
        double sz = flat > 1.0e-4 ? state.z[cart.slot] + dz / flat * off : state.z[cart.slot];
        double tx = cart.x, ty = cart.y + 0.30, tz = cart.z;
        int railX = (int) Math.floor(cart.x), railY = (int) Math.floor(cart.y), railZ = (int) Math.floor(cart.z);
        double eyeX = state.x[cart.slot], eyeY = state.y[cart.slot] + 1.62, eyeZ = state.z[cart.slot];
        int fx = Integer.MIN_VALUE, fy = railY, fz = 0;
        for (int step = 46; step >= 10; step--) {
            double f = step / 50.0;
            int cx = (int) Math.floor(sx + (tx - sx) * f);
            int cy = (int) Math.floor(sy + (ty - sy) * f);
            int cz = (int) Math.floor(sz + (tz - sz) * f);
            if (cx == railX && cz == railZ && cy == railY) continue;
            if (hasVanillaReachAndLos(eyeX, eyeY, eyeZ, world, cx, cy, cz, VANILLA_PLACE_REACH)
                    && isLookingAtBlock(state, cart.slot, cx, cy, cz, 0.35)) {
                org.bukkit.block.Block blk = world.getBlockAt(cx, cy, cz);
                if ((blk.getType().isAir() || blk.getType() == org.bukkit.Material.FIRE)
                        && blk.getRelative(0, -1, 0).getType().isSolid()) {
                    fx = cx; fy = cy; fz = cz;
                    break;
                }
            }
        }
        if (fx == Integer.MIN_VALUE) {
            for (int[] cand : new int[][] {
                    {railX - (int) Math.signum(dx), railZ},
                    {railX, railZ - (int) Math.signum(dz)},
                    {railX + 1, railZ}, {railX - 1, railZ}, {railX, railZ + 1}, {railX, railZ - 1}}) {
                int cx = cand[0], cz = cand[1];
                if (cx == railX && cz == railZ) continue;
                if (!hasVanillaReachAndLos(eyeX, eyeY, eyeZ, world, cx, railY, cz, VANILLA_PLACE_REACH)) continue;
                org.bukkit.block.Block blk = world.getBlockAt(cx, railY, cz);
                if ((blk.getType().isAir() || blk.getType() == org.bukkit.Material.FIRE)
                        && blk.getRelative(0, -1, 0).getType().isSolid()) {
                    fx = cx; fy = railY; fz = cz;
                    break;
                }
            }
        }
        if (fx == Integer.MIN_VALUE) return false;
        org.bukkit.block.Block fireBlock = world.getBlockAt(fx, fy, fz);
        if (fireBlock.getType() != org.bukkit.Material.FIRE) {
            if (!permanentBlocks) temporaryBlocks.schedule(state.worldIndex[cart.slot], fx, fy, fz,
                    (short) fireBlock.getType().ordinal(), (short) org.bukkit.Material.FIRE.ordinal(), (int) tick, 60);
            fireBlock.setType(org.bukkit.Material.FIRE, false);
            terrain.markExternalBlockChange(fireBlock);
        }
        showInHand(state, cart.slot, org.bukkit.Material.FLINT_AND_STEEL);
        forViewersOf(state, cart.slot, viewer -> send(viewer, packets.swing(state.entityId[cart.slot])));
        world.playSound(fireBlock.getLocation(), org.bukkit.Sound.ITEM_FLINTANDSTEEL_USE, 1.0f, 1.0f);
        cart.fireX = fx;
        cart.fireY = fy;
        cart.fireZ = fz;
        cart.firePlaced = true;
        return true;
    }

    private static boolean rayHitsBlock(double sx, double sy, double sz, double tx, double ty, double tz,
                                        int bx, int by, int bz) {
        for (int i = 0; i <= 48; i++) {
            double f = i / 48.0;
            if ((int) Math.floor(sx + (tx - sx) * f) == bx
                    && (int) Math.floor(sy + (ty - sy) * f) == by
                    && (int) Math.floor(sz + (tz - sz) * f) == bz) {
                return true;
            }
        }
        return false;
    }

    private void shootCartArrow(CrowdState state, Cart cart, org.bukkit.World world) {
        cart.arrowShot = true;
        double dx = cart.x - state.x[cart.slot], dz = cart.z - state.z[cart.slot];
        double flat = Math.hypot(dx, dz);
        double off = flat > 1.0e-4 ? Math.min(0.45, flat * 0.25) : 0.0;
        double sx = flat > 1.0e-4 ? state.x[cart.slot] + dx / flat * off : state.x[cart.slot];
        double sy = state.y[cart.slot] + 1.55;
        double sz = flat > 1.0e-4 ? state.z[cart.slot] + dz / flat * off : state.z[cart.slot];
        if (!world.getBlockAt((int) Math.floor(sx), (int) Math.floor(sy), (int) Math.floor(sz)).isPassable()) {
            sx = state.x[cart.slot];
            sy = state.y[cart.slot] + 1.62;
            sz = state.z[cart.slot];
        }
        if (!world.isChunkLoaded((int) Math.floor(sx) >> 4, (int) Math.floor(sz) >> 4)) return;
        double vx, vy, vz;
        float arrowSpeed;
        double targetAimY = cart.crossbowMode ? cart.y + 0.30 : cart.y + 0.42;
        if (cart.crossbowMode) {
            double aimPointX = cart.x, aimPointY = targetAimY, aimPointZ = cart.z;
            if (cart.firePlaced && !rayHitsBlock(sx, sy, sz, aimPointX, aimPointY, aimPointZ,
                    cart.fireX, cart.fireY, cart.fireZ)) {
                double midX = cart.fireX + 0.5, midY = cart.fireY + 0.45, midZ = cart.fireZ + 0.5;
                if (Math.hypot(midX - cart.x, midZ - cart.z) <= 1.25) {
                    aimPointX = cart.x * 0.72 + midX * 0.28;
                    aimPointY = targetAimY * 0.72 + midY * 0.28;
                    aimPointZ = cart.z * 0.72 + midZ * 0.28;
                }
            }
            double ax = aimPointX - sx, ay = aimPointY - sy, az = aimPointZ - sz;
            double dist = Math.max(0.1, Math.sqrt(ax * ax + ay * ay + az * az));
            double travelTicks = dist / 3.15;
            ay += 0.5 * 0.05 * travelTicks * travelTicks;
            double len = Math.max(0.1, Math.sqrt(ax * ax + ay * ay + az * az));
            vx = ax / len * 3.15;
            vy = ay / len * 3.15;
            vz = az / len * 3.15;
            arrowSpeed = 3.15f;
        } else {
            int flightTicks = hasClearRay(world, sx, sy + 0.5, sz, cart.x, cart.y + 2.8, cart.z) ? 14 : 10;
            double dragSum = 0.0, gravDrop = 0.0, gVel = 0.0, d = 1.0;
            for (int k = 0; k < flightTicks; k++) {
                dragSum += d;
                gravDrop += gVel;
                d *= 0.99;
                gVel = gVel * 0.99 - 0.05;
            }
            vx = (cart.x - sx) / dragSum;
            vy = (targetAimY - sy - gravDrop) / dragSum;
            vz = (cart.z - sz) / dragSum;
            arrowSpeed = (float) Math.max(0.1, Math.sqrt(vx * vx + vy * vy + vz * vz));
        }
        org.bukkit.util.Vector velocity = new org.bukkit.util.Vector(vx, vy, vz);
        org.bukkit.entity.Arrow arrow = world.spawnArrow(new org.bukkit.Location(world, sx, sy, sz), velocity,
                arrowSpeed, 0.0f);
        ((org.bukkit.craftbukkit.entity.CraftEntity) arrow).getHandle().setDeltaMovement(vx, vy, vz);
        net.minecraft.world.item.ItemStack bowNms = bowItemFor(cart.slot);
        boolean fire = state.flameBow[cart.slot] != 0
                || (cart.crossbowMode && cart.firePlaced
                && world.getBlockAt(cart.fireX, cart.fireY, cart.fireZ).getType() == org.bukkit.Material.FIRE
                && rayHitsBlock(sx, sy, sz, sx + vx * 2.0, sy + vy * 2.0, sz + vz * 2.0,
                cart.fireX, cart.fireY, cart.fireZ));
        if (bowNms != null && !bowNms.isEmpty()) {
            org.bukkit.inventory.ItemStack bukkitBow = org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(bowNms);
            arrow.setWeapon(bukkitBow);
            if (bukkitBow.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FLAME) > 0) fire = true;
            int piercing = bukkitBow.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.PIERCING);
            if (piercing > 0) arrow.setPierceLevel(piercing);
        }
        if (fire) arrow.setFireTicks(cart.crossbowMode ? 100 : 2000);
        arrow.setDamage(cart.crossbowMode ? 2.0 : 1.0);
        arrow.setCritical(false);
        arrow.setPickupStatus(org.bukkit.entity.AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setPersistent(false);
        arrow.addScoreboardTag(ARROW_TAG);
        arrowsOut.add(new Object[] {arrow, tick + 80});
        state.arrowsUsed[cart.slot]++;
        final double shotX = sx, shotY = sy, shotZ = sz;
        if (cart.crossbowMode) {
            world.playSound(new org.bukkit.Location(world, shotX, shotY, shotZ),
                    org.bukkit.Sound.ITEM_CROSSBOW_SHOOT, 1.0f, 1.0f);
        } else {
            forViewersOf(state, cart.slot, viewer -> send(viewer, packets.bowShot(shotX, shotY, shotZ, tick * 31L + cart.slot)));
        }
    }

    private void spawnCartMinecart(CrowdState state, Cart cart, org.bukkit.World world) {
        int bx = (int) Math.floor(cart.x), by = (int) Math.floor(cart.y), bz = (int) Math.floor(cart.z);
        double eyeX = state.x[cart.slot], eyeY = state.y[cart.slot] + 1.62, eyeZ = state.z[cart.slot];
        if (!hasVanillaReachAndLos(eyeX, eyeY, eyeZ, world, bx, by, bz, VANILLA_PLACE_REACH)) return;
        if (world.getBlockAt(bx, by, bz).getType() != org.bukkit.Material.RAIL) return;
        showInHand(state, cart.slot, org.bukkit.Material.TNT_MINECART);
        forViewersOf(state, cart.slot, viewer -> send(viewer, packets.swing(state.entityId[cart.slot])));
        org.bukkit.Location at = new org.bukkit.Location(world, cart.x, cart.y + 0.0625, cart.z);
        org.bukkit.entity.minecart.ExplosiveMinecart minecart = world.spawn(at, org.bukkit.entity.minecart.ExplosiveMinecart.class);
        router.tagMinecart(minecart, spared(state, cart.slot), cartPower, cartBreaksBlocks);
        cart.realCart = minecart;
        cart.cartSpawned = true;
    }

    private void burnCarts() {
        for (var it = burningCarts.iterator(); it.hasNext(); ) {
            Cart cart = it.next();
            CrowdState state = arena.current();
            long age = tick - cart.start;
            boolean alive = state.entityId[cart.slot] == cart.actorId
                    && (state.flags[cart.slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) == CrowdState.ACTIVE;
            org.bukkit.World world = terrain.worldAt(cart.worldIndex);

            if (!alive || world == null) {
                pullRail(world, cart);
                it.remove();
                continue;
            }
            if (cart.bowMode) {
                if (age == 4 && !cart.arrowShot) {
                    shootCartArrow(state, cart, world);
                } else if (age >= 8 && !cart.railPlaced) {
                    if (!placeCartRail(state, cart, world) && age >= 12) {
                        it.remove();
                        restoreHand(state, cart.slot);
                    }
                } else if (cart.railPlaced && !cart.cartSpawned && tick >= cart.railTick + 3) {
                    spawnCartMinecart(state, cart, world);
                    if (!cart.cartSpawned && age >= 15) {
                        pullRail(world, cart);
                        it.remove();
                        restoreHand(state, cart.slot);
                    }
                } else if (cart.cartSpawned) {
                    if (cart.realCart == null || cart.realCart.isDead() || !cart.realCart.isValid()) {
                        it.remove();
                        restoreHand(state, cart.slot);
                    } else if (age >= 42) {
                        it.remove();
                        restoreHand(state, cart.slot);
                    }
                }
            } else if (cart.crossbowMode) {
                if (age >= 1 && cart.railPlaced && !cart.cartSpawned) {
                    spawnCartMinecart(state, cart, world);
                } else if (age == 2 && cart.cartSpawned && cart.realCart != null && cart.realCart.isValid() && !cart.firePlaced) {
                    placeCartFire(state, cart, world);
                } else if (age >= 3 && cart.cartSpawned && cart.realCart != null && cart.realCart.isValid() && !cart.arrowShot) {
                    net.minecraft.world.item.ItemStack xbow = bowItemFor(cart.slot);
                    showInHand(state, cart.slot, !xbow.isEmpty() ? xbow
                            : org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(new org.bukkit.inventory.ItemStack(org.bukkit.Material.CROSSBOW)));
                    shootCartArrow(state, cart, world);
                    state.crossbow[cart.slot] = CrowdState.CROSSBOW_EMPTY;
                } else if (cart.cartSpawned) {
                    if (cart.realCart == null || cart.realCart.isDead() || !cart.realCart.isValid() || age >= 24) {
                        it.remove();
                        restoreHand(state, cart.slot);
                    }
                } else if (age >= 8) {
                    pullRail(world, cart);
                    it.remove();
                    restoreHand(state, cart.slot);
                }
            } else {
                if (age == 4 && cart.railPlaced && !cart.cartSpawned) {
                    spawnCartMinecart(state, cart, world);
                } else if (age == 10 && cart.cartSpawned && cart.realCart != null && cart.realCart.isValid()) {
                    showInHand(state, cart.slot, org.bukkit.Material.FLINT_AND_STEEL);
                    forViewersOf(state, cart.slot, viewer -> send(viewer, packets.swing(state.entityId[cart.slot])));
                    world.playSound(cart.realCart.getLocation(), org.bukkit.Sound.ITEM_FLINTANDSTEEL_USE, 1.0f, 1.0f);
                    world.spawnParticle(org.bukkit.Particle.FLAME, cart.x, cart.y + 0.5, cart.z, 12, 0.2, 0.1, 0.2, 0.01);
                    cart.realCart.ignite();
                } else if (cart.cartSpawned && (cart.realCart == null || cart.realCart.isDead() || !cart.realCart.isValid() || age >= 40)) {
                    it.remove();
                    restoreHand(state, cart.slot);
                }
            }
        }
    }

    private static final class CreeperMove {
        public int slot, actorId, worldIndex;        public CreeperTech.Move move;        public long start;        public double fromX, fromY, fromZ, aimX, aimY, aimZ, dirX, dirZ;        public int creeperA = -1, creeperB = -1, tntA = -1, tntB = -1;        public boolean launched, launchedB, fired;        public int flight, lobAt, blastAt;        public double px, py, pz, vx, vy, vz;    }

    private final java.util.List<CreeperMove> creeperMoves = new java.util.ArrayList<>();
    private static final double CREEPER_BLAST = 3.0, TNT_BLAST = 4.0;

    private void startCreeperMove(CrowdState state, int slot) {
        org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
        if (world == null || state.creeperMove[slot] <= 0
                || state.creeperMove[slot] >= CreeperTech.Move.values().length) return;
        CreeperMove go = new CreeperMove();
        go.slot = slot;
        go.actorId = state.entityId[slot];
        go.worldIndex = state.worldIndex[slot];
        go.move = CreeperTech.Move.values()[state.creeperMove[slot]];

        go.start = tick + 1;
        go.fromX = state.x[slot];
        go.fromY = state.y[slot];
        go.fromZ = state.z[slot];
        go.aimX = state.creeperX[slot];
        go.aimY = state.creeperY[slot];
        go.aimZ = state.creeperZ[slot];
        double dx = go.aimX - go.fromX, dz = go.aimZ - go.fromZ, d = Math.max(1.0e-6, Math.hypot(dx, dz));
        go.dirX = dx / d;
        go.dirZ = dz / d;
        double apart = d;
        boolean lob = go.move != CreeperTech.Move.CANNON || apart > 9.0;
        go.flight = CreeperTech.flightTicks(apart, lob) + (go.move == CreeperTech.Move.DOUBLE_CANNON ? 6 : 0);
        if (go.move == CreeperTech.Move.CREEPER_THROW) go.flight = Math.min(16, go.flight);

        go.lobAt = go.move == CreeperTech.Move.CANNON && !lob ? 3 : go.move == CreeperTech.Move.DOUBLE_CANNON ? 16 : 10;
        go.blastAt = go.lobAt + 8;
        if (go.move == CreeperTech.Move.TNT_CANNON) {

            long h = go.actorId * 0x9E3779B97F4A7C15L + tick;
            go.aimX += ((h >>> 8 & 0xff) / 255.0 - 0.5) * 4.0;
            go.aimZ += ((h >>> 20 & 0xff) / 255.0 - 0.5) * 4.0;
        }
        creeperMoves.add(go);
    }

    private int ephemeral() { return 1_400_000_000 + (pearlIds++ & 0xffff); }

    private void runCreeperMoves() {
        for (var it = creeperMoves.iterator(); it.hasNext(); ) {
            CreeperMove go = it.next();
            CrowdState state = arena.current();
            long age = tick - go.start;
            org.bukkit.World world = terrain.worldAt(go.worldIndex);
            boolean alive = state.entityId[go.slot] == go.actorId
                    && (state.flags[go.slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) == CrowdState.ACTIVE;

            if (!alive || world == null || age > 120) {
                for (int id : new int[] {go.creeperA, go.creeperB, go.tntA, go.tntB})
                    if (id >= 0) pearlsInFlight.add(new long[] {id, tick});
                it.remove();
                continue;
            }
            if (go.move == CreeperTech.Move.WEB) { web(state, go, world, age, it); continue; }
            if (go.move == CreeperTech.Move.JUMP_PAD) { jumpPad(state, go, world, age, it); continue; }
            if (go.move == CreeperTech.Move.CREEPER_THROW) { throwCreeper(state, go, world, age, it); continue; }
            cannon(state, go, world, age, it);
        }
    }

    private void showAt(CrowdState state, CreeperMove go, Packet<?> packet) {
        forViewersOf(state, go.slot, viewer -> send(viewer, packet));
    }

    private void remove(int id) { if (id >= 0) pearlsInFlight.add(new long[] {id, tick}); }

    private void cannon(CrowdState state, CreeperMove go, org.bukkit.World world, long age,
                        java.util.Iterator<CreeperMove> it) {
        boolean tntOnly = go.move == CreeperTech.Move.TNT_CANNON;
        double cx = go.fromX + go.dirX * 2.0, cz = go.fromZ + go.dirZ * 2.0, cy = go.fromY;
        double sideX = -go.dirZ * 2.5, sideZ = go.dirX * 2.5;
        if (age == 0) {
            go.creeperA = ephemeral();
            if (tntOnly) {
                go.tntA = ephemeral();
                showAt(state, go, packets.primedTnt(go.tntA, cx, cy, cz, Vec3.ZERO));
                showInHand(state, go.slot, org.bukkit.Material.TNT);
                world.playSound(new org.bukkit.Location(world, cx, cy, cz), org.bukkit.Sound.ENTITY_TNT_PRIMED, 1.0f, 1.0f);
            } else {
                showAt(state, go, packets.creeper(go.creeperA, cx, cy, cz));
                showInHand(state, go.slot, org.bukkit.Material.CREEPER_SPAWN_EGG);
                world.playSound(new org.bukkit.Location(world, cx, cy, cz), org.bukkit.Sound.ENTITY_CREEPER_PRIMED, 1.0f, 1.0f);
                if (go.move == CreeperTech.Move.DOUBLE_CANNON) {
                    go.creeperB = ephemeral();
                    showAt(state, go, packets.creeper(go.creeperB, cx + sideX, cy, cz + sideZ));
                }
            }
            forViewersOf(state, go.slot, viewer -> send(viewer, packets.swing(go.actorId)));
        }

        if (age == go.lobAt - 1 && !tntOnly) {
            go.tntA = ephemeral();
            showAt(state, go, packets.primedTnt(go.tntA, cx + go.dirX, cy, cz + go.dirZ, Vec3.ZERO));
            showInHand(state, go.slot, org.bukkit.Material.TNT);
        }
        if (tntOnly && age == go.lobAt - 1) {
            go.tntB = ephemeral();
            showAt(state, go, packets.primedTnt(go.tntB, cx + go.dirX, cy, cz + go.dirZ, Vec3.ZERO));
        }
        if (age == go.lobAt && !go.launched) {
            go.launched = true;

            blastAt(state, go, world, cx, cy + 0.5, cz, tntOnly ? (float) TNT_BLAST : (float) CREEPER_BLAST);
            if (go.move == CreeperTech.Move.DOUBLE_CANNON)
                blastAt(state, go, world, cx + sideX, cy + 0.5, cz + sideZ, (float) CREEPER_BLAST);
            remove(go.creeperA); remove(go.creeperB);
            if (tntOnly) remove(go.tntA);
            int thrown = tntOnly ? go.tntB : go.tntA;
            remove(thrown);
            go.tntA = ephemeral();
            double sx = cx + go.dirX, sy = cy + 0.5, sz = cz + go.dirZ;
            double[] v = CreeperTech.lob(go.aimX - sx, go.aimY + 0.5 - sy, go.aimZ - sz, go.flight);
            showAt(state, go, packets.primedTnt(go.tntA, sx, sy, sz, new Vec3(v[0], v[1], v[2])));
            restoreHand(state, go.slot);
            if (go.move == CreeperTech.Move.DUNK) {

                go.tntB = ephemeral();
                double[] w = CreeperTech.lob(go.aimX - sx, go.aimY + 0.5 - sy, go.aimZ - sz, go.flight + 8);
                showAt(state, go, packets.primedTnt(go.tntB, sx, sy, sz, new Vec3(w[0], w[1], w[2])));
            }
        }
        if (go.launched && !go.fired && age >= go.lobAt + go.flight) {
            go.fired = true;
            remove(go.tntA);
            blastAt(state, go, world, go.aimX, go.aimY + 0.5, go.aimZ, (float) TNT_BLAST);
        }
        if (go.move == CreeperTech.Move.DUNK && go.fired && !go.launchedB && age >= go.lobAt + go.flight + 8) {
            go.launchedB = true;
            remove(go.tntB);
            blastAt(state, go, world, go.aimX, go.aimY + 0.5, go.aimZ, (float) TNT_BLAST);
        }
        if (go.fired && (go.move != CreeperTech.Move.DUNK || go.launchedB)) it.remove();
    }

    private void throwCreeper(CrowdState state, CreeperMove go, org.bukkit.World world, long age,
                              java.util.Iterator<CreeperMove> it) {
        final int hitAt = 4;
        if (age == 0) {
            go.px = go.fromX + go.dirX * 1.5;
            go.py = go.fromY;
            go.pz = go.fromZ + go.dirZ * 1.5;
            go.creeperA = ephemeral();
            showAt(state, go, packets.creeper(go.creeperA, go.px, go.py, go.pz));
            showInHand(state, go.slot, org.bukkit.Material.CREEPER_SPAWN_EGG);
            world.playSound(new org.bukkit.Location(world, go.px, go.py, go.pz), org.bukkit.Sound.ENTITY_CREEPER_PRIMED, 1.0f, 1.0f);
            forViewersOf(state, go.slot, viewer -> send(viewer, packets.swing(go.actorId)));
        }
        if (age == hitAt) {

            forViewersOf(state, go.slot, viewer -> send(viewer, packets.swing(go.actorId)));
            restoreHand(state, go.slot);
            go.py += 0.6;
            showAt(state, go, packets.move(go.creeperA, (short) 0, (short) Math.round(0.6 * 4096.0), (short) 0,
                    (byte) 0, (byte) 0, false));
            double[] v = CreeperTech.lob(go.aimX - go.px, go.aimY + 0.3 - go.py, go.aimZ - go.pz, go.flight);
            go.vx = v[0]; go.vy = v[1]; go.vz = v[2];
        }
        if (age > hitAt && age <= hitAt + go.flight) {
            double prevX = go.px, prevY = go.py, prevZ = go.pz;
            go.vy -= 0.04;
            go.px += go.vx; go.py += go.vy; go.pz += go.vz;
            go.vx *= 0.98; go.vy *= 0.98; go.vz *= 0.98;
            short dx = (short) Math.max(-Short.MAX_VALUE, Math.min(Short.MAX_VALUE, Math.round((go.px - prevX) * 4096.0)));
            short dy = (short) Math.max(-Short.MAX_VALUE, Math.min(Short.MAX_VALUE, Math.round((go.py - prevY) * 4096.0)));
            short dz = (short) Math.max(-Short.MAX_VALUE, Math.min(Short.MAX_VALUE, Math.round((go.pz - prevZ) * 4096.0)));
            showAt(state, go, packets.move(go.creeperA, dx, dy, dz, (byte) 0, (byte) 0, false));
        }
        if (age >= hitAt + go.flight) {
            remove(go.creeperA);
            blastAt(state, go, world, go.aimX, go.aimY + 0.5, go.aimZ, (float) CREEPER_BLAST);
            it.remove();
        }
    }

    private void layWeb(CrowdState state, int slot) {
        org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
        if (world == null) return;
        int x = (int) Math.floor(state.creeperX[slot]), y = (int) Math.floor(state.creeperY[slot]), z = (int) Math.floor(state.creeperZ[slot]);
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return;
        boolean placed = false;
        for (int dy = 0; dy <= 1; dy++) {
            if (!canPlaceBlockAt(state, slot, world, x, y + dy, z, true)) continue;
            org.bukkit.block.Block block = world.getBlockAt(x, y + dy, z);
            if (!block.getType().isAir()) continue;
            temporaryBlocks.schedule(state.worldIndex[slot], x, y + dy, z, (short) block.getType().ordinal(),
                    (short) org.bukkit.Material.COBWEB.ordinal(), (int) tick, 80);
            block.setType(org.bukkit.Material.COBWEB, false);
            terrain.markExternalBlockChange(block);
            placed = true;
        }
        if (placed) {
            int id = state.entityId[slot];
            forViewersOf(state, slot, viewer -> send(viewer, packets.swing(id)));
        }
    }

    private void web(CrowdState state, CreeperMove go, org.bukkit.World world, long age,
                     java.util.Iterator<CreeperMove> it) {
        double wx = Math.floor(go.fromX + go.dirX * 1.6) + 0.5, wz = Math.floor(go.fromZ + go.dirZ * 1.6) + 0.5;
        int by = (int) Math.floor(go.fromY);
        if (age == 0) {
            org.bukkit.block.Block block = world.getBlockAt((int) Math.floor(wx), by, (int) Math.floor(wz));
            if (canPlaceBlockAt(state, go.slot, world, block.getX(), by, block.getZ(), true) && block.getType().isAir()) {
                temporaryBlocks.schedule(go.worldIndex, block.getX(), by, block.getZ(), (short) block.getType().ordinal(),
                        (short) org.bukkit.Material.COBWEB.ordinal(), (int) tick, 50);
                block.setType(org.bukkit.Material.COBWEB, false);
                terrain.markExternalBlockChange(block);
            }
            go.tntA = ephemeral();
            showAt(state, go, packets.primedTnt(go.tntA, wx, by, wz, Vec3.ZERO));
            world.playSound(new org.bukkit.Location(world, wx, by, wz), org.bukkit.Sound.ENTITY_TNT_PRIMED, 1.0f, 1.0f);
            showInHand(state, go.slot, org.bukkit.Material.TNT);
            forViewersOf(state, go.slot, viewer -> send(viewer, packets.swing(go.actorId)));
        }
        if (age == 4) restoreHand(state, go.slot);
        if (age >= 20) {
            remove(go.tntA);
            blastAt(state, go, world, wx, by + 0.5, wz, (float) TNT_BLAST);
            it.remove();
        }
    }

    private void jumpPad(CrowdState state, CreeperMove go, org.bukkit.World world, long age,
                         java.util.Iterator<CreeperMove> it) {
        double px = go.fromX - go.dirX * 0.8, pz = go.fromZ - go.dirZ * 0.8;
        if (age == 0) {
            go.creeperA = ephemeral();
            go.tntA = ephemeral();
            showAt(state, go, packets.creeper(go.creeperA, px, go.fromY, pz));
            showAt(state, go, packets.primedTnt(go.tntA, px - go.dirZ * 0.6, go.fromY, pz + go.dirX * 0.6, Vec3.ZERO));
            showInHand(state, go.slot, org.bukkit.Material.CREEPER_SPAWN_EGG);
        }
        if (age >= 8) {
            remove(go.creeperA); remove(go.tntA);
            org.bukkit.Location at = new org.bukkit.Location(world, px, go.fromY + 0.2, pz);

            world.createExplosion(at, 0.0f, false, false);
            world.spawnParticle(org.bukkit.Particle.EXPLOSION, at, 2, 0.2, 0.1, 0.2, 0.0);
            world.playSound(at, org.bukkit.Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.0f);
            KnockbackRules.push(state, go.slot, -go.dirX * 0.9, 1.0, -go.dirZ * 0.9);
            state.flags[go.slot] &= ~CrowdState.GROUNDED;

            NpcDamage.hurt(state, go.slot, DamageKind.EXPLOSION, 3.0f, NpcDamage.EXTERNAL);
            restoreHand(state, go.slot);
            it.remove();
        }
    }

    private void blastAt(CrowdState state, CreeperMove go, org.bukkit.World world, double x, double y, double z,
                         float power) {
        org.bukkit.Location at = new org.bukkit.Location(world, x, y, z);
        world.createExplosion(at, power, false, cartBreaksBlocks);
        router.cartBlast(world, x, y, z, power, spared(state, go.slot));
    }

    private static final class Crystal {
        public int slot, actorId, entity, worldIndex, step;        public boolean anchor;        public float x, y, z;        public long start;    }

    private void layObsidian(CrowdState state, int slot) {
        org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
        if (world == null) return;
        Crystal crystal = new Crystal();
        crystal.slot = slot;
        crystal.actorId = state.entityId[slot];
        crystal.entity = 1_400_000_000 + (pearlIds++ & 0xffff);
        crystal.worldIndex = state.worldIndex[slot];
        crystal.step = HumanMovementKernel.crystalStep(state, slot);
        crystal.anchor = state.blastKind[slot] == 1;

        if (crystal.anchor && world.getEnvironment() == org.bukkit.World.Environment.NETHER) return;
        crystal.x = state.crystalX[slot];
        crystal.y = state.crystalY[slot];
        crystal.z = state.crystalZ[slot];
        crystal.start = tick;
        int x = (int) Math.floor(crystal.x), y = (int) Math.floor(crystal.y), z = (int) Math.floor(crystal.z);
        if (!canPlaceBlockAt(state, slot, world, x, y, z, true)) return;
        org.bukkit.block.Block block = world.getBlockAt(x, y, z);
        if (!block.getType().isAir() || someoneIn(state, -1, world, x, y, z)) return;
        temporaryBlocks.schedule(crystal.worldIndex, x, y, z, (short) block.getType().ordinal(),
                (short) base(crystal).ordinal(), (int) tick, CRYSTAL_OBSIDIAN_TICKS);
        block.setType(base(crystal), false);
        terrain.markExternalBlockChange(block);
        world.playSound(block.getLocation(), org.bukkit.Sound.BLOCK_STONE_PLACE, 1.0f, 0.8f);
        showInHand(state, slot, base(crystal));
        crystals.add(crystal);
    }

    private static org.bukkit.Material base(Crystal crystal) {
        return crystal.anchor ? org.bukkit.Material.RESPAWN_ANCHOR : org.bukkit.Material.OBSIDIAN;
    }

    private void charge(CrowdState state, Crystal crystal, org.bukkit.World world) {
        showInHand(state, crystal.slot, org.bukkit.Material.GLOWSTONE);
        org.bukkit.block.Block block = world.getBlockAt((int) Math.floor(crystal.x), (int) Math.floor(crystal.y),
                (int) Math.floor(crystal.z));
        if (block.getType() != org.bukkit.Material.RESPAWN_ANCHOR) return;
        var data = (org.bukkit.block.data.type.RespawnAnchor) block.getBlockData();
        data.setCharges(1);
        block.setBlockData(data, false);
        world.playSound(block.getLocation(), org.bukkit.Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1.0f, 1.0f);
    }

    private void setOffCrystals() {
        for (var it = crystals.iterator(); it.hasNext(); ) {
            Crystal crystal = it.next();
            CrowdState state = arena.current();
            long age = tick - crystal.start;
            boolean alive = state.entityId[crystal.slot] == crystal.actorId
                    && (state.flags[crystal.slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) == CrowdState.ACTIVE;
            org.bukkit.World world = terrain.worldAt(crystal.worldIndex);
            if (!alive || world == null) {
                pearlsInFlight.add(new long[] {crystal.entity, tick});
                it.remove();
                continue;
            }
            if (age == crystal.step && crystal.anchor) {
                charge(state, crystal, world);
            } else if (age == crystal.step) {
                showInHand(state, crystal.slot, org.bukkit.Material.END_CRYSTAL);
                forViewersOf(state, crystal.slot, viewer -> send(viewer,
                        packets.endCrystal(crystal.entity, crystal.x, crystal.y + 1.0, crystal.z)));
            } else if (age >= crystal.step * 2L) {
                pearlsInFlight.add(new long[] {crystal.entity, tick});
                it.remove();
                restoreHand(state, crystal.slot);

                org.bukkit.Location at = new org.bukkit.Location(world, crystal.x,
                        crystal.y + (crystal.anchor ? 0.5 : 1.0), crystal.z);
                float power = crystal.anchor ? ANCHOR_POWER : crystalPower;
                if (crystal.anchor) {
                    org.bukkit.block.Block block = at.getBlock();
                    if (block.getType() == org.bukkit.Material.RESPAWN_ANCHOR) {
                        block.setType(org.bukkit.Material.AIR, false);
                        terrain.markExternalBlockChange(block);
                    }
                }
                world.createExplosion(at, power, false, crystalBreaksBlocks);
                router.cartBlast(world, at.getX(), at.getY(), at.getZ(), power, spared(state, crystal.slot));
            }
        }
    }

    private int spared(CrowdState state, int slot) {
        return nullSparesNull && state.rank[slot] > 0 ? slot : -1;
    }

    private void pullRail(org.bukkit.World world, Cart cart) {
        if (world == null) return;
        org.bukkit.block.Block block = world.getBlockAt((int) Math.floor(cart.x), (int) Math.floor(cart.y),
                (int) Math.floor(cart.z));
        if (block.getType() != org.bukkit.Material.RAIL) return;
        block.setType(org.bukkit.Material.AIR, false);
        terrain.markExternalBlockChange(block);
    }

    private void forViewersOf(CrowdState state, int slot, java.util.function.Consumer<Player> action) {
        for (int v = 0; v < MAX_VIEWERS; v++) {
            if (viewers[v] != null && viewers[v].isOnline() && viewerStates[v] != null
                    && viewerStates[v].isVisible(slot, state.entityId[slot])) action.accept(viewers[v]);
        }
    }

    private net.minecraft.world.item.ItemStack bowItemFor(int slot) {
        LoadoutRegistry.Kit kit = actorKits[slot];
        if (kit == null) return net.minecraft.world.item.ItemStack.EMPTY;
        for (int i = 0; i < CrowdState.HOTBAR_SIZE; i++) {
            byte kind = kit.hotbarItemKind(i);
            if (kind == ItemKinds.BOW || kind == ItemKinds.CROSSBOW) return kit.hotbarItem(i);
        }
        return net.minecraft.world.item.ItemStack.EMPTY;
    }

    private org.bukkit.Material shooter(int slot) {
        LoadoutRegistry.Kit kit = actorKits[slot];
        if (kit != null) {
            for (int i = 0; i < CrowdState.HOTBAR_SIZE; i++) {
                byte kind = kit.hotbarItemKind(i);
                if (kind == ItemKinds.BOW) return org.bukkit.Material.BOW;
                if (kind == ItemKinds.CROSSBOW) return org.bukkit.Material.CROSSBOW;
            }
        }
        String key = kit == null ? null : kit.supplies().shooter();
        org.bukkit.Material material = key == null ? null : org.bukkit.Material.matchMaterial(key);
        return material != null ? material : org.bukkit.Material.BOW;
    }

    private org.bukkit.Material buildingBlock(int slot) {
        String key = actorKits[slot] == null ? null : actorKits[slot].supplies().block();
        org.bukkit.Material material = key == null ? null : org.bukkit.Material.matchMaterial(key);
        return material != null ? material : org.bukkit.Material.COBBLESTONE;
    }

    private void showInHand(CrowdState state, int slot, org.bukkit.Material material) {
        var item = org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(new org.bukkit.inventory.ItemStack(material));
        forViewersOf(state, slot, viewer -> send(viewer, packets.mainHand(state.entityId[slot], item)));
    }

    private void showInHand(CrowdState state, int slot, net.minecraft.world.item.ItemStack stack) {
        var item = ActorLoadoutPackets.shown(stack, glint);
        forViewersOf(state, slot, viewer -> send(viewer, packets.mainHand(state.entityId[slot], item)));
    }

    private void throwPearl(CrowdState state, int slot) {
        int ticks = state.pearlTimer[slot];
        double x = state.x[slot], y = state.y[slot] + 1.5, z = state.z[slot];
        double[] aim = PearlFlight.velocity(new double[] {x, y, z},
                new double[] {state.pearlX[slot], state.pearlY[slot], state.pearlZ[slot]}, ticks);
        Vec3 velocity = new Vec3(aim[0], aim[1], aim[2]);
        int pearl = 1_400_000_000 + (pearlIds++ & 0xffff);
        for (int v = 0; v < MAX_VIEWERS; v++) {
            if (viewers[v] == null || !viewers[v].isOnline() || viewerStates[v] == null
                    || !viewerStates[v].isVisible(slot, state.entityId[slot])) continue;
            send(viewers[v], packets.pearl(pearl, x, y, z, velocity));
            send(viewers[v], packets.pearlThrow(x, y, z, tick * 31L + slot));
        }
        pearlsInFlight.add(new long[] {pearl, tick + ticks});
    }

    private boolean dropsKit(CrowdState state, int slot) {
        org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
        return dropItems && world != null
                && world.isChunkLoaded((int) Math.floor(state.x[slot]) >> 4, (int) Math.floor(state.z[slot]) >> 4)
                && !((org.bukkit.craftbukkit.CraftWorld) world).getHandle().getGameRules()
                .get(net.minecraft.world.level.gamerules.GameRules.KEEP_INVENTORY);
    }

    private void dropInventory(CrowdState state, int slot) {
        java.util.List<org.bukkit.inventory.ItemStack> picked = carried[slot];
        carried[slot] = null;
        if (!dropsKit(state, slot)) return;
        org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
        ServerLevel level = ((org.bukkit.craftbukkit.CraftWorld) world).getHandle();
        org.bukkit.Location at = new org.bukkit.Location(world, state.x[slot], state.y[slot] + 1.32, state.z[slot]);
        LoadoutRegistry.Kit kit = actorKits[slot];
        if (kit != null) {

            int totems = state.totemCharges[slot] + state.totemReserve[slot];
            for (int i = 0; i < CrowdState.HOTBAR_SIZE + 5; i++) {
                if (i >= CrowdState.HOTBAR_SIZE && i < CrowdState.HOTBAR_SIZE + 4
                        && (state.armorBrokenMask[slot] & (1 << (i - CrowdState.HOTBAR_SIZE))) != 0)
                    continue;
                net.minecraft.world.item.ItemStack stack = i < CrowdState.HOTBAR_SIZE
                        ? kit.hotbarItem(i) : kit.armorItem(i - CrowdState.HOTBAR_SIZE);
                if (stack.isEmpty() || net.minecraft.world.item.enchantment.EnchantmentHelper.has(stack,
                        net.minecraft.world.item.enchantment.EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP))
                    continue;
                net.minecraft.world.item.ItemStack drop = stack.copy();
                if (drop.is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING)) {
                    int count = Math.min(totems, drop.getCount());
                    totems -= count;
                    if (count <= 0) continue;
                    drop.setCount(count);
                }
                scatter(level, at, org.bukkit.craftbukkit.inventory.CraftItemStack.asBukkitCopy(drop));
            }
        }
        if (picked != null) for (org.bukkit.inventory.ItemStack stack : picked) scatter(level, at, stack);
    }

    private void scatter(ServerLevel level, org.bukkit.Location at, org.bukkit.inventory.ItemStack stack) {
        double[] velocity = DeathRules.scatter(level.getRandom().nextFloat(), level.getRandom().nextFloat());
        at.getWorld().dropItem(at, stack, item -> {
            item.setPickupDelay(40);
            item.setVelocity(new org.bukkit.util.Vector(velocity[0], velocity[1], velocity[2]));
        });
    }

    private void removeBodies(CrowdState state, int activeCount) {
        for (int slot = 0; slot < activeCount; slot++) {
            if ((state.flags[slot] & CrowdState.DEAD) == 0) {
                bodyRemoved[slot] = false;
                continue;
            }
            if (bodyRemoved[slot] || !DeathRules.bodyGone(state.deathTicks[slot], state.respawnDelayTicks)) continue;
            bodyRemoved[slot] = true;
            int id = state.entityId[slot];
            for (int v = 0; v < MAX_VIEWERS; v++) {
                Player viewer = viewers[v];
                if (viewer == null || !viewer.isOnline() || viewerStates[v] == null
                        || !viewerStates[v].isVisible(slot, id)) continue;
                send(viewer, packets.poof(id));
                send(viewer, new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(id));
            }
        }
    }

    private void announceDeath(CrowdState state, int slot) {
        String victim = npcName(slot);
        DamageKind kind = DamageKind.byOrdinal(state.damageKind[slot]);
        int attacker = state.attackerSlot[slot];
        Component killer = null, weapon = null;
        if (attacker >= 0) killer = Component.text(npcName(attacker) == null ? "NPC" : npcName(attacker));
        else if (attacker == NpcDamage.EXTERNAL) {
            killer = killerNames[slot];
            weapon = weaponNames[slot];
        }
        Component credit = null;
        if (tick - creditTick[slot] <= 100) {
            if (creditNames[slot] != null) credit = creditNames[slot];
            else if (creditSlot[slot] >= 0 && state.entityId[creditSlot[slot]] == creditEntity[slot]
                    && npcName(creditSlot[slot]) != null)
                credit = Component.text(npcName(creditSlot[slot]));
        }
        Bukkit.broadcast(DeathMessages.of(kind, Component.text(victim == null ? "NPC" : victim), killer,
                credit, weapon, state.lastHurt[slot] + 3.0));
    }

    private void respawnForViewers(CrowdState state, int slot) {
        int id = state.entityId[slot];
        killerNames[slot] = weaponNames[slot] = creditNames[slot] = null;
        creditSlot[slot] = -1;
        sharedFlagsSent[slot] = 0;
        clearDigProgress(state, slot);
        LoadoutRegistry.Kit kit = actorKits[slot];
        if (kit == null || actorLoadoutPackets[slot] == null) return;
        applyKitStats(state, slot, kit);
        waterMlgActive[slot] = false;
        waterMlgIsWebDrain[slot] = false;
        waterMlgScoopTick[slot] = -1L;
        waterMlgEmptySlot[slot] = -1;
        pendingHitWebTicks[slot] = 0;
        pendingHitWebPlayerId[slot] = -1;
        pendingWebDrainTicks[slot] = 0;
        offhandSent[slot] = offhandLook(state, slot);
        resend(state, slot, false);
    }

    private void resend(CrowdState state, int slot, boolean renamed) {
        int id = state.entityId[slot];
        LoadoutRegistry.Kit kit = actorKits[slot];
        for (int v = 0; v < MAX_VIEWERS; v++) {
            Player viewer = viewers[v];
            if (viewer == null || !viewer.isOnline() || viewerStates[v] == null
                    || !viewerStates[v].isVisible(slot, id)) continue;
            send(viewer, new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(id));

            if (renamed) send(viewer, packets.playerInfoRemove(profileId(slot)));
            for (Packet<?> packet : packets.spawn(id, profileId(slot), npcName(slot), state.x[slot], state.y[slot],
                    state.z[slot], state.yaw[slot], state.pitch[slot], false, (byte) 0,
                    skinTexture(slot, kit), skinSignature(slot, kit))) send(viewer, packet);
            send(viewer, actorLoadoutPackets[slot].initialEquipment());
            if (state.armorBrokenMask[slot] != 0) {
                Packet<?> broken = brokenArmorPacket(id, state.armorBrokenMask[slot]);
                if (broken != null) send(viewer, broken);
            }
            if (offhandLook(state, slot) != 0) send(viewer, offhandPacket(state, slot));
            send(viewer, teamPackets.membershipPacket(stateTeam(state, slot), java.util.List.of(npcName(slot))));
            sentX[v][slot] = state.x[slot];
            sentY[v][slot] = state.y[slot];
            sentZ[v][slot] = state.z[slot];
            lastExactTick[v][slot] = tick;
        }
    }

    private static Packet<?> brokenArmorPacket(int entityId, byte mask) {
        if (mask == 0) return null;
        java.util.List<com.mojang.datafixers.util.Pair<net.minecraft.world.entity.EquipmentSlot, net.minecraft.world.item.ItemStack>> list = new java.util.ArrayList<>(4);
        net.minecraft.world.entity.EquipmentSlot[] slots = {
                net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS,
                net.minecraft.world.entity.EquipmentSlot.FEET
        };
        for (int i = 0; i < 4; i++) {
            if ((mask & (1 << i)) != 0) {
                list.add(com.mojang.datafixers.util.Pair.of(slots[i], net.minecraft.world.item.ItemStack.EMPTY));
            }
        }
        return list.isEmpty() ? null : new net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket(entityId, list);
    }

    private byte offhandLook(CrowdState state, int slot) {
        LoadoutRegistry.Kit kit = actorKits[slot];
        if (kit == null) return 0;
        boolean kitTotem = kit.offhandKind() == ItemKinds.TOTEM;
        if (state.totemCharges[slot] > 0) return (byte) (kitTotem ? 0 : 1);
        return (byte) (kitTotem ? 2 : 0);
    }

    private Packet<?> offhandPacket(CrowdState state, int slot) {
        LoadoutRegistry.Kit kit = actorKits[slot];
        byte look = offhandLook(state, slot);
        net.minecraft.world.item.ItemStack held = look == 1
                ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TOTEM_OF_UNDYING)
                : look == 2 ? net.minecraft.world.item.ItemStack.EMPTY : kit.armorItem(4);
        return packets.offhand(state.entityId[slot], ActorLoadoutPackets.shown(held, glint));
    }

    private void syncOffhand(CrowdState state, int slot) {
        LoadoutRegistry.Kit kit = actorKits[slot];
        if (kit == null || (state.flags[slot] & CrowdState.DEAD) != 0) return;

        if (kit.shield() && !kit.hotbarShield())
            state.hasShield[slot] = (byte) (state.totemCharges[slot] + state.totemReserve[slot] > 0 ? 0 : 1);
        byte look = offhandLook(state, slot);
        if (look == offhandSent[slot]) return;
        offhandSent[slot] = look;
        int id = state.entityId[slot];
        Packet<?> packet = offhandPacket(state, slot);
        for (int v = 0; v < MAX_VIEWERS; v++) {
            Player viewer = viewers[v];
            if (viewer != null && viewer.isOnline() && viewerStates[v] != null
                    && viewerStates[v].isVisible(slot, id)) send(viewer, packet);
        }
    }

    private void syncBurning(CrowdState state, int slot) {
        if (gliding.get(slot)) return;
        boolean burning = state.fireTicks[slot] > 0;
        boolean crouching = (state.flags[slot] & CrowdState.CROUCHING) != 0;
        boolean sprinting = (state.flags[slot] & CrowdState.SPRINTING) != 0;
        boolean invisible = state.invisible[slot] != 0;
        byte mask = (byte) ((burning ? 0x01 : 0) | (crouching ? 0x02 : 0) | (sprinting ? 0x08 : 0) | (invisible ? 0x20 : 0));
        if (mask == sharedFlagsSent[slot]) return;
        sharedFlagsSent[slot] = mask;
        int id = state.entityId[slot];
        for (int v = 0; v < MAX_VIEWERS; v++) {
            Player viewer = viewers[v];
            if (viewer != null && viewer.isOnline() && viewerStates[v] != null
                    && viewerStates[v].isVisible(slot, id))
                send(viewer, packets.sharedFlags(id, burning, crouching, sprinting, invisible));
        }
    }

    private void worldHazards(CrowdState state, int slot, ServerLevel level) {
        var border = level.getWorldBorder();
        float outside = HazardRules.borderDamage(border.getDistanceToBorder(state.x[slot], state.z[slot]),
                border.getSafeZone(), border.getDamagePerBlock());
        if (outside > 0.0f) NpcDamage.hurt(state, slot, DamageKind.OUTSIDE_BORDER, outside, -1);
        int limit = level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MAX_ENTITY_CRAMMING);

        if (limit > 0 && crush.add(state.x[slot], state.y[slot] + state.worldIndex[slot] * 4096.0, state.z[slot]) > limit
                && level.getRandom().nextInt(4) == 0)
            NpcDamage.hurt(state, slot, DamageKind.CRAMMING, 6.0f, -1);
    }

    public int damageActors(org.bukkit.Location center, double radius, float amount, DamageKind kind) {        CrowdState state = arena.current();
        int world = center == null ? -1 : terrain.worldIndexFor(center.getWorld());
        int hit = 0;
        for (int slot = 0; slot < spawner.activeCount(); slot++) {
            if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) continue;
            if (center != null) {
                double dx = state.x[slot] - center.getX(), dy = state.y[slot] - center.getY(),
                        dz = state.z[slot] - center.getZ();
                if (state.worldIndex[slot] != world || dx * dx + dy * dy + dz * dz > radius * radius) continue;
            }
            if (NpcDamage.hurt(state, slot, kind, amount, -1) == NpcDamage.REJECTED) continue;
            hit++;
            flush(slot);
        }
        return hit;
    }

    private void environmentTick(CrowdState state, int activeCount) {
        int worldsCount = Math.min(levels.length, terrain.worldCount());
        for (int i = 0; i < worldsCount; i++)
            levels[i] = ((org.bukkit.craftbukkit.CraftWorld) terrain.worldAt(i)).getHandle();
        crush.clear();
        for (int slot = 0; slot < activeCount; slot++) {
            if ((state.flags[slot] & CrowdState.ACTIVE) == 0) continue;
            if (paused) NpcDamage.tickEffects(state, slot);
            if ((state.flags[slot] & CrowdState.DEAD) != 0) continue;
            ServerLevel level = levels[state.worldIndex[slot]];
            if (level == null) continue;
            worldHazards(state, slot, level);
            int contacts = environment.sample(level, state.x[slot], state.y[slot], state.z[slot],
                    Math.abs(state.vx[slot]) + Math.abs(state.vz[slot]) > 0.06f || state.knockbackTicks[slot] > 0,
                    (state.flags[slot] & CrowdState.GROUNDED) != 0, (state.flags[slot] & CrowdState.CROUCHING) != 0);
            if (contacts == EnvironmentSampler.UNLOADED) {
                state.landedFall[slot] = state.fallDistance[slot] = 0.0f;
                continue;
            }
            EnvironmentRules.apply(state, slot, contacts, tick, level.getMinY(), level.getDifficulty().getId());
        }
    }

    private static final net.minecraft.world.entity.EquipmentSlot[] ARMOR = {
            net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
            net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
    private final int[] thornSlots = new int[256];
    private final float[] thornDamage = new float[256];
    private final Component[] thornNames = new Component[256];
    private int thornCount;
    private HazardRules.CrushCounter crush;
    private static final int CARRY_LIMIT = 36;
    private boolean dropItems = true;
    private boolean spawnNeutral;
    private String chosenKit;
    private int spawnCount = 100;
    private int maxAttackers = 3;
    private boolean[] bodyRemoved;
    private byte[] offhandSent;
    private java.util.List<org.bukkit.inventory.ItemStack>[] carried;

    public int capacity() { return capacity; }
    public boolean hitDebugEnabled() { return hitDebug.enabled; }
    public boolean toggleHitDebug() { hitDebug.enabled = !hitDebug.enabled; return hitDebug.enabled; }
    public void setHitDebug(boolean enabled) { hitDebug.enabled = enabled; }

    public boolean isDebugEnabled(Player player) {
        return player != null && debugViewers.contains(player.getUniqueId());
    }

    public boolean toggleDebug(Player player) {
        if (player == null) return false;
        java.util.UUID id = player.getUniqueId();
        if (debugViewers.remove(id)) {
            player.sendActionBar(net.kyori.adventure.text.Component.empty());
            return false;
        }
        debugViewers.add(id);
        return true;
    }

    public void setDebug(Player player, boolean enabled) {
        if (player == null) return;
        if (enabled) debugViewers.add(player.getUniqueId());
        else {
            debugViewers.remove(player.getUniqueId());
            player.sendActionBar(net.kyori.adventure.text.Component.empty());
        }
    }
    public void handleNativePlayerAttack(Player attacker, int entityId) {
        CrowdState state = arena.current();
        int slot = NativeNpcHitRouter.activeSlot(true, state, entityId, capacity);
        if (slot < 0) {
            if (entityId >= VirtualEntityIds.BASE) debugHit(((CraftPlayer) attacker).getHandle().getId(), entityId,
                    -1, "rejected: no active arena entity matches this ID");
            return;
        }
        int playerId = ((CraftPlayer) attacker).getHandle().getId();
        if (earlierFallbackHits.remove(playerId, entityId) || fallbackHits.remove(playerId, entityId)) return;
        if (applyPlayerAttack(attacker, entityId, slot)) {
            nativeHits.add(((CraftPlayer) attacker).getHandle().getId(), entityId);
        }
    }
    public Plugin plugin() { return plugin; }    public void stop() {
        if (summoner != null) { summoner.cancel(); summoner.save(); }
        if (leaderboard != null) leaderboard.stop();
        if (task != null) task.cancel();
        for (int i = 0; i < MAX_VIEWERS; i++) if (viewers[i] != null) hitBridge.detach(viewers[i]);
        clear();
    }

    public int spawn(Location center, int count, boolean pvp) {
        return spawn(center, count, pvp, null);
    }

    public int spawn(Location center, int count, boolean pvp, String kitName) {
        return spawn(center, count, pvp, kitName, false);
    }

    public int spawnNeutral(Location center, int count, String kitName) {
        return spawn(center, count, false, kitName, true);
    }

    private int spawn(Location center, int count, boolean pvp, String kitName, boolean neutral) {
        int worldIndex = terrain.worldIndexFor(center.getWorld());
        CollisionWorldCache collision = terrain.cacheAt(worldIndex);
        if (count > 0) VirtualEntityIds.encode(spawnEpoch, capacity - 1, capacity);
        kitName = KitImport.spawnKit(kitName, randomKitPool, chosenKit());
        boolean randomKit = "random".equalsIgnoreCase(kitName);
        LoadoutRegistry.Kit explicitKit = kitName == null || randomKit ? null : loadouts.require(kitName);
        spawner.ground = placer(center.getWorld());
        int filledFrom = spawner.firstFree();
        int spawned = spawner.spawn(arena.current(), count, worldIndex, ENTITY_BASE,
                center.getX(), center.getY(), center.getZ(), pvp, spawnRadius, collision, teamMode);
        CrowdState state = arena.current();

        for (int slot = filledFrom; slot < spawner.activeCount(); slot++) {
            if ((state.flags[slot] & CrowdState.ACTIVE) == 0 || state.loadoutId[slot] >= 0) continue;
            waterMlgActive[slot] = false;
            waterMlgIsWebDrain[slot] = false;
            waterMlgScoopTick[slot] = -1L;
            waterMlgEmptySlot[slot] = -1;
            pendingHitWebTicks[slot] = 0;
            pendingHitWebPlayerId[slot] = -1;
            lastHitWebTick[slot] = 0L;
            lastDefWebTick[slot] = 0L;
            lastAntiDrainTick[slot] = 0L;
            pendingWebDrainTicks[slot] = 0;
            webDrainCooldown[slot] = 0L;
            killerNames[slot] = weaponNames[slot] = creditNames[slot] = null;
            creditSlot[slot] = -1;
            sharedFlagsSent[slot] = 0;
            state.entityId[slot] = VirtualEntityIds.encode(spawnEpoch, slot, capacity);
            state.role[slot] = NpcRoleRules.assign(state.personalityGenome[slot], pvp || neutral, slot);
            LoadoutRegistry.Kit kit = explicitKit != null ? explicitKit
                    : randomKit ? loadouts.weightedKit(state.randomState[slot])
                    : pvp ? loadouts.byId(loadouts.teamKitId(state.team[slot])) : loadouts.byId(selectedKitId);
            identify(state, slot);
            if ("null_soldier".equals(kit.name()) || (isNull(slot) && explicitKit == null && nullSoldiers)) {
                kit = pickNullArchetype(state.randomState[slot]);
            } else if ("wraith".equals(kit.name())) {
                kit = pickWraithArchetype();
            }
            actorKits[slot] = kit;
            actorLoadoutPackets[slot] = new ActorLoadoutPackets(state.entityId[slot], kit, packets, glint);
            applyKitStats(state, slot, kit);
            if (neutral) CrowdSpawner.makeNeutral(state, slot);
            bodyRemoved[slot] = false;
            offhandSent[slot] = 0;
            carried[slot] = null;
        }
        if (spawned > 0) spawnEpoch = VirtualEntityIds.nextEpoch(spawnEpoch, capacity);
        if (spawned > 0 && (orderKind == NullOrder.Kind.FORMATION || orderKind == NullOrder.Kind.RING)) assignPlaces();
        return spawned;
    }

    public synchronized void reloadKits() {
        java.io.File file = new java.io.File(plugin.getDataFolder(), "kits.yml");
        String previousSelection = loadouts.size() == 0 ? null : loadouts.byId(selectedKitId).name();

        profiles = Profiles.parse(org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
                new java.io.File(plugin.getDataFolder(), "profiles.yml")));
        loadKits(loadouts, org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file));
        if (summoner != null) summoner.stockNewProfiles();
        if (previousSelection == null) selectedKitId = loadouts.defaultKitId();
        else {
            try { selectedKitId = loadouts.require(previousSelection).id(); }
            catch (IllegalArgumentException missing) { selectedKitId = loadouts.defaultKitId(); }
        }
    }

    private void loadKits(LoadoutRegistry registry, org.bukkit.configuration.file.YamlConfiguration yaml) {
        var bundled = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
                new java.io.InputStreamReader(plugin.getResource("kits.yml"), java.nio.charset.StandardCharsets.UTF_8));
        var complete = new org.bukkit.configuration.file.YamlConfiguration();
        try { complete.loadFromString(yaml.saveToString()); }
        catch (org.bukkit.configuration.InvalidConfigurationException broken) {
            throw new IllegalArgumentException("kits.yml could not be read back", broken);
        }
        for (String key : profiles.names()) {
            String kit = profiles.require(key).kit();
            if (kit == null || complete.contains("kits." + kit) || !bundled.contains("kits." + kit)) continue;
            complete.set("kits." + kit, bundled.getConfigurationSection("kits." + kit));
        }
        for (String nullKit : new String[] {"null_mace", "null_soldier", "null_shield", "wraith_cart"}) {
            if (!complete.contains("kits." + nullKit) && bundled.contains("kits." + nullKit)) {
                complete.set("kits." + nullKit, bundled.getConfigurationSection("kits." + nullKit));
            }
        }
        registry.load(complete);
    }

    private int assignPlaces() {
        CrowdState state = arena.current();
        int place = 0;

        int highest = Profiles.Rank.values().length - (orderKind == NullOrder.Kind.RING ? 1 : 0);
        for (int rank = highest; rank > 0; rank--)
            for (int slot = 0; slot < spawner.activeCount(); slot++)
                if (state.rank[slot] == rank && (state.flags[slot] & CrowdState.ACTIVE) != 0)
                    state.formation[slot] = place++;
        formationSize = place;
        publishFormation();
        return place;
    }

    private void publishFormation() {
        kernel.setNullOrder(orderKind == NullOrder.Kind.RING ? NullOrder.ring(ringed, formationSize)
                : NullOrder.formUp(anchorX, anchorZ, anchorYaw, formationSize));
    }

    public int orderRing(Player target) {        orderKind = NullOrder.Kind.RING;
        followed = null;
        ringed = ((CraftPlayer) target).getHandle().getId();
        victim = target.getUniqueId();
        return assignPlaces();
    }

    public int spokeGuards() { return spokeGuards; }
    public void setSpokeGuards(int count) {        spokeGuards = Math.max(0, Math.min(32, count));
        SpokeGuard.assign(arena.current(), spawner.activeCount(), spokeGuards);
    }

    private final java.util.Map<Integer, Long> spokeReady = new java.util.HashMap<>();
    private SpokeOrder.Kind spokeKind = SpokeOrder.Kind.FREE;

    private void spokeCannons(CrowdState state, int activeCount, long now) {
        if (!plugin.getConfig().getBoolean("spoke.cannon", true) || cannon == null) return;
        double minRange = plugin.getConfig().getDouble("spoke.cannon-min-range", 20.0);
        double maxRange = plugin.getConfig().getDouble("spoke.cannon-max-range", 120.0);
        int cooldown = plugin.getConfig().getInt("spoke.cannon-cooldown-ticks", 600);
        int shots = Math.max(1, Math.min(OrbitalCannon.MAX_SHOTS, plugin.getConfig().getInt("spoke.cannon-shots", 25)));
        int rank = Profiles.Rank.SPOKE.ordinal() + 1;
        for (int slot = 0; slot < activeCount; slot++) {
            if (state.rank[slot] != rank) continue;
            boolean alive = (state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) == CrowdState.ACTIVE;
            int focus = state.focusPlayerId[slot];
            Player target = null;
            if (alive && focus >= 0) {
                for (Player candidate : Bukkit.getOnlinePlayers())
                    if (((CraftPlayer) candidate).getHandle().getId() == focus) { target = candidate; break; }
            }
            if (target == null || terrain.worldIndexFor(target.getWorld()) != state.worldIndex[slot]) {
                spokeReady.remove(state.entityId[slot]);
                continue;
            }
            Long ready = spokeReady.get(state.entityId[slot]);
            if (ready == null) {
                spokeReady.put(state.entityId[slot], SpokeCannon.firstReady(now, 60));
                continue;
            }
            double dx = target.getX() - state.x[slot], dz = target.getZ() - state.z[slot];
            if (!SpokeCannon.shouldFire(now, ready, Math.sqrt(dx * dx + dz * dz), true, alive,
                    spokeKind == SpokeOrder.Kind.WATCH, minRange, maxRange)) continue;
            cannon.fireSkulls(target.getLocation(), shots, OrbitalCannon.Mode.GAMEPLAY);
            spokeReady.put(state.entityId[slot], SpokeCannon.nextReady(now, cooldown));
        }
    }

    public void orderSpoke(SpokeOrder.Kind kind, Player target) {        spokeKind = kind;
        int id = target == null ? -1 : ((CraftPlayer) target).getHandle().getId();
        spokeVictim = target == null ? null : target.getUniqueId();

        if (target != null) summoner.setAlly(target.getUniqueId(), false);
        kernel.setSpoke(switch (kind) {
            case WATCH -> SpokeOrder.watch();
            case HUNT -> SpokeOrder.hunt(id);
            case DUEL -> SpokeOrder.duel(id);
            case FREE -> SpokeOrder.free();
        });
        if (kind == SpokeOrder.Kind.DUEL) orderRing(target);
        else if (orderKind == NullOrder.Kind.RING) orderNull(NullOrder.Kind.FREE);
    }

    public void orderKneel(Player target) {        orderKind = NullOrder.Kind.KNEEL;
        followed = null;
        victim = target.getUniqueId();
        kernel.setNullOrder(NullOrder.kneel(((CraftPlayer) target).getHandle().getId()));
    }

    private void remember(int killer) {
        if (killer < 0) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (((CraftPlayer) player).getHandle().getId() != killer) continue;
            summoner.ledger().record(player.getUniqueId());
            summoner.stockChanged();
            return;
        }
    }

    public void orderNull(NullOrder.Kind kind) {        orderKind = kind;
        followed = null;
        kernel.setNullOrder(kind == NullOrder.Kind.HOLD ? NullOrder.hold() : NullOrder.free());
    }

    public int orderFormation(Location anchor) {        orderKind = NullOrder.Kind.FORMATION;
        followed = null;
        anchorX = anchor.getX();
        anchorZ = anchor.getZ();
        anchorYaw = anchor.getYaw();
        return assignPlaces();
    }

    public int orderFollow(Player leader) {        int count = orderFormation(leader.getLocation());
        followed = leader.getUniqueId();
        followedWorld = leader.getWorld();
        return count;
    }

    public void orderAttack(Player target) {        orderKind = NullOrder.Kind.ATTACK;

        summoner.setAlly(target.getUniqueId(), false);
        followed = null;
        victim = target.getUniqueId();
        kernel.setNullOrder(NullOrder.attack(((CraftPlayer) target).getHandle().getId()));
    }

    private void dropGoneVictims() {
        if (spokeVictim != null && Bukkit.getPlayer(spokeVictim) == null) orderSpoke(SpokeOrder.Kind.FREE, null);
        if ((orderKind == NullOrder.Kind.ATTACK || orderKind == NullOrder.Kind.RING
                || orderKind == NullOrder.Kind.KNEEL)
                && victim != null && Bukkit.getPlayer(victim) == null) orderNull(NullOrder.Kind.FREE);
    }

    private void followLeader() {
        if (followed == null) return;
        Player leader = Bukkit.getPlayer(followed);

        if (leader == null || !leader.getWorld().equals(followedWorld)) {
            orderNull(NullOrder.Kind.HOLD);
            return;
        }
        Location at = leader.getLocation();
        if (Math.hypot(at.getX() - anchorX, at.getZ() - anchorZ) < 0.8
                && Math.abs(CrowdState.wrapDegrees(at.getYaw() - anchorYaw)) < 30.0f) return;
        anchorX = at.getX();
        anchorZ = at.getZ();
        anchorYaw = at.getYaw();
        publishFormation();
    }

    public java.util.List<String> positionsNear(Location at) {        CrowdState state = arena.current();
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (int slot = 0; slot < state.capacity && lines.size() < 120; slot++) {
            if ((state.flags[slot] & CrowdState.ACTIVE) == 0 || terrain.worldAt(state.worldIndex[slot]) != at.getWorld()) continue;
            if (Math.hypot(state.x[slot] - at.getX(), state.z[slot] - at.getZ()) > 80.0) continue;
            lines.add(String.format("W %d %.3f %.3f %.3f %d", state.entityId[slot], state.x[slot], state.y[slot], state.z[slot],
                    state.pearlTimer[slot]));
        }
        return lines;
    }

    public java.util.List<String> explainNearest(Location at) {        CrowdState state = arena.current();
        int best = -1;
        double nearest = 32.0 * 32.0;
        for (int slot = 0; slot < state.capacity; slot++) {
            if ((state.flags[slot] & CrowdState.ACTIVE) == 0 || terrain.worldAt(state.worldIndex[slot]) != at.getWorld())
                continue;
            double dx = state.x[slot] - at.getX(), dy = state.y[slot] - at.getY(), dz = state.z[slot] - at.getZ();
            double squared = dx * dx + dy * dy + dz * dz;
            if (squared < nearest) {
                nearest = squared;
                best = slot;
            }
        }
        if (best < 0) return null;
        String target = null;
        int player = state.focusPlayerId[best], other = state.focusSlot[best];
        if (player >= 0) {
            for (Player online : Bukkit.getOnlinePlayers())
                if (((CraftPlayer) online).getHandle().getId() == player) target = online.getName();
        } else if (other >= 0) target = names.nameFor(other);
        return Explain.of(state, best, names.nameFor(best), target);
    }

    private static final int SCENE_MODES = CrowdState.PVP | CrowdState.WANDER | CrowdState.NEUTRAL;

    public int saveScene(org.bukkit.World world, String name) throws java.io.IOException {        String file = Scene.fileName(name);
        CrowdState state = arena.current();
        java.util.List<Scene.Actor> cast = new java.util.ArrayList<>();
        for (int slot = 0; slot < state.capacity; slot++) {
            if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE
                    || terrain.worldAt(state.worldIndex[slot]) != world || actorKits[slot] == null) continue;
            Profiles.Profile profile = actorProfile[slot];
            cast.add(new Scene.Actor(profile == null ? "" : profile.key(), actorKits[slot].name(), state.x[slot],
                    state.y[slot], state.z[slot], state.yaw[slot], state.randomState[slot], state.health[slot],
                    profile == null && names.isScrambled(slot), state.flags[slot] & SCENE_MODES, state.team[slot]));
        }
        Scene.write(world.getName(), cast).save(new java.io.File(plugin.getDataFolder(), "scenes/" + file));
        return cast.size();
    }

    public int loadScene(String name) throws java.io.IOException, org.bukkit.configuration.InvalidConfigurationException {        org.bukkit.configuration.file.YamlConfiguration yaml = new org.bukkit.configuration.file.YamlConfiguration();
        yaml.load(new java.io.File(plugin.getDataFolder(), "scenes/" + Scene.fileName(name)));
        org.bukkit.World world = Bukkit.getWorld(Scene.world(yaml));
        if (world == null) throw new IllegalArgumentException("that scene's world is not loaded");
        java.util.List<Scene.Actor> cast = Scene.read(yaml);
        clear();
        int mode = teamMode;
        int placed = 0;
        try {
            for (Scene.Actor actor : cast) {
                Profiles.Profile profile = actor.profile().isEmpty() || !profiles.names().contains(actor.profile())
                        ? null : profiles.require(actor.profile());
                pendingProfile = profile;
                teamMode = 1;
                Location at = new Location(world, actor.x(), actor.y(), actor.z());
                if (spawn(at, 1, true, hasKit(actor.kit()) ? actor.kit() : null) == 0) break;
                restage(arena.current(), placed++, actor, profile);
            }
        } finally {
            pendingProfile = null;
            teamMode = mode;
        }
        setPaused(true);
        return placed;
    }

    private void restage(CrowdState state, int slot, Scene.Actor actor, Profiles.Profile profile) {
        names.release(slot);
        state.randomState[slot] = actor.seed();
        long genes = ((long) actor.seed() << 32) ^ (ENTITY_BASE + slot);
        state.personalityGenome[slot] = GenomeTraits.personalityGenome(genes);
        state.combatSkillGenome[slot] = GenomeTraits.combatSkillGenome(genes);
        Persona.apply(state, slot, Persona.pick(genes));
        pendingProfile = profile;
        identify(state, slot);
        if (actor.scrambled()) {
            names.release(slot);
            names.reserveScrambled(slot, actor.seed());
            state.rank[slot] = 1;
            state.guarding[slot] = 0;
        }
        state.x[slot] = state.spawnX[slot] = state.targetX[slot] = state.wanderOriginX[slot] = actor.x();
        state.y[slot] = state.spawnY[slot] = state.targetY[slot] = actor.y();
        state.z[slot] = state.spawnZ[slot] = state.targetZ[slot] = state.wanderOriginZ[slot] = actor.z();
        state.yaw[slot] = state.desiredYaw[slot] = actor.yaw();
        for (int i = 0; i < CrowdState.REACTION_BUFFER_SIZE; i++)
            state.delayedYaw[slot * CrowdState.REACTION_BUFFER_SIZE + i] = actor.yaw();
        state.health[slot] = Math.max(1.0f, Math.min(NpcDamage.MAX_HEALTH, actor.health()));
        state.flags[slot] = state.flags[slot] & ~SCENE_MODES | actor.mode() & SCENE_MODES;
        state.team[slot] = (short) actor.team();
        resend(state, slot, true);
    }

    public Acting acting() { return acting; }
    public int castPerformer(Location start, String profile) {        CrowdState state = arena.current();
        int slot = -1;
        if (profile != null) {
            int next = spawner.firstFree();
            if (spawnProfile(start, 1, profile, 0.0) == 0) return -1;
            slot = next;
        } else {
            double nearest = Double.MAX_VALUE;
            for (int i = 0; i < state.capacity; i++) {
                if ((state.flags[i] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE
                        || state.scripted[i] != 0 || terrain.worldAt(state.worldIndex[i]) != start.getWorld()) continue;
                double squared = (state.x[i] - start.getX()) * (state.x[i] - start.getX())
                        + (state.z[i] - start.getZ()) * (state.z[i] - start.getZ());
                if (squared < nearest) {
                    nearest = squared;
                    slot = i;
                }
            }
        }
        if (slot >= 0) state.scripted[slot] = 1;
        return slot;
    }

    public boolean canFly(String profile) {        String kit = profiles.require(profile).kit();
        return kit != null && loadouts.require(kit).supplies().glider();
    }

    public Location groundAt(org.bukkit.World world, double x, double y, double z) {        double[] place = world.isChunkLoaded((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4)
                ? placer(world).place(x, z) : null;
        return place == null ? new Location(world, x, y, z) : new Location(world, place[0], place[1], place[2]);
    }

    private void flying(CrowdState state, int slot) {
        if (state.scripted[slot] != 0) return;
        boolean up = (state.flags[slot] & CrowdState.GLIDING) != 0
                && (state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) == CrowdState.ACTIVE;
        if (!up && !gliding.get(slot)) return;
        wings(state, slot, up);
        if (up && tick % 3 == 0) {
            org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
            if (world != null) world.spawnParticle(org.bukkit.Particle.FIREWORK, state.x[slot], state.y[slot],
                    state.z[slot], 3, 0.1, 0.1, 0.1, 0.01);
        }
    }

    private void wings(CrowdState state, int slot, boolean out) {
        if (gliding.get(slot) == out && (!out || tick % 5 != 0)) return;
        gliding.set(slot, out);
        var chest = out ? org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(
                new org.bukkit.inventory.ItemStack(org.bukkit.Material.ELYTRA))
                : (state.armorBrokenMask[slot] & 2) != 0 ? net.minecraft.world.item.ItemStack.EMPTY
                : ActorLoadoutPackets.shown(actorKits[slot].armorItem(1), glint);
        int id = state.entityId[slot];
        boolean invisible = state.invisible[slot] != 0;
        if (!out) sharedFlagsSent[slot] = -1;
        forViewersOf(state, slot, viewer -> {
            send(viewer, packets.chest(id, chest));
            send(viewer, packets.gliding(id, out, invisible));
        });
    }

    public void forgetWings(int slot) { gliding.clear(slot); }
    public boolean stillPerforming(int slot, int actorId) {        CrowdState state = arena.current();
        return state.entityId[slot] == actorId && state.scripted[slot] != 0
                && (state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) == CrowdState.ACTIVE;
    }

    public void releasePerformer(int slot, int actorId) {        if (stillPerforming(slot, actorId)) {
            CrowdState state = arena.current();
            state.scripted[slot] = 0;
            state.fallDistance[slot] = 0.0f;
            state.spawnX[slot] = state.targetX[slot] = state.wanderOriginX[slot] = state.x[slot];
            state.spawnY[slot] = state.targetY[slot] = state.y[slot];
            state.spawnZ[slot] = state.targetZ[slot] = state.wanderOriginZ[slot] = state.z[slot];
            if (gliding.get(slot)) wings(state, slot, false);
            restoreHand(state, slot);
        }
    }

    public void pose(int slot, Take.Frame frame, boolean newItem) {        CrowdState state = arena.current();
        state.x[slot] = frame.x();
        state.y[slot] = frame.y();
        state.z[slot] = frame.z();
        state.yaw[slot] = state.desiredYaw[slot] = frame.yaw();
        state.pitch[slot] = state.desiredPitch[slot] = frame.pitch();
        int flags = state.flags[slot] & ~(CrowdState.CROUCHING | CrowdState.SPRINTING | CrowdState.ANIMATE_INTENT);
        if (frame.crouching()) flags |= CrowdState.CROUCHING;
        if (frame.sprinting()) flags |= CrowdState.SPRINTING;
        if (frame.swing()) flags |= CrowdState.ANIMATE_INTENT;
        state.flags[slot] = flags;
        wings(state, slot, frame.gliding());

        if (frame.gliding() && tick % 3 == 0) {
            org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
            if (world != null) world.spawnParticle(org.bukkit.Particle.FIREWORK, frame.x(), frame.y(), frame.z(), 3,
                    0.1, 0.1, 0.1, 0.01);
        }

        if (newItem || tick % 40 == 0) {
            org.bukkit.Material held = org.bukkit.Material.matchMaterial(frame.held());
            if (held != null) showInHand(state, slot, held);
        }
    }

    public java.util.List<String> profileNames() { return profiles.names(); }    public Profiles.Rank profileRank(String key) { return profiles.require(key).rank(); }    public NullSummoner summoner() { return summoner; }    public Leaderboard leaderboard() { return leaderboard; }
    private org.bukkit.Location regearAt;

    private java.io.File regearFile() { return new java.io.File(plugin.getDataFolder(), "regear.yml"); }

    private void loadRegear() {
        var yaml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(regearFile());
        org.bukkit.World world = yaml.getString("world") == null ? null : Bukkit.getWorld(yaml.getString("world"));
        if (world == null) return;
        applyRegear(new org.bukkit.Location(world, yaml.getDouble("x"), yaml.getDouble("y"), yaml.getDouble("z")));
    }

    private void applyRegear(org.bukkit.Location at) {
        regearAt = at;
        kernel.setRegear(terrain.worldIndexFor(at.getWorld()), at.getX(), at.getY(), at.getZ());
    }

    public void setRegear(org.bukkit.Location at) {        applyRegear(at);
        var yaml = new org.bukkit.configuration.file.YamlConfiguration();
        yaml.set("world", at.getWorld().getName());
        yaml.set("x", at.getX());
        yaml.set("y", at.getY());
        yaml.set("z", at.getZ());
        try { KitYamlStore.saveAtomically(regearFile(), yaml); }
        catch (java.io.IOException failed) { plugin.getLogger().warning("Could not save regear.yml: " + failed.getMessage()); }
    }

    public void clearRegear() {        regearAt = null;
        kernel.clearRegear();
        regearFile().delete();
    }

    public String regearStatus() {        return regearAt == null ? "No regear station. Stand somewhere and use /npctest regear here."
                : String.format("Regear station at %.0f, %.0f, %.0f in %s: fighters out of healing and under 6 hearts run there, restock and come back.",
                regearAt.getX(), regearAt.getY(), regearAt.getZ(), regearAt.getWorld().getName());
    }
    public OrbitalCannon cannon() { return cannon; }    public long currentTick() { return tick; }
    public int spawnProfile(Location center, int count, String key, double radius) {        double usual = spawnRadius;
        spawnRadius = radius;
        try { return spawnProfile(center, count, key); }
        finally { spawnRadius = usual; }
    }

    public void flyPearl(org.bukkit.World world, double x, double y, double z, double[] velocity, int ticks) {        int pearl = 1_400_000_000 + (pearlIds++ & 0xffff);
        sendNear(world, x, y, z, packets.pearl(pearl, x, y, z, new Vec3(velocity[0], velocity[1], velocity[2])));
        sendNear(world, x, y, z, packets.pearlThrow(x, y, z, tick * 31L + pearl));
        pearlsInFlight.add(new long[] {pearl, tick + ticks});
    }

    public void pearlSound(Location at) {        sendNear(at.getWorld(), at.getX(), at.getY(), at.getZ(),
                packets.pearlLand(at.getX(), at.getY(), at.getZ(), tick * 31L + (long) at.getX()));
    }

    private void sendNear(org.bukkit.World world, double x, double y, double z, Packet<?> packet) {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (!viewer.getWorld().equals(world)) continue;
            Location at = viewer.getLocation();
            if (Math.abs(at.getX() - x) <= 128.0 && Math.abs(at.getZ() - z) <= 128.0) send(viewer, packet);
        }
    }

    private final java.util.List<long[]> ringChunks = new java.util.ArrayList<>();
    private static final int RING_CHUNK_CAP = 1500;

    public int spawnRing(org.bukkit.World world, double centerX, double centerZ, double radius, int count, String key) {        profiles.require(key);
        java.util.List<RingPlan.Segment> places = RingPlan.segments(centerX, centerZ, radius, count);
        double outermost = radius;
        for (RingPlan.Segment place : places) outermost = Math.max(outermost, Math.hypot(place.x() - centerX, place.z() - centerZ));
        holdChunks(world, centerX, centerZ, outermost + RingPlan.PACK, places);
        int spawned = 0;
        for (RingPlan.Segment place : places) {
            Location at = groundAt(world, place.x(), world.getHighestBlockYAt((int) Math.floor(place.x()), (int) Math.floor(place.z())) + 1.0, place.z());
            spawned += spawnProfile(at, place.count(), key, RingPlan.PACK);
        }
        return spawned;
    }

    private void holdChunks(org.bukkit.World world, double cx, double cz, double reach, java.util.List<RingPlan.Segment> places) {
        java.util.LinkedHashSet<Long> wanted = new java.util.LinkedHashSet<>();
        int minX = (int) Math.floor((cx - reach) / 16.0), maxX = (int) Math.floor((cx + reach) / 16.0);
        int minZ = (int) Math.floor((cz - reach) / 16.0), maxZ = (int) Math.floor((cz + reach) / 16.0);

        if ((long) (maxX - minX + 1) * (maxZ - minZ + 1) <= RING_CHUNK_CAP * 4L) {
            for (int x = minX; x <= maxX; x++)
                for (int z = minZ; z <= maxZ; z++) {
                    double dx = (x * 16 + 8) - cx, dz = (z * 16 + 8) - cz;
                    if (dx * dx + dz * dz <= (reach + 12.0) * (reach + 12.0) && wanted.size() < RING_CHUNK_CAP)
                        wanted.add(((long) x << 32) ^ (z & 0xffffffffL));
                }
        }
        for (RingPlan.Segment place : places) {
            int x = (int) Math.floor(place.x()) >> 4, z = (int) Math.floor(place.z()) >> 4;
            for (int ox = -1; ox <= 1; ox++) for (int oz = -1; oz <= 1; oz++)
                wanted.add(((long) (x + ox) << 32) ^ ((z + oz) & 0xffffffffL));
        }
        for (long key : wanted) {
            int x = (int) (key >> 32), z = (int) key;
            world.addPluginChunkTicket(x, z, plugin);
            world.getChunkAt(x, z);
            ringChunks.add(new long[] {x, z});
            ringWorld = world;
        }
    }

    private org.bukkit.World ringWorld;

    private void releaseRingChunks() {
        if (ringWorld != null) for (long[] chunk : ringChunks) ringWorld.removePluginChunkTicket((int) chunk[0], (int) chunk[1], plugin);
        ringChunks.clear();
        ringWorld = null;
    }

    public int spawnProfile(Location center, int count, String key) {        Profiles.Profile profile = profiles.require(key);
        if (profile.kit() != null) loadouts.require(profile.kit());
        int mode = teamMode;
        pendingProfile = profile;
        teamMode = 1;
        try { return spawn(center, count, true, profile.kit()); }
        finally { pendingProfile = null; teamMode = mode; }
    }

    public int convert(Location center, int count, String key) {        Profiles.Profile profile = profiles.require(key);
        LoadoutRegistry.Kit kit = profile.kit() == null ? null : loadouts.require(profile.kit());
        int world = terrain.worldIndexFor(center.getWorld());
        CrowdState state = arena.current();
        java.util.PriorityQueue<double[]> nearest = new java.util.PriorityQueue<>((a, b) -> Double.compare(b[0], a[0]));
        for (int slot = 0; slot < state.capacity; slot++) {
            if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE
                    || state.worldIndex[slot] != world || actorKits[slot] == null) continue;
            double dx = state.x[slot] - center.getX(), dy = state.y[slot] - center.getY(), dz = state.z[slot] - center.getZ();
            double away = dx * dx + dy * dy + dz * dz;
            if (away > CONVERT_REACH * CONVERT_REACH || profile.equals(actorProfile[slot])) continue;
            nearest.add(new double[] {away, slot});
            if (nearest.size() > count) nearest.poll();
        }
        for (double[] entry : nearest) recast(state, (int) entry[1], profile, kit == null ? actorKits[(int) entry[1]] : kit);
        if (!nearest.isEmpty() && (orderKind == NullOrder.Kind.FORMATION || orderKind == NullOrder.Kind.RING)) assignPlaces();
        return nearest.size();
    }

    private LoadoutRegistry.Kit pickNullArchetype(int randomSeed) {
        int roll = Math.floorMod(randomSeed, 100);
        String name = roll < 45 ? "null_mace" : roll < 80 ? "null_soldier" : "null_shield";
        return loadouts.require(name);
    }

    private LoadoutRegistry.Kit pickWraithArchetype() {
        String name = (wraithSpawnParity++ & 1) == 1 ? "wraith_cart" : "wraith";
        return loadouts.require(name);
    }

    private void recast(CrowdState state, int slot, Profiles.Profile profile, LoadoutRegistry.Kit kit) {
        names.release(slot);
        pendingProfile = profile;
        try { identify(state, slot); }
        finally { pendingProfile = null; }
        if ("null_soldier".equals(kit.name())) {
            kit = pickNullArchetype(state.randomState[slot]);
        } else if ("wraith".equals(kit.name())) {
            kit = pickWraithArchetype();
        }
        actorKits[slot] = kit;
        actorLoadoutPackets[slot] = new ActorLoadoutPackets(state.entityId[slot], kit, packets, glint);
        NpcDamage.reset(state, slot);
        waterMlgActive[slot] = false;
        waterMlgIsWebDrain[slot] = false;
        waterMlgScoopTick[slot] = -1L;
        waterMlgEmptySlot[slot] = -1;
        pendingHitWebTicks[slot] = 0;
        pendingHitWebPlayerId[slot] = -1;
        pendingWebDrainTicks[slot] = 0;
        state.health[slot] = NpcDamage.MAX_HEALTH;
        state.hotbarSlot[slot] = 0;
        state.itemUseState[slot] = 0;
        state.team[slot] = CombatRules.TEAM_A;
        state.flags[slot] = state.flags[slot] & ~(CrowdState.NEUTRAL | CrowdState.WANDER) | CrowdState.PVP;
        applyKitStats(state, slot, kit);
        waterMlgActive[slot] = false;
        waterMlgIsWebDrain[slot] = false;
        waterMlgScoopTick[slot] = -1L;
        waterMlgEmptySlot[slot] = -1;
        pendingHitWebTicks[slot] = 0;
        pendingHitWebPlayerId[slot] = -1;
        pendingWebDrainTicks[slot] = 0;
        offhandSent[slot] = offhandLook(state, slot);
        resend(state, slot, true);
    }

    private void identify(CrowdState state, int slot) {
        Profiles.Profile profile = pendingProfile;
        actorProfile[slot] = profile;
        if (profile == null) names.reserve(slot, state.randomState[slot]);
        else if (profile.name() != null) names.reserveFixed(slot, profile.name());
        else if (profile.nullLook()) names.reserveScrambled(slot, state.randomState[slot]);
        else names.reserve(slot, state.randomState[slot]);

        state.guarding[slot] = 0;
        state.rank[slot] = (byte) (profile != null ? profile.rank().ordinal() + 1 : names.isScrambled(slot) ? 1 : 0);
        if (profile != null) profile.shape(state, slot);
        SkillTier.Mix mix = profile != null && profile.tiers() != null ? profile.tiers()
                : isNull(slot) ? nullTierMix : tierMix;
        if (mix != null) mix.pick(state.randomState[slot]).apply(state, slot, state.randomState[slot] * 31L + slot);
        else state.skillTier[slot] = 0;
    }

    private boolean isNull(int slot) {
        return actorProfile[slot] != null ? actorProfile[slot].nullLook() : names.isScrambled(slot);
    }

    public void selectKit(String name) { selectedKitId = loadouts.require(name).id(); }

    public void chooseKit(String name) {
        selectKit(name);
        chosenKit = selectedKitName();
        randomKitPool = false;
    }
    public void unchooseKit() { chosenKit = null; }

    public String chosenKit() { return chosenKit != null && hasKit(chosenKit) ? chosenKit : null; }

    public String importInventory(Player player) throws java.io.IOException {
        org.bukkit.inventory.ItemStack[] equipment = KitImport.equipment(player), hotbar = KitImport.hotbar(player),
                pack = KitImport.pack(player);
        if (java.util.stream.Stream.of(equipment, hotbar, pack).flatMap(java.util.Arrays::stream)
                .allMatch(java.util.Objects::isNull))
            throw new IllegalArgumentException("your inventory is empty");
        String name = KitImport.kitName(player.getName());
        saveKit(name, equipment, hotbar, pack);
        chooseKit(name);
        return name;
    }
    public String selectedKitName() { return loadouts.byId(selectedKitId).name(); }
    public boolean hasKit(String name) {
        try { loadouts.require(name); return true; }
        catch (IllegalArgumentException missing) { return false; }
    }
    public boolean nametagsVisible() { return nametagsVisible; }
    public LoadoutRegistry.Kit kit(String name) { return loadouts.require(name); }
    public LoadoutRegistry.Kit kitAt(int index) { return loadouts.byId((short) index); }
    public void setNametagsVisible(boolean visible) {
        nametagsVisible = visible;
        for (int v = 0; v < MAX_VIEWERS; v++) if (viewers[v] != null && viewerTeamReady[v]) {
            send(viewers[v], teamPackets.visibilityPacket(0, visible));
            send(viewers[v], teamPackets.visibilityPacket(1, visible));
            send(viewers[v], teamPackets.visibilityPacket(NpcTeamPackets.NEUTRAL_TEAM, visible));
            namesShown[v] = visible;
        }
    }

    public boolean mortal() { return mortal; }
    public void setMortal(boolean mortal) {
        this.mortal = mortal;
        arena.current().mortal = arena.next().mortal = mortal;
    }
    public int respawnDelayTicks() { return respawnDelayTicks; }
    public void setRespawnDelayTicks(int ticks) {
        if (ticks < -1 || ticks > 72_000) throw new IllegalArgumentException("respawn delay must be -1..72000 ticks");
        respawnDelayTicks = ticks;
        arena.current().respawnDelayTicks = arena.next().respawnDelayTicks = ticks;
    }

    private ViewerPrefs viewerPrefs;
    public ViewerPrefs viewerPrefs() {        if (viewerPrefs == null) viewerPrefs = ViewerPrefs.load(new java.io.File(plugin.getDataFolder(), "viewer-settings.yml"));
        return viewerPrefs;
    }
    public void saveViewerPrefs() {        try { plugin.getDataFolder().mkdirs(); viewerPrefs().save(new java.io.File(plugin.getDataFolder(), "viewer-settings.yml")); }
        catch (java.io.IOException failed) { plugin.getLogger().warning("Could not save viewer-settings.yml: " + failed.getMessage()); }
    }
    public double serverViewRadius(Player player) {        int distance = player.getClientViewDistance();
        if (distance <= 0) distance = player.getSendViewDistance();
        if (distance <= 0) distance = player.getWorld().getViewDistance();
        return Math.max(16.0, Math.min(viewDistance, distance * 16.0));
    }

    public int visibleCap() { return visibleCap; }
    public void setVisibleCap(int cap) {
        if (cap < 1 || cap > capacity) throw new IllegalArgumentException("visible cap must be between 1 and " + capacity);
        visibleCap = cap;
        for (ViewerState viewer : viewerStates) if (viewer != null) viewer.setVisibleCap(cap);
    }
    public double bandwidthMultiplier() { return bandwidthMultiplier; }
    public void setBandwidthMultiplier(double multiplier) {
        if (!Double.isFinite(multiplier) || multiplier < 0.25 || multiplier > 8.0)
            throw new IllegalArgumentException("bandwidth multiplier must be 0.25..8.0");
        bandwidthMultiplier = multiplier;
        for (ViewerState viewer : viewerStates) if (viewer != null) viewer.setBandwidthMultiplier(multiplier);
    }
    public boolean paused() { return paused; }
    public void setPaused(boolean paused) { this.paused = paused; }
    public boolean spawnPvp() { return spawnPvp; }
    public void setSpawnPvp(boolean pvp) { spawnPvp = pvp; }
    public int teamMode() { return teamMode; }
    public void setTeamMode(int mode) {
        if (mode < 0 || mode > 3) throw new IllegalArgumentException("team mode must be 0..3");
        teamMode = mode;
    }
    public boolean spawnNeutralMode() { return spawnNeutral; }
    public void setSpawnNeutralMode(boolean neutral) { spawnNeutral = neutral; }
    public int spawnCount() { return spawnCount; }
    public void setSpawnCount(int count) { spawnCount = Math.max(1, Math.min(capacity, count)); }
    public boolean dropItems() { return dropItems; }
    public void setDropItems(boolean drop) { dropItems = drop; }
    public boolean mobsAttack() { return router.living.mobsAttack; }
    public void setMobsAttack(boolean attack) { router.living.mobsAttack = attack; }
    public boolean swarmLonePlayer() { return kernel.swarmLonePlayer(); }
    public void setSwarmLonePlayer(boolean swarm) { kernel.setSwarmLonePlayer(swarm); }
    public int maxAttackers() { return maxAttackers; }
    public void setMaxAttackers(int max) {
        maxAttackers = Math.max(0, Math.min(1_000, max));
        kernel.setMaxAttackersPerPlayer(maxAttackers);
    }
    public int actorCount() {
        CrowdState state = arena.current();
        int count = 0;
        for (int slot = 0; slot < spawner.activeCount(); slot++)
            if ((state.flags[slot] & CrowdState.ACTIVE) != 0) count++;
        return count;
    }

    public int spawnConfigured(Location center) {
        return spawnNeutral ? spawnNeutral(center, spawnCount, null) : spawn(center, spawnCount, spawnPvp);
    }

    public int setAllModes(int mode) {
        CrowdState state = arena.current();
        int changed = 0;
        for (int slot = 0; slot < spawner.activeCount(); slot++) {
            if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) continue;
            CrowdSpawner.setMode(state, slot, mode, teamMode);
            changed++;
            int id = state.entityId[slot];
            for (int v = 0; v < MAX_VIEWERS; v++)
                if (viewers[v] != null && viewers[v].isOnline() && viewerStates[v] != null && viewerTeamReady[v]
                        && viewerStates[v].isVisible(slot, id))
                    send(viewers[v], teamPackets.membershipPacket(stateTeam(state, slot), java.util.List.of(npcName(slot))));
        }
        return changed;
    }

    public int healAll() {
        CrowdState state = arena.current();
        int healed = 0;
        for (int slot = 0; slot < spawner.activeCount(); slot++) {
            if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) continue;
            state.health[slot] = NpcDamage.MAX_HEALTH;
            state.fireTicks[slot] = state.poisonTicks[slot] = state.witherTicks[slot] = 0;
            state.frozenTicks[slot] = 0;
            healed++;
        }
        return healed;
    }

    private CrowdSpawner.Placer placer(org.bukkit.World world) {
        int[][] around = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}, {1, -1}, {-1, 1}, {2, 0}, {0, 2}};
        java.util.HashMap<Long, Integer> columns = new java.util.HashMap<>();
        return (x, z) -> {
            for (int[] step : around) {
                int blockX = (int) Math.floor(x) + step[0], blockZ = (int) Math.floor(z) + step[1];
                if (!world.isChunkLoaded(blockX >> 4, blockZ >> 4)) continue;
                int y = columns.computeIfAbsent((long) blockX << 32 | blockZ & 0xffffffffL,
                        key -> Ground.standingY(at -> groundBlock(world, blockX, at, blockZ),
                                world.getHighestBlockYAt(blockX, blockZ), world.getMinHeight()));
                if (y == Ground.NONE) continue;
                boolean moved = step[0] != 0 || step[1] != 0;
                return new double[] {moved ? blockX + 0.5 : x, y, moved ? blockZ + 0.5 : z};
            }
            return null;
        };
    }

    private static Ground.Block groundBlock(org.bukkit.World world, int x, int y, int z) {
        if (y >= world.getMaxHeight()) return Ground.Block.OPEN;
        org.bukkit.block.Block block = world.getBlockAt(x, y, z);
        org.bukkit.Material type = block.getType();
        if (org.bukkit.Tag.LEAVES.isTagged(type)) return Ground.Block.LEAVES;
        if (org.bukkit.Tag.LOGS.isTagged(type)) return Ground.Block.LOG;

        return block.isPassable() && !block.isLiquid() ? Ground.Block.OPEN : Ground.Block.SOLID;
    }

    public int gather(Location center) {
        CrowdState state = arena.current();
        int world = terrain.worldIndexFor(center.getWorld());
        CollisionWorldCache collision = terrain.cacheAt(world);
        int total = actorCount(), moved = 0;
        CrowdSpawner.Placer placer = placer(center.getWorld());
        for (int slot = 0; slot < spawner.activeCount(); slot++) {
            if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) continue;
            if (state.worldIndex[slot] != world) continue;
            double radial = total <= 1 ? 0.0 : spawnRadius * Math.sqrt(moved / (double) (total - 1));
            double angle = moved * 2.399963229728653;
            double x = center.getX() + Math.cos(angle) * radial, z = center.getZ() + Math.sin(angle) * radial;
            double y;
            double[] place = placer.place(x, z);
            if (place != null) {
                x = place[0];
                y = place[1];
                z = place[2];
            } else {
                int surface = collision == null ? Integer.MIN_VALUE
                        : collision.surfaceHeightAt((int) Math.floor(x), (int) Math.floor(z));
                y = surface == Integer.MIN_VALUE ? center.getY() : surface + 1.0;
            }
            // Route NPCs to walk toward the target spot instead of teleporting them.
            state.targetX[slot] = state.spawnX[slot] = state.wanderOriginX[slot] = x;
            state.targetY[slot] = state.spawnY[slot] = y;
            state.targetZ[slot] = state.spawnZ[slot] = state.wanderOriginZ[slot] = z;
            state.wanderDecisionTicks[slot] = 200;
            moved++;
        }
        return moved;
    }

    public boolean randomKitPool() { return randomKitPool; }
    public void setRandomKitPool(boolean enabled) { randomKitPool = enabled; }
    public double movementSpeed() { return kernel.movementSpeed(); }
    public void setMovementSpeed(double value) { kernel.setMovementSpeed(value); }
    public double aggression() { return kernel.aggression(); }
    public void setAggression(double value) { kernel.setAggression(value); }
    public double headTracking() { return kernel.headTracking(); }
    public void setHeadTracking(double value) { kernel.setHeadTracking(value); }
    public int kitCount() { return loadouts.size(); }
    public String kitNameAt(int index) { return loadouts.byId((short) index).name(); }
    public void cycleSelectedKit() {
        selectedKitId = (short) ((Short.toUnsignedInt(selectedKitId) + 1) % loadouts.size());
    }
    public void toggleRandomKitPool() { randomKitPool = !randomKitPool; }

    public void applySelectedKitToAll() {
        LoadoutRegistry.Kit kit = loadouts.byId(selectedKitId);
        CrowdState current = arena.current(), next = arena.next();
        for (int slot = 0; slot < current.capacity; slot++) {
            if ((current.flags[slot] & CrowdState.ACTIVE) == 0) continue;
            actorKits[slot] = kit;
            actorLoadoutPackets[slot] = new ActorLoadoutPackets(current.entityId[slot], kit, packets, glint);
            applyKitStats(current, slot, kit);
            applyKitStats(next, slot, kit);
        }
        for (int v = 0; v < MAX_VIEWERS; v++) {
            Player viewer = viewers[v];
            if (viewer == null) continue;
            ViewerState state = viewerStates[v];
            if (state == null) continue;
            for (int i = 0; i < state.visibleCount; i++) {
                int slot = state.visibleSlot(i);
                if (slot >= 0 && slot < current.capacity && actorLoadoutPackets[slot] != null) {
                    send(viewer, actorLoadoutPackets[slot].initialEquipment());
                    if (current.armorBrokenMask[slot] != 0) {
                        Packet<?> broken = brokenArmorPacket(current.entityId[slot], current.armorBrokenMask[slot]);
                        if (broken != null) send(viewer, broken);
                    }
                }
            }
        }
    }

    private void applyKitStats(CrowdState state, int slot, LoadoutRegistry.Kit kit) {
        state.loadoutId[slot] = kit.id();
        state.armorBreakable[slot] = 1;
        state.armorBrokenMask[slot] = 0;
        state.armorJustBrokeMask[slot] = 0;
        for (int piece = 0; piece < 4; piece++) {
            state.armorDurability[slot * 4 + piece] = (short) kit.pieceMaxDurability(piece);
            state.armorUnbreaking[slot * 4 + piece] = (byte) kit.pieceUnbreaking(piece);
        }
        state.armorPoints[slot] = kit.armorPoints();
        state.armorToughness[slot] = kit.armorToughness();
        state.protectionEpf[slot] = kit.protectionEpf();
        state.armorKnockbackResistance[slot] = kit.knockbackResistance();
        state.fireEpf[slot] = kit.fireEpf();
        state.blastEpf[slot] = kit.blastEpf();
        state.projectileEpf[slot] = kit.projectileEpf();
        state.featherFallingEpf[slot] = kit.featherFallingEpf();
        state.explosionKnockbackResistance[slot] = kit.explosionKnockbackResistance();
        state.fireProtectionLevel[slot] = kit.fireProtectionLevel();
        state.respirationLevel[slot] = kit.respirationLevel();
        state.freezeImmune[slot] = (byte) (kit.freezeImmune() ? 1 : 0);
        state.hasShield[slot] = (byte) (kit.shield() ? 1 : kit.hotbarShield() ? 2 : 0);
        Supplies supplies = kit.supplies();
        state.potsCarried[slot] = (byte) (isNull(slot) ? 0 : supplies.pots());
        state.pearlsCarried[slot] = (byte) supplies.pearls();
        state.websCarried[slot] = (byte) supplies.webs();
        state.cartsCarried[slot] = (byte) supplies.carts();
        state.creepersCarried[slot] = (byte) supplies.creepers();
        state.crystalsCarried[slot] = (byte) supplies.crystals();
        state.anchorsCarried[slot] = (byte) supplies.anchors();
        state.windCarried[slot] = (byte) supplies.windCharges();
        state.rocketsCarried[slot] = (byte) supplies.rockets();
        state.huntsFliers[slot] = (byte) (hunterOfFliers && supplies.rockets() > 0 && hasMace(kit) ? 1 : 0);
        state.flameBow[slot] = (byte) (supplies.flameBow() ? 1 : 0);
        state.buffsCarried[slot] = (byte) supplies.buffs();
        state.buffMask[slot] = (byte) supplies.buffMask();
        state.arrowsCarried[slot] = (byte) supplies.arrows();
        state.crossbowQuickCharge[slot] = (byte) Math.min(5, supplies.quickCharge());
        boolean wraithCart = "wraith_cart".equals(kit.name());
        boolean wraithMace = !wraithCart && ("wraith".equals(kit.name()) || (supplies.rockets() > 0 && hasMace(kit)));
        state.wraithMode[slot] = wraithCart ? CrowdState.WRAITH_CART : wraithMace ? CrowdState.WRAITH_MACE : CrowdState.WRAITH_NONE;
        state.crossbow[slot] = "crossbow".equals(supplies.shooter())
                ? (wraithCart ? CrowdState.CROSSBOW_LOADED : CrowdState.CROSSBOW_EMPTY) : 0;
        state.blocksCarried[slot] = (byte) supplies.blocks();
        state.foodCarried[slot] = (byte) supplies.food();
        int base = slot * CrowdState.HOTBAR_SIZE;
        for (int hotbar = 0; hotbar < CrowdState.HOTBAR_SIZE; hotbar++) {
            state.weaponDamageByHotbar[base + hotbar] = kit.attackDamage(hotbar);
            state.weaponCooldownByHotbar[base + hotbar] = (short) kit.attackCooldownTicks(hotbar);
            state.weaponCritBonusByHotbar[base + hotbar] = kit.critBonus(hotbar);
            state.fireAspectByHotbar[base + hotbar] = (byte) kit.fireAspectLevel(hotbar);
            state.knockbackByHotbar[base + hotbar] = (byte) kit.knockbackLevel(hotbar);
            state.sweepingEdgeByHotbar[base + hotbar] = (byte) kit.sweepingEdgeLevel(hotbar);
            state.densityByHotbar[base + hotbar] = (byte) Math.min(255, kit.densityLevel(hotbar));
            state.windBurstByHotbar[base + hotbar] = (byte) Math.min(255, kit.windBurstLevel(hotbar));
            state.weaponKindByHotbar[base + hotbar] = kit.hotbarItemKind(hotbar);
        }

        int reserve = Math.max(0, supplies.totems() - (kit.offhandKind() == ItemKinds.TOTEM ? 1 : 0));
        CombatGenomeRules.equipTotems(state, slot, kit.offhandKind() == ItemKinds.TOTEM, reserve);
        boolean wraithInvis = wraithCart || wraithMace;
        state.innateInvis[slot] = (byte) (wraithInvis ? 1 : 0);
        state.invisible[slot] = (byte) (wraithInvis && state.totemCharges[slot] > 0 ? 1 : 0);

        if (kit.shield() && !kit.hotbarShield() && reserve > 0) state.hasShield[slot] = 0;
        int selected = state.hotbarSlot[slot] & 0xff;
        state.attackDamage[slot] = kit.attackDamage(selected);
        state.attackCooldownPeriod[slot] = (short) kit.attackCooldownTicks(selected);
    }

    public void saveKit(String name, org.bukkit.inventory.ItemStack[] armor,
                        org.bukkit.inventory.ItemStack[] hotbar) throws java.io.IOException {
        saveKit(name, armor, hotbar, null);
    }

    public void saveKit(String name, org.bukkit.inventory.ItemStack[] armor,
                        org.bukkit.inventory.ItemStack[] hotbar, org.bukkit.inventory.ItemStack[] pack)            throws java.io.IOException {
        if (name == null || !name.matches("[A-Za-z0-9_-]{1,32}"))
            throw new IllegalArgumentException("kit name must use 1..32 letters, digits, underscores, or hyphens");
        if (armor == null || armor.length != 5 || hotbar == null || hotbar.length != CrowdState.HOTBAR_SIZE)
            throw new IllegalArgumentException("kit requires five equipment items and nine hotbar items");
        java.io.File file = new java.io.File(plugin.getDataFolder(), "kits.yml");
        org.bukkit.configuration.file.YamlConfiguration yaml =
                org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
        String base = "kits." + name;
        writeKitItems(yaml, base, armor, hotbar);

        if (pack != null) yaml.set(base + ".inventory", java.util.Arrays.stream(pack)
                .map(KitYamlStore::serializeItem).toList());
        LoadoutRegistry candidate = new LoadoutRegistry();
        loadKits(candidate, yaml);
        String previousSelection = selectedKitName();
        KitYamlStore.saveAtomically(file, yaml);
        loadouts = candidate;
        try { selectedKitId = loadouts.require(previousSelection).id(); }
        catch (IllegalArgumentException missing) { selectedKitId = loadouts.defaultKitId(); }
    }

    public void duplicateKit(String sourceName, String name, org.bukkit.inventory.ItemStack[] armor,
                             org.bukkit.inventory.ItemStack[] hotbar, org.bukkit.inventory.ItemStack[] pack) throws java.io.IOException {        if (name == null || !name.matches("[A-Za-z0-9_-]{1,32}"))
            throw new IllegalArgumentException("kit name must use 1..32 letters, digits, underscores, or hyphens");
        loadouts.require(sourceName);
        if (hasKit(name)) throw new IllegalArgumentException("kit already exists: " + name);
        java.io.File file = new java.io.File(plugin.getDataFolder(), "kits.yml");
        org.bukkit.configuration.file.YamlConfiguration yaml =
                org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
        org.bukkit.configuration.ConfigurationSection source = yaml.getConfigurationSection("kits." + sourceName);
        if (source == null) throw new IllegalArgumentException("kit YAML entry not found: " + sourceName);
        String destination = "kits." + name;
        for (String key : source.getKeys(true)) {
            if (!source.isConfigurationSection(key)) yaml.set(destination + "." + key, source.get(key));
        }
        writeKitItems(yaml, destination, armor, hotbar);
        if (pack != null) yaml.set(destination + ".inventory", java.util.Arrays.stream(pack)
                .map(KitYamlStore::serializeItem).toList());
        LoadoutRegistry candidate = new LoadoutRegistry();
        loadKits(candidate, yaml);
        String previousSelection = selectedKitName();
        KitYamlStore.saveAtomically(file, yaml);
        loadouts = candidate;
        try { selectedKitId = loadouts.require(previousSelection).id(); }
        catch (IllegalArgumentException missing) { selectedKitId = loadouts.defaultKitId(); }
    }

    private static void writeKitItems(org.bukkit.configuration.file.YamlConfiguration yaml, String base,
                                      org.bukkit.inventory.ItemStack[] armor,                                      org.bukkit.inventory.ItemStack[] hotbar) {
        String[] armorNames = {"helmet", "chestplate", "leggings", "boots"};
        for (int i = 0; i < armorNames.length; i++) yaml.set(base + ".armor." + armorNames[i], KitYamlStore.serializeItem(armor[i]));
        yaml.set(base + ".offhand", KitYamlStore.serializeItem(armor[4]));
        java.util.ArrayList<java.util.Map<String, Object>> items = new java.util.ArrayList<>(CrowdState.HOTBAR_SIZE);
        for (org.bukkit.inventory.ItemStack item : hotbar) items.add(KitYamlStore.serializeItem(item));
        yaml.set(base + ".hotbar", items);
    }

    public void deleteKit(String name) throws java.io.IOException {
        if (loadouts.size() <= 1) throw new IllegalArgumentException("the last kit cannot be deleted");
        LoadoutRegistry.Kit deleted = loadouts.require(name);
        org.bukkit.configuration.file.YamlConfiguration yaml = org.bukkit.configuration.file.YamlConfiguration
                .loadConfiguration(new java.io.File(plugin.getDataFolder(), "kits.yml"));
        String replacement = null;
        for (int i = 0; i < loadouts.size(); i++) {
            LoadoutRegistry.Kit candidateKit = loadouts.byId((short) i);
            if (candidateKit.id() != deleted.id()) { replacement = candidateKit.name(); break; }
        }
        if (replacement == null) throw new IllegalStateException("no replacement kit found");
        if (yaml.getString("default-kit", "").equalsIgnoreCase(name)) yaml.set("default-kit", replacement);
        if (yaml.getString("pvp.team-a", "").equalsIgnoreCase(name)) yaml.set("pvp.team-a", replacement);
        if (yaml.getString("pvp.team-b", "").equalsIgnoreCase(name)) yaml.set("pvp.team-b", replacement);
        yaml.set("kits." + name, null);
        LoadoutRegistry candidate = new LoadoutRegistry();
        loadKits(candidate, yaml);
        String previousSelection = selectedKitName();
        KitYamlStore.saveAtomically(new java.io.File(plugin.getDataFolder(), "kits.yml"), yaml);
        loadouts = candidate;
        try { selectedKitId = loadouts.require(previousSelection).id(); }
        catch (IllegalArgumentException missing) { selectedKitId = loadouts.defaultKitId(); }
    }

    public void assignTeamKit(int team, String name) throws java.io.IOException {
        if (team != 0 && team != 1) throw new IllegalArgumentException("team must be 0 or 1");
        loadouts.require(name);
        java.io.File file = new java.io.File(plugin.getDataFolder(), "kits.yml");
        org.bukkit.configuration.file.YamlConfiguration yaml =
                org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
        yaml.set(team == 0 ? "pvp.team-a" : "pvp.team-b", name);
        LoadoutRegistry candidate = new LoadoutRegistry();
        loadKits(candidate, yaml);
        KitYamlStore.saveAtomically(file, yaml);
        String previousSelection = selectedKitName();
        loadouts = candidate;
        try { selectedKitId = loadouts.require(previousSelection).id(); }
        catch (IllegalArgumentException missing) { selectedKitId = loadouts.defaultKitId(); }
    }

    public void setKitWeight(String name, int weight) throws java.io.IOException {
        if (weight < 0 || weight > 100_000) throw new IllegalArgumentException("kit weight must be 0..100000");
        loadouts.require(name);
        java.io.File file = new java.io.File(plugin.getDataFolder(), "kits.yml");
        org.bukkit.configuration.file.YamlConfiguration yaml =
                org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
        yaml.set("kits." + name + ".weight", weight);
        LoadoutRegistry candidate = new LoadoutRegistry();
        loadKits(candidate, yaml);
        String previousSelection = selectedKitName();
        KitYamlStore.saveAtomically(file, yaml);
        loadouts = candidate;
        try { selectedKitId = loadouts.require(previousSelection).id(); }
        catch (IllegalArgumentException missing) { selectedKitId = loadouts.defaultKitId(); }
    }
    public double spawnRadius() { return spawnRadius; }
    public void scheduleTemporaryBlockRollback(Location location, org.bukkit.Material original, org.bukkit.Material placed,                                        int delayTicks) {
        int worldIndex = terrain.worldIndexFor(location.getWorld());
        temporaryBlocks.schedule(worldIndex, location.getBlockX(), location.getBlockY(), location.getBlockZ(),
                (short) original.ordinal(), (short) placed.ordinal(), (int) tick, delayTicks);
    }
    public void setSpawnRadius(double radius) {
        if (!Double.isFinite(radius) || radius < 1.0 || radius > 128.0) {
            throw new IllegalArgumentException("spawn radius must be between 1 and 128 blocks");
        }
        spawnRadius = radius;
    }

    public void clear() {
        CrowdState state = arena.current();
        CrowdState next = arena.next();
        spawner.clear(state, next);

        burningCarts.forEach(cart -> {
            if (cart.realCart != null && cart.realCart.isValid()) cart.realCart.remove();
        });
        crystals.forEach(crystal -> pearlsInFlight.add(new long[] {crystal.entity, 0}));
        burningCarts.clear();
        playerPopTicks.clear();
        crystals.clear();
        summoner.cancel();
        cannon.clear();
        acting.dismiss();
        releaseRingChunks();
        gliding.clear();
        orderSpoke(SpokeOrder.Kind.FREE, null);
        orderNull(NullOrder.Kind.FREE);
        arrowsOut.forEach(shot -> ((org.bukkit.entity.Arrow) shot[0]).remove());
        arrowsOut.clear();
        restoreTemporaryBlocks(Integer.MAX_VALUE);
        pearlsInFlight.forEach(pearl -> pearl[1] = 0);
        removeLandedPearls();
        for (int v = 0; v < MAX_VIEWERS; v++) {
            ViewerState viewer = viewerStates[v];
            if (viewer != null && viewers[v] != null) {
                for (int j = 0; j < viewer.visibleCount; j++) {
                    int id = viewer.visibleEntityId(j), slot = VirtualEntityIds.slot(id, capacity);
                    send(viewers[v], new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(id));
                    if (slot >= 0 && slot < capacity) send(viewers[v], packets.playerInfoRemove(profileId(slot)));
                }
            }
            if (viewer != null) {
                viewer.visibleCount = 0;
                viewer.publishEmpty();
            }
            viewerTeamReady[v] = false;
        }
        java.util.Arrays.fill(actorLoadoutPackets, null);
        java.util.Arrays.fill(actorKits, null);
        java.util.Arrays.fill(bodyRemoved, false);
        java.util.Arrays.fill(carried, null);
        java.util.Arrays.fill(killerNames, null);
        java.util.Arrays.fill(weaponNames, null);
        java.util.Arrays.fill(creditNames, null);
        java.util.Arrays.fill(creditSlot, -1);
        java.util.Arrays.fill(sharedFlagsSent, (byte) 0);
        java.util.Arrays.fill(digProgress, 0.0f);
        java.util.Arrays.fill(digLastStage, (byte) -1);
        java.util.Arrays.fill(digPrevHotbar, (byte) -1);
        java.util.Arrays.fill(digShowingTool, false);
        names.clear();
    }

    public long lastTickNanos() { return lastTickNanos; }
    public int visibleCount(Player player) {
        int v = viewerIndex(player, false);
        return v < 0 || viewerStates[v] == null ? 0 : viewerStates[v].visibleCount;
    }
    public long bytesPerSecond(Player player) {
        int v = viewerIndex(player, false);
        return v < 0 || viewerStates[v] == null ? 0 : viewerStates[v].estimatedBytesPerSecond;
    }

    private void restoreTemporaryBlocks(int now) {
        while (temporaryBlocks.pollDue(now, temporaryBlockEntry)) {
            org.bukkit.World world = terrain.worldAt(temporaryBlockEntry.worldIndex);
            if (world == null || temporaryBlockEntry.originalType < 0 || temporaryBlockEntry.placedType < 0) continue;
            org.bukkit.Material[] materials = org.bukkit.Material.values();
            if (temporaryBlockEntry.originalType >= materials.length || temporaryBlockEntry.placedType >= materials.length) continue;
            org.bukkit.Material placed = materials[temporaryBlockEntry.placedType];
            org.bukkit.Material original = materials[temporaryBlockEntry.originalType];
            org.bukkit.block.Block block = world.getBlockAt(temporaryBlockEntry.x, temporaryBlockEntry.y, temporaryBlockEntry.z);
            if (block.getType() == placed) {
                block.setType(original, false);
                terrain.markExternalBlockChange(block);
            }
        }
    }

    private void removeLandedPearls() {
        for (var it = pearlsInFlight.iterator(); it.hasNext(); ) {
            long[] pearl = it.next();
            if (pearl[1] > tick) continue;
            it.remove();
            for (int v = 0; v < MAX_VIEWERS; v++) {
                if (viewers[v] != null && viewers[v].isOnline()) send(viewers[v],
                        new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket((int) pearl[0]));
            }
        }
    }

    private void tick() {
        long start = System.nanoTime();
        restoreTemporaryBlocks((int) tick);
        removeLandedPearls();
        burnCarts();
        runCreeperMoves();
        setOffCrystals();
        restorePlacingHands();
        summoner.tick(tick);
        followLeader();
        dropGoneVictims();
        cannon.tick(tick);
        arrowsOut.removeIf(shot -> {
            if (tick < (long) shot[1]) return false;
            ((org.bukkit.entity.Arrow) shot[0]).remove();
            return true;
        });
        terrain.refreshDirtySections();
        int worldsCount = Math.min(worlds.length, terrain.worldCount());
        for (int i = 0; i < worldsCount; i++) worlds[i] = terrain.cacheAt(i);
        playerPopTicks.values().removeIf(poppedAt -> tick - poppedAt > 80L);
        players.clear();
        for (Player player : Bukkit.getOnlinePlayers()) {
            int before = players.count;
            int id = ((CraftPlayer) player).getHandle().getId();
            players.add(id, terrain.worldIndexFor(player.getWorld()),
                    player.getX(), player.getY(), player.getZ(), PlayerTargeting.isTargetable(player.getGameMode(),
                            player.isOnline(), player.isDead(), player.isInvulnerable(), player.getHealth()),
                    ((CraftPlayer) player).getHandle().isBlocking());
            if (players.count > before) {
                players.nullAlly[before] = summoner.isAlly(player.getUniqueId());
                players.using[before] = visibleUse(((CraftPlayer) player).getHandle());
                players.yaw[before] = player.getLocation().getYaw();
                players.charge[before] = ((CraftPlayer) player).getHandle().getAttackStrengthScale(0.0f);
                players.health[before] = (float) (player.getHealth() + player.getAbsorptionAmount());
                boolean hasElyMace = isElyMacer(player);
                players.elyMacer[before] = hunterOfFliers && hasElyMace;
                players.elyMacerDiving[before] = hasElyMace && isDivingWithElytra(player);
                var chest = player.getInventory().getChestplate();
                players.gliding[before] = player.isGliding();
                players.wearingElytra[before] = (chest != null && chest.getType() == org.bukkit.Material.ELYTRA)
                        || player.isGliding();
                Long poppedAt = playerPopTicks.get(id);
                players.poppedRecently[before] = poppedAt != null && (tick - poppedAt) >= 2L && (tick - poppedAt) <= 64L;
                samplePlayerCobwebExposure(player.getWorld(), ((CraftPlayer) player).getHandle(), players, before);
            }
        }
        kernel.clearCartThreats();
        for (int wi = 0; wi < worldsCount; wi++) {
            org.bukkit.World world = terrain.worldAt(wi);
            if (world == null) continue;
            for (org.bukkit.entity.minecart.ExplosiveMinecart cart
                    : world.getEntitiesByClass(org.bukkit.entity.minecart.ExplosiveMinecart.class)) {
                if (cart.isDead() || !cart.isValid()) continue;
                org.bukkit.Location at = cart.getLocation();
                kernel.addCartThreat(wi, cart.getEntityId(), at.getX(), at.getY(), at.getZ(), false);
            }
            for (org.bukkit.entity.TNTPrimed tnt
                    : world.getEntitiesByClass(org.bukkit.entity.TNTPrimed.class)) {
                if (tnt.isDead() || !tnt.isValid() || tnt.getFuseTicks() > 8) continue;
                org.bukkit.Location at = tnt.getLocation();
                org.bukkit.util.Vector vel = tnt.getVelocity();
                int lead = Math.min(4, Math.max(0, tnt.getFuseTicks()));
                kernel.addCartThreat(wi, tnt.getEntityId(),
                        at.getX() + vel.getX() * lead, at.getY() + vel.getY() * lead, at.getZ() + vel.getZ() * lead, true);
            }
            for (org.bukkit.entity.Creeper creeper
                    : world.getEntitiesByClass(org.bukkit.entity.Creeper.class)) {
                if (creeper.isDead() || !creeper.isValid()) continue;
                if (!creeper.isIgnited() && creeper.getFuseTicks() <= 0) continue;
                int remaining = Math.max(0, creeper.getMaxFuseTicks() - creeper.getFuseTicks());
                if (remaining > 8) continue;
                org.bukkit.Location at = creeper.getLocation();
                kernel.addCartThreat(wi, creeper.getEntityId(), at.getX(), at.getY(), at.getZ(), true);
            }
        }
        for (CreeperMove go : creeperMoves) {
            if (go.move == CreeperTech.Move.JUMP_PAD) continue;
            long age = tick - go.start;
            if (go.move == CreeperTech.Move.WEB) {
                if (20L - age > 8L) continue;
                double wx = Math.floor(go.fromX + go.dirX * 1.6) + 0.5;
                double wz = Math.floor(go.fromZ + go.dirZ * 1.6) + 0.5;
                int id = go.tntA >= 0 ? go.tntA : (go.actorId ^ 0x515151);
                kernel.addCartThreat(go.worldIndex, id, wx, Math.floor(go.fromY) + 0.5, wz, true);
            } else if (go.move == CreeperTech.Move.CREEPER_THROW) {
                if (4L + go.flight - age > 8L) continue;
                boolean airborne = age >= 4;
                int id = go.creeperA >= 0 ? go.creeperA : (go.actorId ^ 0x616161);
                kernel.addCartThreat(go.worldIndex, id,
                        airborne ? go.aimX : go.px, airborne ? go.aimY + 0.3 : go.py, airborne ? go.aimZ : go.pz, true);
            } else if (!go.launched) {
                if (go.lobAt - age > 8L) continue;
                double cx = go.fromX + go.dirX * 2.0, cz = go.fromZ + go.dirZ * 2.0;
                int id = go.tntA >= 0 ? go.tntA : (go.creeperA >= 0 ? go.creeperA : (go.actorId ^ 0x717171));
                kernel.addCartThreat(go.worldIndex, id, cx, go.fromY + 0.5, cz, true);
            } else if (!go.fired) {
                if (go.lobAt + go.flight - age > 8L) continue;
                int id = go.tntA >= 0 ? go.tntA : (go.actorId ^ 0x727272);
                kernel.addCartThreat(go.worldIndex, id, go.aimX, go.aimY + 0.5, go.aimZ, true);
            } else if (go.move == CreeperTech.Move.DUNK && !go.launchedB) {
                if (go.lobAt + go.flight + 8L - age > 8L) continue;
                int id = go.tntB >= 0 ? go.tntB : (go.actorId ^ 0x737373);
                kernel.addCartThreat(go.worldIndex, id, go.aimX, go.aimY + 0.5, go.aimZ, true);
            }
        }
        router.tick();
        int activeCount = spawner.activeCount();
        if (activeCount > 0 && !paused) {
            CrowdState previous = arena.current();
            CrowdState next = arena.next();
            if (HumanMovementKernel.thinsDistant(activeCount))
                kernel.step(previous, next, activeCount, 0.05f, tick, worlds, players, players.count, fullRateRadius);
            else kernel.step(previous, next, activeCount, 0.05f, tick, worlds, players, players.count);
            applyAttackIntents(next);
            if (tick % 20 == 0) scavengeGroundLoot(next, activeCount);
            if (tick % 20 == 0) placeCobwebTraps(next, activeCount);
            tickPendingHitWeb(next, activeCount);
            tickCobwebUtilities(next, activeCount);
            tickPendingWebDrain(next, activeCount);
            placeWaterMlg(next, activeCount);
            arena.swap();
            applyThorns(arena.current());
        }
        if (tick % 20 == 10) SpokeGuard.assign(arena.current(), activeCount, spokeGuards);
        if (tick % 10 == 5) spokeCannons(arena.current(), activeCount, tick);
        for (int slot = 0; slot < activeCount; slot++)
            if ((arena.current().damageEvents[slot] & NpcDamage.EVENT_RESPAWN) != 0) flush(slot);
        environmentTick(arena.current(), activeCount);
        processWaterMlg(arena.current());
        drainHits();

        acting.tick();
        if (!paused) removeBodies(arena.current(), activeCount);
        for (int slot = 0; slot < activeCount; slot++) {
            tickDigging(arena.current(), slot);
            flush(slot);
            flying(arena.current(), slot);
            if ((arena.current().flags[slot] & CrowdState.ACTIVE) != 0) {
                syncBurning(arena.current(), slot);
                syncOffhand(arena.current(), slot);
            }
        }
        releaseExpiredNames(arena.current(), activeCount);
        nativeHits.clear();
        viewerGrid.rebuild(arena.current(), activeCount);
        int viewerCount = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (viewerCount == MAX_VIEWERS) break;
            int v = viewerCount++;
            ensureViewerState(v);
            if (viewers[v] != null && viewers[v] != player && !viewers[v].isOnline()) hitBridge.detach(viewers[v]);
            boolean newViewer = viewers[v] != player;
            viewers[v] = player;
            if (newViewer || resyncDue(player)) resetViewerState(v);
            int wi = terrain.worldIndexFor(player.getWorld());
            ViewerState state = viewerStates[v];
            state.worldIndex = wi; state.x = player.getX(); state.y = player.getY(); state.z = player.getZ();
            state.playerEntityId = ((CraftPlayer) player).getHandle().getId();
            int clientViewDistance = player.getClientViewDistance();
            if (clientViewDistance <= 0) clientViewDistance = player.getSendViewDistance();
            if (clientViewDistance <= 0) clientViewDistance = player.getWorld().getViewDistance();
            state.trackingRadius = Math.max(16.0, Math.min(viewDistance, clientViewDistance * 16.0));
            UUID chosenBy = player.getUniqueId();
            state.trackingRadius = Math.max(ViewerPrefs.MIN_RADIUS, viewerPrefs().radius(chosenBy, state.trackingRadius));
            int chosenCap = Math.min(capacity, viewerPrefs().cap(chosenBy, visibleCap));
            if (state.visibleCap != chosenCap) state.setVisibleCap(chosenCap);
            Vector direction = player.getEyeLocation().getDirection();
            state.lookX = direction.getX(); state.lookZ = direction.getZ();
            viewerSchedulers[v].update(state, arena.current(), activeCount, viewerGrid, tick);
            emitViewer(v, player, state);
            effectsSent[v] = 0;
            syncNametags(v, player, state);
            hitBridge.attach(player, state, arena.current());
        }
        for (int v = viewerCount; v < MAX_VIEWERS; v++) {
            if (viewers[v] != null) {
                if (!viewers[v].isOnline()) hitBridge.detach(viewers[v]);
                viewers[v] = null;
                viewerStates[v] = null;
                viewerSchedulers[v] = null;
                sentX[v] = sentY[v] = sentZ[v] = null;
                lastExactTick[v] = null;
            }
        }
        if (!debugViewers.isEmpty()) renderDebug(viewerCount);
        tick++;
        lastTickNanos = System.nanoTime() - start;
    }

    private void renderDebug(int viewerCount) {
        CrowdState state = arena.current();
        int active = actorCount();
        double tickMs = lastTickNanos / 1.0e6;
        boolean drawMarkers = (tick & 1L) == 0L;
        org.bukkit.Particle.DustOptions groundDust = new org.bukkit.Particle.DustOptions(org.bukkit.Color.LIME, 0.85f);
        org.bukkit.Particle.DustOptions airDust = new org.bukkit.Particle.DustOptions(org.bukkit.Color.ORANGE, 0.95f);
        org.bukkit.Particle.DustOptions driftDust = new org.bukkit.Particle.DustOptions(org.bukkit.Color.RED, 1.0f);

        for (int v = 0; v < viewerCount; v++) {
            Player viewer = viewers[v];
            if (viewer == null || !viewer.isOnline() || !debugViewers.contains(viewer.getUniqueId())) continue;
            ViewerState vs = viewerStates[v];
            int worldIndex = vs != null ? vs.worldIndex : terrain.worldIndexFor(viewer.getWorld());
            double px = viewer.getX(), py = viewer.getY(), pz = viewer.getZ();

            int nearestSlot = -1;
            double nearestDistSq = 64.0 * 64.0;
            int markers = 0;

            for (int slot = 0; slot < spawner.activeCount(); slot++) {
                if ((state.flags[slot] & CrowdState.ACTIVE) == 0 || state.worldIndex[slot] != worldIndex) continue;
                double dx = state.x[slot] - px, dy = state.y[slot] - py, dz = state.z[slot] - pz;
                double distSq = dx * dx + dy * dy + dz * dz;
                if (distSq < nearestDistSq) {
                    nearestDistSq = distSq;
                    nearestSlot = slot;
                }
                if (drawMarkers && markers < 24 && distSq <= 32.0 * 32.0) {
                    markers++;
                    boolean onGround = (state.flags[slot] & CrowdState.GROUNDED) != 0;
                    viewer.spawnParticle(org.bukkit.Particle.DUST, state.x[slot], state.y[slot] + 0.05, state.z[slot],
                            1, 0.0, 0.0, 0.0, 0.0, onGround ? groundDust : airDust);
                    if (sentX[v] != null && vs != null && vs.isVisible(slot, state.entityId[slot])) {
                        double drift = Math.hypot(state.x[slot] - sentX[v][slot], state.z[slot] - sentZ[v][slot])
                                + Math.abs(state.y[slot] - sentY[v][slot]);
                        if (drift > 0.15) {
                            viewer.spawnParticle(org.bukkit.Particle.DUST, sentX[v][slot], sentY[v][slot] + 0.05,
                                    sentZ[v][slot], 1, 0.0, 0.0, 0.0, 0.0, driftDust);
                        }
                    }
                }
            }

            int visible = vs != null ? vs.visibleCount : 0;
            String base = String.format(java.util.Locale.ROOT, "DBG act:%d vis:%d %.2fms", active, visible, tickMs);
            String detail;
            if (nearestSlot < 0) {
                detail = " | no NPCs <64m";
            } else {
                boolean dead = (state.flags[nearestSlot] & CrowdState.DEAD) != 0;
                boolean gnd = (state.flags[nearestSlot] & CrowdState.GROUNDED) != 0;
                double speed = Math.hypot(state.vx[nearestSlot], state.vz[nearestSlot]);
                double drift = sentX[v] != null && vs != null && vs.isVisible(nearestSlot, state.entityId[nearestSlot])
                        ? Math.hypot(state.x[nearestSlot] - sentX[v][nearestSlot], state.z[nearestSlot] - sentZ[v][nearestSlot])
                                + Math.abs(state.y[nearestSlot] - sentY[v][nearestSlot])
                        : 0.0;
                String mode = (state.flags[nearestSlot] & CrowdState.PVP) != 0 ? "PVP"
                        : (state.flags[nearestSlot] & CrowdState.NEUTRAL) != 0 ? "NEU" : "WND";
                detail = String.format(java.util.Locale.ROOT, " | %s %s %s y=%.2f v=%.1f err=%.2f",
                        npcName(nearestSlot), mode, dead ? "DEAD" : (gnd ? "GND" : "AIR"),
                        state.y[nearestSlot], speed, drift);
            }
            viewer.sendActionBar(net.kyori.adventure.text.Component.text(base + detail,
                    net.kyori.adventure.text.format.NamedTextColor.AQUA));
        }
    }

    private void syncNametags(int v, Player viewer, ViewerState state) {
        if (!viewerTeamReady[v]) return;
        boolean show = nametagsVisible && ViewerState.showNames(state.visibleCount, namesShown[v], nametagLimit);
        if (show == namesShown[v]) return;
        namesShown[v] = show;
        send(viewer, teamPackets.visibilityPacket(0, show));
        send(viewer, teamPackets.visibilityPacket(1, show));
        send(viewer, teamPackets.visibilityPacket(NpcTeamPackets.NEUTRAL_TEAM, show));
    }

    private boolean mayShowEffect(int v, CrowdState state, int slot) {
        double dx = state.x[slot] - viewerStates[v].x, dz = state.z[slot] - viewerStates[v].z;
        if (dx * dx + dz * dz > EFFECT_DISTANCE * EFFECT_DISTANCE || effectsSent[v] >= EFFECTS_PER_TICK) return false;
        effectsSent[v]++;
        return true;
    }

    private void emitViewer(int viewerIndex, Player viewer, ViewerState state) {
        for (int i = 0; i < state.removedCount; i++) {
            int id = state.removedActorId(i), slot = VirtualEntityIds.slot(id, capacity);
            send(viewer, new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(id));
            if (slot >= 0 && slot < capacity) send(viewer, packets.playerInfoRemove(profileId(slot)));
        }
        for (int i = 0; i < state.spawnCount; i++) {
            int id = state.spawnedActorId(i), slot = VirtualEntityIds.slot(id, capacity);
            if (slot < 0 || slot >= capacity) continue;
            CrowdState a = arena.current();
            LoadoutRegistry.Kit kit = actorKits[slot];
            if (kit == null || actorLoadoutPackets[slot] == null || bodyRemoved[slot]) continue;
            boolean crouching = (a.flags[slot] & CrowdState.CROUCHING) != 0;
            Packet<?>[] spawn = packets.spawn(id, profileId(slot), npcName(slot), a.x[slot], a.y[slot], a.z[slot],
                    a.yaw[slot], a.pitch[slot], crouching, a.itemUseState[slot], skinTexture(slot, kit), skinSignature(slot, kit));
            for (Packet<?> packet : spawn) send(viewer, packet);
            boolean fallen = (a.flags[slot] & CrowdState.DEAD) != 0;
            if (fallen) send(viewer, packets.deathPose(id));
            boolean burning = a.fireTicks[slot] > 0;
            boolean sprinting = (a.flags[slot] & CrowdState.SPRINTING) != 0;
            boolean invisible = a.invisible[slot] != 0;
            boolean isGliding = gliding.get(slot) || (a.flags[slot] & CrowdState.GLIDING) != 0;
            if (!fallen || !dropsKit(a, slot)) {
                send(viewer, actorLoadoutPackets[slot].initialEquipment());
                if (a.armorBrokenMask[slot] != 0) {
                    Packet<?> broken = brokenArmorPacket(id, a.armorBrokenMask[slot]);
                    if (broken != null) send(viewer, broken);
                }
                if (offhandLook(a, slot) != 0) send(viewer, offhandPacket(a, slot));
            }
            if (isGliding) {
                send(viewer, packets.chest(id, org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(
                        new org.bukkit.inventory.ItemStack(org.bukkit.Material.ELYTRA))));
                send(viewer, packets.gliding(id, true, invisible));
            } else if (burning || crouching || sprinting || invisible) {
                send(viewer, packets.sharedFlags(id, burning, crouching, sprinting, invisible));
            }
            sentX[viewerIndex][slot] = a.x[slot]; sentY[viewerIndex][slot] = a.y[slot]; sentZ[viewerIndex][slot] = a.z[slot];
            lastExactTick[viewerIndex][slot] = tick;
        }
        if (state.spawnCount > 0) {
            if (!viewerTeamReady[viewerIndex]) {
                send(viewer, teamPackets.teamDefinitionPacket(0));
                send(viewer, teamPackets.teamDefinitionPacket(1));
                send(viewer, teamPackets.teamDefinitionPacket(NpcTeamPackets.DEAD_TEAM));
                send(viewer, teamPackets.visibilityPacket(0, nametagsVisible));
                send(viewer, teamPackets.visibilityPacket(1, nametagsVisible));
                send(viewer, teamPackets.teamDefinitionPacket(NpcTeamPackets.NEUTRAL_TEAM));
                send(viewer, teamPackets.visibilityPacket(NpcTeamPackets.NEUTRAL_TEAM, nametagsVisible));
                viewerTeamReady[viewerIndex] = true;
                namesShown[viewerIndex] = nametagsVisible;
            }
            ArrayList<String> teamA = new ArrayList<>(), teamB = new ArrayList<>(), fallen = new ArrayList<>(),
                    neutrals = new ArrayList<>();
            for (int i = 0; i < state.spawnCount; i++) {
                int slot = VirtualEntityIds.slot(state.spawnedActorId(i), capacity);
                if (slot < 0 || slot >= capacity) continue;
                if ((arena.current().flags[slot] & CrowdState.DEAD) != 0) fallen.add(npcName(slot));
                else if (stateTeam(arena.current(), slot) == NpcTeamPackets.NEUTRAL_TEAM) neutrals.add(npcName(slot));
                else if (stateTeam(arena.current(), slot) == 0) teamA.add(npcName(slot)); else teamB.add(npcName(slot));
            }
            if (!teamA.isEmpty()) send(viewer, teamPackets.membershipPacket(0, teamA));
            if (!teamB.isEmpty()) send(viewer, teamPackets.membershipPacket(1, teamB));
            if (!neutrals.isEmpty())
                send(viewer, teamPackets.membershipPacket(NpcTeamPackets.NEUTRAL_TEAM, neutrals));
            if (!fallen.isEmpty()) send(viewer, teamPackets.membershipPacket(NpcTeamPackets.DEAD_TEAM, fallen));
        }
        for (int i = 0; i < state.updateCount; i++) {
            int slot = VirtualEntityIds.slot(state.updatedActorId(i), capacity);
            if (slot < 0 || slot >= capacity) continue;
            CrowdState a = arena.current();
            int dx = RelativeMoveDelta.encode(a.x[slot], sentX[viewerIndex], slot);
            int dy = RelativeMoveDelta.encode(a.y[slot], sentY[viewerIndex], slot);
            int dz = RelativeMoveDelta.encode(a.z[slot], sentZ[viewerIndex], slot);
            boolean onGround = (a.flags[slot] & CrowdState.GROUNDED) != 0;
            byte yawByte = angle(a.yaw[slot]);
            byte pitchByte = angle(a.pitch[slot]);
            do {
                int stepX = Math.max(-Short.MAX_VALUE, Math.min(Short.MAX_VALUE, dx));
                int stepY = Math.max(-Short.MAX_VALUE, Math.min(Short.MAX_VALUE, dy));
                int stepZ = Math.max(-Short.MAX_VALUE, Math.min(Short.MAX_VALUE, dz));
                send(viewer, packets.move(a.entityId[slot], (short) stepX, (short) stepY, (short) stepZ,
                        yawByte, pitchByte, onGround));
                dx -= stepX;
                dy -= stepY;
                dz -= stepZ;
            } while (dx != 0 || dy != 0 || dz != 0);
            send(viewer, packets.head(a.entityId[slot], yawByte));
            if ((a.flags[slot] & CrowdState.GLIDING) != 0 || a.diveTimer[slot] > 0
                    || (a.rocketBoostTicks[slot] & 0xff) > 0) {
                send(viewer, packets.motion(a.entityId[slot], a.vx[slot] / 20.0, a.vy[slot], a.vz[slot] / 20.0));
            }
        }
        for (int i = 0; i < state.poseUpdateCount; i++) {
            int id = state.poseUpdateActorId(i), slot = VirtualEntityIds.slot(id, capacity);
            if (slot < 0 || slot >= capacity) continue;
            int flags = arena.current().flags[slot];
            if ((flags & CrowdState.DEAD) != 0) send(viewer, packets.deathPose(id));
            else if ((flags & CrowdState.GLIDING) != 0)
                send(viewer, packets.gliding(id, true, arena.current().invisible[slot] != 0));
            else send(viewer, packets.pose(id, (flags & CrowdState.CROUCHING) != 0));
        }
        for (int i = 0; i < state.equipmentUpdateCount; i++) {
            int id = state.equipmentUpdateActorId(i), slot = VirtualEntityIds.slot(id, capacity);
            if (slot >= 0 && slot < capacity && actorLoadoutPackets[slot] != null
                    && (arena.current().flags[slot] & CrowdState.DEAD) == 0) {
                int hotbar = state.equipmentHotbarSlot(i) & 0xff;
                int kindIndex = slot * CrowdState.HOTBAR_SIZE + hotbar;
                send(viewer, arena.current().weaponKindByHotbar[kindIndex] == ItemKinds.EMPTY_BUCKET
                        ? actorLoadoutPackets[slot].emptyBucketPacket()
                        : actorLoadoutPackets[slot].hotbarPacket(hotbar));
            }
        }
        for (int i = 0; i < state.itemUseUpdateCount; i++) {
            int id = state.itemUseUpdateActorId(i), slot = VirtualEntityIds.slot(id, capacity);
            if (slot >= 0 && slot < capacity && actorLoadoutPackets[slot] != null) {
                send(viewer, actorLoadoutPackets[slot].itemUsePacket(state.itemUseState(i)));
            }
        }
        for (int i = 0; i < state.animateCount; i++) send(viewer, packets.swing(state.animatedActorId(i)));
    }

    private static final double VANILLA_ATTACK_REACH = 3.0;
    private static final double VANILLA_PLACE_REACH = 4.5;
    private static final int[][] CARDINAL_FACES = {
            {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
    };

    private static boolean hasAdjacentSupport(org.bukkit.World world, int x, int y, int z) {
        for (int[] f : CARDINAL_FACES) {
            int ny = y + f[1];
            if (ny < world.getMinHeight() || ny >= world.getMaxHeight()) continue;
            org.bukkit.block.Block neighbor = world.getBlockAt(x + f[0], ny, z + f[2]);
            org.bukkit.Material type = neighbor.getType();
            if (!type.isAir() && !neighbor.isLiquid() && type != org.bukkit.Material.COBWEB && !neighbor.isPassable()) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasVanillaReachAndLos(double eyeX, double eyeY, double eyeZ,
                                                 org.bukkit.World world, int bx, int by, int bz, double reach) {
        if (!world.isChunkLoaded(bx >> 4, bz >> 4) || by < world.getMinHeight() || by >= world.getMaxHeight()) {
            return false;
        }
        double cx = Math.max(bx, Math.min(eyeX, bx + 1.0));
        double cy = Math.max(by, Math.min(eyeY, by + 1.0));
        double cz = Math.max(bz, Math.min(eyeZ, bz + 1.0));
        double dx = eyeX - cx, dy = eyeY - cy, dz = eyeZ - cz;
        if (dx * dx + dy * dy + dz * dz > reach * reach) return false;

        double tx = bx + 0.5, ty = by + 0.5, tz = bz + 0.5;
        double rdx = tx - eyeX, rdy = ty - eyeY, rdz = tz - eyeZ;
        double dist = Math.sqrt(rdx * rdx + rdy * rdy + rdz * rdz);
        if (dist < 1.0e-4) return true;
        org.bukkit.util.RayTraceResult hit = world.rayTraceBlocks(
                new Location(world, eyeX, eyeY, eyeZ),
                new org.bukkit.util.Vector(rdx / dist, rdy / dist, rdz / dist),
                dist, org.bukkit.FluidCollisionMode.NEVER, true);
        if (hit == null || hit.getHitBlock() == null) return true;
        org.bukkit.block.Block hitBlock = hit.getHitBlock();
        if (hitBlock.getX() == bx && hitBlock.getY() == by && hitBlock.getZ() == bz) return true;
        if (hit.getHitBlockFace() != null) {
            org.bukkit.block.Block against = hitBlock.getRelative(hit.getHitBlockFace());
            return against.getX() == bx && against.getY() == by && against.getZ() == bz;
        }
        return false;
    }

    private static boolean isLookingAtBlock(CrowdState state, int slot, double bx, double by, double bz, double minDot) {
        double dx = (bx + 0.5) - state.x[slot];
        double dy = (by + 0.5) - (state.y[slot] + 1.62);
        double dz = (bz + 0.5) - state.z[slot];
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 1.0e-4) return true;
        double yawRad = Math.toRadians(state.yaw[slot]);
        double pitchRad = Math.toRadians(state.pitch[slot]);
        double cosPitch = Math.cos(pitchRad);
        double lookX = -Math.sin(yawRad) * cosPitch;
        double lookY = -Math.sin(pitchRad);
        double lookZ = Math.cos(yawRad) * cosPitch;
        return (dx * lookX + dy * lookY + dz * lookZ) / dist >= minDot;
    }

    private boolean canPlaceBlockAt(CrowdState state, int slot, org.bukkit.World world,
                                    int bx, int by, int bz, boolean requireSupport) {
        double eyeX = state.x[slot], eyeY = state.y[slot] + 1.62, eyeZ = state.z[slot];
        if (!hasVanillaReachAndLos(eyeX, eyeY, eyeZ, world, bx, by, bz, VANILLA_PLACE_REACH)) return false;
        if (!isLookingAtBlock(state, slot, bx, by, bz, 0.70)) return false;
        return !requireSupport || hasAdjacentSupport(world, bx, by, bz);
    }

    private static boolean hasClearRay(org.bukkit.World world, double sx, double sy, double sz,
                                       double tx, double ty, double tz) {
        double dx = tx - sx, dy = ty - sy, dz = tz - sz;
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 1.0e-4) return true;
        return world.rayTraceBlocks(
                new Location(world, sx, sy, sz),
                new org.bukkit.util.Vector(dx / dist, dy / dist, dz / dist),
                dist, org.bukkit.FluidCollisionMode.NEVER, true) == null;
    }

    private static void samplePlayerCobwebExposure(org.bukkit.World world, ServerPlayer handle,
                                                   PlayerSnapshot players, int index) {
        var box = handle.getBoundingBox();
        int bx0 = (int) Math.floor(box.minX + 1.0e-4), bx1 = (int) Math.floor(box.maxX - 1.0e-4);
        int by0 = (int) Math.floor(box.minY + 1.0e-4), by1 = (int) Math.floor(box.maxY - 1.0e-4);
        int bz0 = (int) Math.floor(box.minZ + 1.0e-4), bz1 = (int) Math.floor(box.maxZ - 1.0e-4);
        boolean hasWeb = false, hasExposed = false;
        double sumX = 0.0, sumZ = 0.0;
        double px = handle.getX(), pz = handle.getZ();
        for (int bx = bx0; bx <= bx1; bx++) {
            for (int bz = bz0; bz <= bz1; bz++) {
                if (!world.isChunkLoaded(bx >> 4, bz >> 4)) return;
                double ix0 = Math.max(box.minX, bx), ix1 = Math.min(box.maxX, bx + 1.0);
                double iz0 = Math.max(box.minZ, bz), iz1 = Math.min(box.maxZ, bz + 1.0);
                double area = Math.max(0.0, ix1 - ix0) * Math.max(0.0, iz1 - iz0);
                if (area <= 1.0e-7) continue;
                for (int by = by0; by <= by1; by++) {
                    double iy0 = Math.max(box.minY, by), iy1 = Math.min(box.maxY, by + 1.0);
                    double vol = area * Math.max(0.0, iy1 - iy0);
                    if (vol <= 1.0e-7) continue;
                    org.bukkit.Material type = world.getBlockAt(bx, by, bz).getType();
                    if (type == org.bukkit.Material.COBWEB) {
                        hasWeb = true;
                    } else if (!type.isSolid()) {
                        hasExposed = true;
                        double cx = (ix0 + ix1) * 0.5 - px;
                        double cz = (iz0 + iz1) * 0.5 - pz;
                        sumX += cx * vol;
                        sumZ += cz * vol;
                    }
                }
            }
        }
        players.touchingCobweb[index] = hasWeb;
        players.allInCobweb[index] = hasWeb && !hasExposed;
        double len = Math.hypot(sumX, sumZ);
        if (hasWeb && hasExposed && len > 1.0e-4) {
            players.webExposedX[index] = (float) (sumX / len);
            players.webExposedZ[index] = (float) (sumZ / len);
        }
    }

    private static boolean hasAttackLineOfSight(org.bukkit.World world, double eyeX, double eyeY, double eyeZ,
                                                ServerPlayer target) {
        double tx = target.getX(), tz = target.getZ();
        double targetFeet = target.getY();
        if (hasClearRay(world, eyeX, eyeY, eyeZ, tx, targetFeet + 0.9, tz)
                || hasClearRay(world, eyeX, eyeY, eyeZ, tx, targetFeet + target.getEyeHeight(), tz)) {
            return true;
        }
        var box = target.getBoundingBox();
        double edgeX = eyeX < box.minX ? box.minX + 0.04 : eyeX > box.maxX ? box.maxX - 0.04 : tx;
        double edgeZ = eyeZ < box.minZ ? box.minZ + 0.04 : eyeZ > box.maxZ ? box.maxZ - 0.04 : tz;
        return hasClearRay(world, eyeX, eyeY, eyeZ, edgeX, targetFeet + 0.35, edgeZ)
                || hasClearRay(world, eyeX, eyeY, eyeZ, edgeX, targetFeet + 0.95, edgeZ)
                || hasClearRay(world, eyeX, eyeY, eyeZ, edgeX, targetFeet + 1.55, edgeZ);
    }

    private static boolean isEntireBodyInCobweb(org.bukkit.World world,
                                                double minX, double minY, double minZ,
                                                double maxX, double maxY, double maxZ) {
        int bx0 = (int) Math.floor(minX + 1.0e-4), bx1 = (int) Math.floor(maxX - 1.0e-4);
        int by0 = (int) Math.floor(minY + 1.0e-4), by1 = (int) Math.floor(maxY - 1.0e-4);
        int bz0 = (int) Math.floor(minZ + 1.0e-4), bz1 = (int) Math.floor(maxZ - 1.0e-4);
        for (int bx = bx0; bx <= bx1; bx++) {
            for (int bz = bz0; bz <= bz1; bz++) {
                if (!world.isChunkLoaded(bx >> 4, bz >> 4)) return false;
                for (int by = by0; by <= by1; by++) {
                    if (world.getBlockAt(bx, by, bz).getType() != org.bukkit.Material.COBWEB) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private void applyAttackIntents(CrowdState state) {
        for (int i = 0; i < spawner.activeCount(); i++) {
            if ((state.flags[i] & CrowdState.ATTACK_INTENT) == 0) {
                state.damageEvents[i] &= ~(NpcDamage.EVENT_SMASH | NpcDamage.EVENT_WIND);
                continue;
            }
            int playerId = state.combatTargetPlayerId[i];
            if (playerId < 0) continue;
            boolean smashedPlayer = false;
            for (Player player : Bukkit.getOnlinePlayers()) {
                ServerPlayer target = ((CraftPlayer) player).getHandle();
                if (target.getId() != playerId || terrain.worldIndexFor(player.getWorld()) != state.worldIndex[i]
                        || !PlayerTargeting.isTargetable(player.getGameMode(), player.isOnline(), player.isDead(),
                        player.isInvulnerable(), player.getHealth())) continue;
                double eyeX = state.x[i], eyeY = state.y[i] + 1.62, eyeZ = state.z[i];
                Vec3 move = target.getKnownMovement();
                double rdx = target.getX() - state.x[i], rdz = target.getZ() - state.z[i];
                double rflat = Math.hypot(rdx, rdz);
                double approach = rflat > 1.0e-4 ? -(move.x * rdx + move.z * rdz) / rflat : 0.0;
                boolean airborne = !target.onGround() || move.y < -0.05;
                double attackReach = CombatHitRules.effectiveMeleeReach(approach, airborne,
                        state.entityId[i] * 31L + ((state.swings[i] - 1) & 0xff));
                if (!CombatHitRules.withinReach(eyeX, eyeY, eyeZ, target.getX(), target.getY(), target.getZ(),
                        attackReach)) continue;
                var targetBox = target.getBoundingBox();
                if (isEntireBodyInCobweb(player.getWorld(), targetBox.minX, targetBox.minY, targetBox.minZ,
                        targetBox.maxX, targetBox.maxY, targetBox.maxZ)) continue;
                if (!hasAttackLineOfSight(player.getWorld(), eyeX, eyeY, eyeZ, target)) continue;
                if (target.level() instanceof ServerLevel level) {
                    int hotbar = state.hotbarSlot[i] & 0xff;
                    int weaponIndex = i * CrowdState.HOTBAR_SIZE + hotbar;
                    boolean isMace = state.weaponKindByHotbar[weaponIndex] == ItemKinds.MACE;
                    boolean isCrit = CombatGenomeRules.isFallingStrike(state, i);
                    boolean isCharged = CombatGenomeRules.isChargedSwing(state, i);
                    boolean isSprinting = (state.flags[i] & CrowdState.SPRINTING) != 0;
                    boolean isGrounded = (state.flags[i] & CrowdState.GROUNDED) != 0;
                    boolean allowNullSweep = state.rank[i] <= 0 || Math.floorMod(
                            (state.entityId[i] * 31L) ^ (((state.swings[i] - 1) & 0xffL) * 17L) ^ state.personalityGenome[i], 100) < 5;
                    boolean isSweep = !isCrit && !isSprinting && isGrounded && isCharged && allowNullSweep
                            && state.weaponKindByHotbar[weaponIndex] == ItemKinds.SWORD;

                    DamageSource source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
                            .getOrThrow(DamageTypes.PLAYER_ATTACK), new Vec3(state.x[i], state.y[i] + 1.0, state.z[i]))
                            .knownCause(org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK);
                    boolean blocking = target.isBlocking();
                    attackingSlot = i;
                    float blow = CombatGenomeRules.swingDamage(state, i);
                    boolean hurt;
                    try {
                        float applied = blow;
                        if (maceBreach > 0 && isMace)
                            applied *= breachBoost(target, source, applied, maceBreach);
                        hurt = target.hurtServer(level, source, applied);
                    } finally {
                        attackingSlot = -1;
                    }
                    if (!hurt) {
                        if (blocking && state.weaponKindByHotbar[weaponIndex] == ItemKinds.AXE) {
                            target.stopUsingItem();
                            target.getCooldowns().addCooldown(net.minecraft.core.registries.BuiltInRegistries.ITEM
                                    .getKey(net.minecraft.world.item.Items.SHIELD), 100);
                            player.getWorld().playSound(player.getLocation(), org.bukkit.Sound.ITEM_SHIELD_BREAK, 0.9f, 1.0f);
                            if (state.stunSlamPending[i] != 0) target.invulnerableTime = 0;
                        }
                        continue;
                    }
                    if (blocking && state.weaponKindByHotbar[weaponIndex] == ItemKinds.AXE) {
                        target.stopUsingItem();
                        target.getCooldowns().addCooldown(net.minecraft.core.registries.BuiltInRegistries.ITEM
                                .getKey(net.minecraft.world.item.Items.SHIELD), 100);
                        player.getWorld().playSound(player.getLocation(), org.bukkit.Sound.ITEM_SHIELD_BREAK, 0.9f, 1.0f);
                        if (state.stunSlamPending[i] != 0) target.invulnerableTime = 0;
                    }
                    thorns(target, i);

                    int fireAspect = state.fireAspectByHotbar[weaponIndex] & 0xff;
                    if (fireAspect > 0) target.igniteForSeconds(fireAspect * 4.0f);

                    org.bukkit.World bukkitWorld = player.getWorld();
                    if ((state.damageEvents[i] & NpcDamage.EVENT_SMASH) != 0 && isMace) {
                        smashedPlayer = true;
                        state.fallDistance[i] = 0.0f;
                        int wb = state.windBurstByHotbar[weaponIndex] & 0xff;
                        if (wb > 0) {
                            state.damageEvents[i] |= NpcDamage.EVENT_WIND;
                            state.windLaunch[i] = state.y[i] + 1.0;
                            double pushY = wb == 1 ? 0.85 : wb == 2 ? 1.05 : 1.25;
                            KnockbackRules.push(state, i, 0.0, pushY, 0.0);
                            double windMult = wb == 1 ? 1.2 : wb == 2 ? 1.75 : 2.2;
                            double targetBoost = Math.min(1.4, 0.45 * windMult);
                            target.push(0.0, targetBoost, 0.0);
                            target.hurtMarked = true;
                        } else {
                            KnockbackRules.push(state, i, 0.0, 0.3, 0.0);
                        }
                    }
                    double yawRad = Math.toRadians(state.yaw[i]);
                    if (isCrit) {
                        bukkitWorld.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.45f, 1.0f);
                        bukkitWorld.spawnParticle(org.bukkit.Particle.CRIT,
                                target.getX(), target.getY() + 1.0, target.getZ(), 14, 0.25, 0.4, 0.25, 0.18);
                    }
                    if (isSprinting && isCharged) {
                        bukkitWorld.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0f, 1.0f);
                    }
                    if (isSweep) {
                        org.bukkit.Location sweepPos = new org.bukkit.Location(bukkitWorld,
                                state.x[i] - Math.sin(yawRad), state.y[i] + 1.1, state.z[i] + Math.cos(yawRad));
                        bukkitWorld.playSound(sweepPos, org.bukkit.Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 1.0f);
                        bukkitWorld.spawnParticle(org.bukkit.Particle.SWEEP_ATTACK, sweepPos, 1, 0.0, 0.0, 0.0, 0.0);
                        int sweepLvl = state.sweepingEdgeByHotbar[weaponIndex] & 0xff;
                        float sweepDmg = 1.0f + blow * (sweepLvl > 0 ? sweepLvl / (sweepLvl + 1.0f) : 0.0f);
                        for (int other = 0; other < spawner.activeCount(); other++) {
                            if (other == i || state.worldIndex[other] != state.worldIndex[i]
                                    || !CombatRules.canAttack(state, i, other)) continue;
                            double sdx = state.x[other] - target.getX(), sdz = state.z[other] - target.getZ();
                            if (sdx * sdx + sdz * sdz > 1.0 || Math.abs(state.y[other] - target.getY()) > 1.0) continue;
                            if (!CombatHitRules.withinReach(eyeX, eyeY, eyeZ, state.x[other], state.y[other], state.z[other], VANILLA_ATTACK_REACH)) continue;
                            if (!hasClearRay(bukkitWorld, eyeX, eyeY, eyeZ, state.x[other], state.y[other] + 1.0, state.z[other])) continue;
                            CombatRules.meleeHit(state, other, DamageKind.PLAYER_ATTACK, sweepDmg, i,
                                    state.x[i], state.z[i], state.yaw[i], 0.0f, 0);
                        }
                    }

                    float extra = CombatHitRules.extraKnockback(isSprinting && isCharged,
                            state.knockbackByHotbar[weaponIndex] & 0xff);
                    if (extra > 0.0f) {
                        target.knockback(extra, Math.sin(yawRad), -Math.cos(yawRad), source, 0.0f);
                        state.flags[i] &= ~CrowdState.SPRINTING;
                    }

                    if (websPerLife > 0 && pendingHitWebTicks[i] == 0
                            && state.websUsed[i] < state.websCarried[i]
                            && tick - lastHitWebTick[i] >= 12L
                            && !waterMlgActive[i] && pendingWebDrainTicks[i] == 0) {
                        int cobwebSlot = findHotbarKind(state, i, ItemKinds.COBWEB);
                        if (cobwebSlot >= 0) {
                            org.bukkit.block.Block feet = player.getLocation().getBlock();
                            if (feet.getType() != org.bukkit.Material.COBWEB) {
                                long webMix = (state.entityId[i] * 0x9E3779B97F4A7C15L)
                                        ^ (tick * 0xBF58476D1CE4E5B9L)
                                        ^ ((state.swings[i] & 0xffL) * 31L);
                                if (Math.floorMod(webMix, 10) < 3) {
                                    pendingHitWebTicks[i] = 2;
                                    pendingHitWebPlayerId[i] = target.getId();
                                    aimNpcAt(state, i, feet.getX() + 0.5, feet.getY() + 0.5, feet.getZ() + 0.5);
                                    state.hotbarSlot[i] = (byte) cobwebSlot;
                                    state.dirtyEquipmentMask[i] |= 1;
                                }
                            }
                        }
                    }
                }
            }
            if (!smashedPlayer) {
                state.damageEvents[i] &= ~(NpcDamage.EVENT_SMASH | NpcDamage.EVENT_WIND);
            }
        }
    }

    private static float breachBoost(ServerPlayer target, DamageSource source, float damage, int level) {
        float armor = (float) target.getArmorValue();
        float toughness = (float) target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS);
        float plain = net.minecraft.world.damagesource.CombatRules.getDamageAfterAbsorb(target, damage, source, armor, toughness);
        float pierced = net.minecraft.world.damagesource.CombatRules.getDamageAfterAbsorb(target, damage, source,
                armor * Math.max(0.0f, 1.0f - 0.15f * level), toughness);
        return plain > 0.001f ? Math.max(1.0f, pierced / plain) : 1.0f;
    }

    private void thorns(ServerPlayer victim, int attacker) {
        var thorns = victim.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.THORNS);
        for (net.minecraft.world.entity.EquipmentSlot armor : ARMOR) {
            int level = victim.getItemBySlot(armor).getEnchantments().getLevel(thorns);
            if (level <= 0) continue;
            var random = victim.getRandom();
            float damage = HazardRules.thornsDamage(level, random.nextFloat(), random.nextFloat());

            if (damage > 0.0f && thornCount < thornSlots.length) {
                thornSlots[thornCount] = attacker;
                thornDamage[thornCount] = damage;
                thornNames[thornCount++] = victim.getBukkitEntity().displayName();
            }
        }
    }

    private void applyThorns(CrowdState state) {
        for (int i = 0; i < thornCount; i++) {
            int slot = thornSlots[i];
            if (NpcDamage.hurt(state, slot, DamageKind.THORNS, thornDamage[i], NpcDamage.EXTERNAL) > NpcDamage.BLOCKED)
                attribute(slot, thornNames[i], null);
            flush(slot);
            thornNames[i] = null;
        }
        thornCount = 0;
    }

    private static boolean hasMace(LoadoutRegistry.Kit kit) {
        for (int hotbar = 0; hotbar < CrowdState.HOTBAR_SIZE; hotbar++)
            if (kit.hotbarItemKind(hotbar) == ItemKinds.MACE) return true;
        return false;
    }

    private static boolean isDivingWithElytra(Player player) {
        if (player.isOnGround()) return false;
        ServerPlayer handle = ((CraftPlayer) player).getHandle();
        return player.isGliding() || player.getFallDistance() > 1.5f || handle.getDeltaMovement().y < -0.15;
    }

    private static boolean isElyMacer(Player player) {
        var inventory = player.getInventory();
        var chest = inventory.getChestplate();
        if (chest == null || chest.getType() != org.bukkit.Material.ELYTRA) return false;
        for (int slot = 0; slot < 9; slot++) {
            var item = inventory.getItem(slot);
            if (item != null && item.getType() == org.bukkit.Material.MACE) return true;
        }
        return false;
    }

    private static byte visibleUse(ServerPlayer player) {
        if (!player.isUsingItem()) return PlayerSnapshot.USING_NOTHING;
        net.minecraft.world.item.ItemStack used = player.getUseItem();
        if (used.is(net.minecraft.world.item.Items.BOW) || used.is(net.minecraft.world.item.Items.CROSSBOW)
                || used.is(net.minecraft.world.item.Items.TRIDENT)) return PlayerSnapshot.USING_BOW;
        return used.has(net.minecraft.core.component.DataComponents.CONSUMABLE)
                ? PlayerSnapshot.USING_FOOD : PlayerSnapshot.USING_NOTHING;
    }

    public String personalitySummary() {
        return Persona.summary(arena.current(), arena.current().capacity);
    }

    private void scavengeGroundLoot(CrowdState state, int activeCount) {
        if (activeCount == 0) return;
        int checks = Math.min(64, activeCount);
        for (int i = 0; i < checks; i++) {
            int slot = lootScanCursor++ % activeCount;
            if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.WANDER | CrowdState.DEAD))
                    != (CrowdState.ACTIVE | CrowdState.WANDER)
                    || !LootScavengingRules.hasGreed(GenomeTraits.trait(state.personalityGenome[slot], GenomeTraits.LOOT_GREED))) continue;
            org.bukkit.World world = terrain.worldAt(state.worldIndex[slot]);
            if (world == null) continue;
            GroundLootIndex loot = terrain.groundLoot();
            int lootSlot = loot.nearest(state.worldIndex[slot], state.x[slot], state.y[slot], state.z[slot], 100.0);
            org.bukkit.entity.Item closest = loot.itemAt(lootSlot);
            if (closest == null) continue;
            double dx = closest.getX() - state.x[slot], dy = closest.getY() - state.y[slot], dz = closest.getZ() - state.z[slot];
            double closestDistance = dx * dx + dy * dy + dz * dz;

            if (LootScavengingRules.reached(closestDistance)
                    && (carried[slot] == null || carried[slot].size() < CARRY_LIMIT)) {
                int itemId = closest.getEntityId(), amount = closest.getItemStack().getAmount();
                loot.remove(closest);
                if (carried[slot] == null) carried[slot] = new ArrayList<>();
                carried[slot].add(closest.getItemStack().clone());
                closest.remove();
                state.scavengedItems[slot] += amount;
                for (int v = 0; v < MAX_VIEWERS; v++) {
                    Player viewer = viewers[v];
                    if (viewer != null && viewer.isOnline() && viewerStates[v] != null
                            && viewerStates[v].isVisibleEntityId(state.entityId[slot]))
                        send(viewer, packets.takeItem(itemId, state.entityId[slot], amount));
                }
            } else {
                state.targetX[slot] = closest.getX(); state.targetY[slot] = closest.getY(); state.targetZ[slot] = closest.getZ();
                state.wanderDecisionTicks[slot] = 20;
                state.flags[slot] |= CrowdState.SPRINTING;
            }
        }
    }

    private void placeCobwebTraps(CrowdState state, int activeCount) {
        for (int actor = 0; actor < activeCount; actor++) {
            if (state.combatTargetPlayerId[actor] >= 0) webPlayer(state, actor);
            int target = state.combatTargetSlot[actor];
            if (target < 0 || target >= activeCount || actorKits[actor] == null) continue;
            boolean hasCobweb = false;
            int cobwebSlot = -1;
            for (int hotbar = 0; hotbar < CrowdState.HOTBAR_SIZE; hotbar++)
                if (state.weaponKindByHotbar[actor * CrowdState.HOTBAR_SIZE + hotbar] == ItemKinds.COBWEB) {
                    hasCobweb = true; cobwebSlot = hotbar;
                }
            double dx = state.x[target] - state.x[actor], dz = state.z[target] - state.z[actor];
            boolean targetClose = dx * dx + dz * dz <= 16.0;
            org.bukkit.World world = terrain.worldAt(state.worldIndex[actor]);
            if (world == null) continue;
            int blockX = (int) Math.floor(state.x[target]);
            int blockY = (int) Math.floor(state.y[target]);
            int blockZ = (int) Math.floor(state.z[target]);

            if (!hasCobweb || !targetClose || tick - lastTrapTick[actor] < 80
                    || state.websUsed[actor] >= state.websCarried[actor]
                    || !canPlaceBlockAt(state, actor, world, blockX, blockY, blockZ, true)) continue;
            org.bukkit.block.Block block = world.getBlockAt(blockX, blockY, blockZ);
            boolean air = block.getType().isAir();
            if (!UtilityPlacementRules.shouldPlaceCobweb(
                    (state.flags[actor] & (CrowdState.ACTIVE | CrowdState.PVP | CrowdState.DEAD))
                            == (CrowdState.ACTIVE | CrowdState.PVP),
                    hasCobweb, targetClose, air, tick, lastTrapTick[actor])) continue;
            org.bukkit.Material original = block.getType();
            if (!permanentBlocks) temporaryBlocks.schedule(state.worldIndex[actor], blockX, blockY, blockZ,
                    (short) original.ordinal(), (short) org.bukkit.Material.COBWEB.ordinal(), (int) tick, 100);
            block.setType(org.bukkit.Material.COBWEB, false);
            terrain.markExternalBlockChange(block);
            state.websUsed[actor]++;
            state.hotbarSlot[actor] = (byte) cobwebSlot;
            state.dirtyEquipmentMask[actor] |= 1;
            state.flags[actor] |= CrowdState.ANIMATE_INTENT;
            lastTrapTick[actor] = tick;
        }
    }

    private static int findHotbarKind(CrowdState state, int slot, byte kind) {
        int base = slot * CrowdState.HOTBAR_SIZE;
        for (int hotbar = 0; hotbar < CrowdState.HOTBAR_SIZE; hotbar++) {
            if (state.weaponKindByHotbar[base + hotbar] == kind) return hotbar;
        }
        return -1;
    }

    private static void aimNpcAt(CrowdState state, int slot, double tx, double ty, double tz) {
        double dx = tx - state.x[slot];
        double dy = ty - (state.y[slot] + 1.62);
        double dz = tz - state.z[slot];
        double flat = Math.hypot(dx, dz);
        if (flat > 1.0e-4) {
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            state.yaw[slot] = state.desiredYaw[slot] = yaw;
        }
        float pitch = (float) Math.max(-89.0, Math.min(89.0, -Math.toDegrees(Math.atan2(dy, Math.max(1.0e-4, flat)))));
        state.pitch[slot] = state.desiredPitch[slot] = pitch;
    }

    private static boolean isWebReplaceable(org.bukkit.block.Block block) {
        org.bukkit.Material type = block.getType();
        if (type.isAir()) return true;
        return type != org.bukkit.Material.COBWEB && !block.isLiquid() && block.isPassable();
    }

    private static boolean isWaterReplaceable(org.bukkit.block.Block block) {
        org.bukkit.Material type = block.getType();
        if (type.isAir() || type == org.bukkit.Material.COBWEB) return true;
        return !block.isLiquid() && block.isPassable();
    }

    private void tickPendingHitWeb(CrowdState state, int activeCount) {
        for (int actor = 0; actor < activeCount; actor++) {
            int timer = pendingHitWebTicks[actor];
            if (timer <= 0) continue;
            if ((state.flags[actor] & (CrowdState.ACTIVE | CrowdState.PVP | CrowdState.DEAD))
                    != (CrowdState.ACTIVE | CrowdState.PVP) || websPerLife <= 0
                    || state.websUsed[actor] >= state.websCarried[actor]) {
                pendingHitWebTicks[actor] = 0;
                pendingHitWebPlayerId[actor] = -1;
                continue;
            }
            int cobwebSlot = findHotbarKind(state, actor, ItemKinds.COBWEB);
            int targetId = pendingHitWebPlayerId[actor];
            if (cobwebSlot < 0 || targetId < 0) {
                pendingHitWebTicks[actor] = 0;
                pendingHitWebPlayerId[actor] = -1;
                continue;
            }
            Player target = null;
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (((CraftPlayer) player).getHandle().getId() == targetId
                        && terrain.worldIndexFor(player.getWorld()) == state.worldIndex[actor]) {
                    target = player;
                    break;
                }
            }
            if (target == null || !target.isOnline() || target.isDead()) {
                pendingHitWebTicks[actor] = 0;
                pendingHitWebPlayerId[actor] = -1;
                continue;
            }
            org.bukkit.block.Block feet = target.getLocation().getBlock();
            aimNpcAt(state, actor, feet.getX() + 0.5, feet.getY() + 0.5, feet.getZ() + 0.5);
            if ((state.hotbarSlot[actor] & 0xff) != cobwebSlot) {
                state.hotbarSlot[actor] = (byte) cobwebSlot;
                state.dirtyEquipmentMask[actor] |= 1;
            }
            if (timer > 1) {
                pendingHitWebTicks[actor] = (byte) (timer - 1);
                continue;
            }
            pendingHitWebTicks[actor] = 0;
            pendingHitWebPlayerId[actor] = -1;
            org.bukkit.World world = target.getWorld();
            int bx = feet.getX(), by = feet.getY(), bz = feet.getZ();
            if (!isWebReplaceable(feet)) continue;
            if (!canPlaceBlockAt(state, actor, world, bx, by, bz, true)) continue;
            org.bukkit.Material original = feet.getType();
            if (!permanentBlocks) temporaryBlocks.schedule(state.worldIndex[actor], bx, by, bz,
                    (short) original.ordinal(), (short) org.bukkit.Material.COBWEB.ordinal(), (int) tick, 100);
            feet.setType(org.bukkit.Material.COBWEB, false);
            terrain.markExternalBlockChange(feet);
            world.playSound(feet.getLocation(), org.bukkit.Sound.BLOCK_COBWEB_PLACE, 0.8f, 1.0f);
            state.websUsed[actor]++;
            lastHitWebTick[actor] = tick;
            state.flags[actor] |= CrowdState.ANIMATE_INTENT;
        }
    }

    private void tickCobwebUtilities(CrowdState state, int activeCount) {
        if (websPerLife <= 0) return;
        for (int actor = 0; actor < activeCount; actor++) {
            if ((state.flags[actor] & (CrowdState.ACTIVE | CrowdState.PVP | CrowdState.DEAD))
                    != (CrowdState.ACTIVE | CrowdState.PVP) || state.websCarried[actor] <= 0
                    || state.websUsed[actor] >= state.websCarried[actor]
                    || waterMlgActive[actor] || pendingWebDrainTicks[actor] > 0 || pendingHitWebTicks[actor] > 0) {
                continue;
            }
            int cobwebSlot = findHotbarKind(state, actor, ItemKinds.COBWEB);
            if (cobwebSlot < 0) continue;
            org.bukkit.World world = terrain.worldAt(state.worldIndex[actor]);
            if (world == null) continue;

            // 1. Anti-Drain: overwrite opponent's water source/flow with cobweb when they try to wash out of a web
            int playerId = state.combatTargetPlayerId[actor];
            if (playerId >= 0 && tick - lastAntiDrainTick[actor] >= 25L) {
                boolean recentWeb = tick - lastHitWebTick[actor] <= 100L
                        || tick - lastWebbed.getOrDefault(playerId, -1_000L) <= 100L;
                Player target = null;
                if (recentWeb) {
                    for (Player player : Bukkit.getOnlinePlayers()) {
                        if (((CraftPlayer) player).getHandle().getId() == playerId
                                && terrain.worldIndexFor(player.getWorld()) == state.worldIndex[actor]) {
                            target = player;
                            break;
                        }
                    }
                }
                if (target != null && target.isOnline() && !target.isDead()) {
                    double dSq = (target.getX() - state.x[actor]) * (target.getX() - state.x[actor])
                            + (target.getZ() - state.z[actor]) * (target.getZ() - state.z[actor]);
                    if (dSq <= 20.25) {
                        int tx = (int) Math.floor(target.getX()), ty = (int) Math.floor(target.getY()), tz = (int) Math.floor(target.getZ());
                        int[][] scan = {{0, 0, 0}, {0, 1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};
                        for (int[] off : scan) {
                            int wx = tx + off[0], wy = ty + off[1], wz = tz + off[2];
                            if (wy < world.getMinHeight() || wy >= world.getMaxHeight() || !world.isChunkLoaded(wx >> 4, wz >> 4)) continue;
                            org.bukkit.block.Block water = world.getBlockAt(wx, wy, wz);
                            if (water.getType() != org.bukkit.Material.WATER) continue;
                            aimNpcAt(state, actor, wx + 0.5, wy + 0.5, wz + 0.5);
                            if (!canPlaceBlockAt(state, actor, world, wx, wy, wz, true)) continue;
                            if (!permanentBlocks) temporaryBlocks.schedule(state.worldIndex[actor], wx, wy, wz,
                                    (short) org.bukkit.Material.AIR.ordinal(), (short) org.bukkit.Material.COBWEB.ordinal(), (int) tick, 100);
                            water.setType(org.bukkit.Material.COBWEB, false);
                            terrain.markExternalBlockChange(water);
                            world.playSound(water.getLocation(), org.bukkit.Sound.BLOCK_COBWEB_PLACE, 0.8f, 1.0f);
                            state.hotbarSlot[actor] = (byte) cobwebSlot;
                            state.dirtyEquipmentMask[actor] |= 1;
                            state.flags[actor] |= CrowdState.ANIMATE_INTENT;
                            state.websUsed[actor]++;
                            lastAntiDrainTick[actor] = tick;
                            break;
                        }
                        if (lastAntiDrainTick[actor] == tick) continue;
                    }
                }
            }

            // 2. Defensive Webbing: drop a cobweb between self and a close pursuer when hurt / healing
            if ((state.health[actor] <= 9.0f || state.itemUseState[actor] == 1)
                    && (state.flags[actor] & CrowdState.GROUNDED) != 0
                    && tick - lastDefWebTick[actor] >= 60L) {
                double attackerX = Double.NaN, attackerZ = Double.NaN;
                if (playerId >= 0) {
                    for (Player player : Bukkit.getOnlinePlayers()) {
                        if (((CraftPlayer) player).getHandle().getId() == playerId
                                && terrain.worldIndexFor(player.getWorld()) == state.worldIndex[actor]) {
                            attackerX = player.getX(); attackerZ = player.getZ();
                            break;
                        }
                    }
                } else {
                    int targetSlot = state.combatTargetSlot[actor];
                    if (targetSlot >= 0 && targetSlot < activeCount && state.worldIndex[targetSlot] == state.worldIndex[actor]) {
                        attackerX = state.x[targetSlot]; attackerZ = state.z[targetSlot];
                    }
                }
                if (Double.isFinite(attackerX)) {
                    double dx = attackerX - state.x[actor], dz = attackerZ - state.z[actor];
                    double dist = Math.hypot(dx, dz);
                    if (dist >= 1.3 && dist <= 4.5) {
                        double step = Math.min(1.35, dist * 0.55);
                        int bx = (int) Math.floor(state.x[actor] + (dx / dist) * step);
                        int by = (int) Math.floor(state.y[actor]);
                        int bz = (int) Math.floor(state.z[actor] + (dz / dist) * step);
                        if (bx != (int) Math.floor(state.x[actor]) || bz != (int) Math.floor(state.z[actor])) {
                            org.bukkit.block.Block spot = world.getBlockAt(bx, by, bz);
                            aimNpcAt(state, actor, bx + 0.5, by + 0.5, bz + 0.5);
                            if (isWebReplaceable(spot) && canPlaceBlockAt(state, actor, world, bx, by, bz, true)) {
                                org.bukkit.Material original = spot.getType();
                                if (!permanentBlocks) temporaryBlocks.schedule(state.worldIndex[actor], bx, by, bz,
                                        (short) original.ordinal(), (short) org.bukkit.Material.COBWEB.ordinal(), (int) tick, 100);
                                spot.setType(org.bukkit.Material.COBWEB, false);
                                terrain.markExternalBlockChange(spot);
                                world.playSound(spot.getLocation(), org.bukkit.Sound.BLOCK_COBWEB_PLACE, 0.8f, 1.0f);
                                state.hotbarSlot[actor] = (byte) cobwebSlot;
                                state.dirtyEquipmentMask[actor] |= 1;
                                state.flags[actor] |= CrowdState.ANIMATE_INTENT;
                                state.websUsed[actor]++;
                                lastDefWebTick[actor] = tick;
                            }
                        }
                    }
                }
            }
        }
    }

    private void tickPendingWebDrain(CrowdState state, int activeCount) {
        for (int actor = 0; actor < activeCount; actor++) {
            if ((state.flags[actor] & (CrowdState.ACTIVE | CrowdState.PVP | CrowdState.DEAD))
                    != (CrowdState.ACTIVE | CrowdState.PVP) || waterMlgActive[actor]
                    || tick < webDrainCooldown[actor]) {
                pendingWebDrainTicks[actor] = 0;
                continue;
            }
            if ((state.flags[actor] & CrowdState.IN_COBWEB) == 0) {
                pendingWebDrainTicks[actor] = 0;
                continue;
            }
            int bucketSlot = findHotbarKind(state, actor, ItemKinds.BUCKET);
            if (bucketSlot < 0) {
                pendingWebDrainTicks[actor] = 0;
                continue;
            }
            org.bukkit.World world = terrain.worldAt(state.worldIndex[actor]);
            if (world == null) {
                pendingWebDrainTicks[actor] = 0;
                continue;
            }
            int timer = pendingWebDrainTicks[actor];
            if (timer == 0) {
                int bx0 = (int) Math.floor(state.x[actor] - 0.3);
                int bx1 = (int) Math.floor(state.x[actor] + 0.3);
                int by0 = (int) Math.floor(state.y[actor]);
                int by1 = (int) Math.floor(state.y[actor] + 1.8);
                int bz0 = (int) Math.floor(state.z[actor] - 0.3);
                int bz1 = (int) Math.floor(state.z[actor] + 0.3);
                int webX = Integer.MIN_VALUE, topWebY = Integer.MIN_VALUE, botWebY = Integer.MAX_VALUE, webZ = 0;
                for (int wx = bx0; wx <= bx1; wx++) {
                    for (int wz = bz0; wz <= bz1; wz++) {
                        if (!world.isChunkLoaded(wx >> 4, wz >> 4)) continue;
                        for (int wy = by0; wy <= by1; wy++) {
                            if (world.getBlockAt(wx, wy, wz).getType() == org.bukkit.Material.COBWEB) {
                                if (wy > topWebY) {
                                    topWebY = wy;
                                    webX = wx;
                                    webZ = wz;
                                }
                                if (wy < botWebY) botWebY = wy;
                            }
                        }
                    }
                }
                if (webX == Integer.MIN_VALUE) continue;
                int placeX = Integer.MIN_VALUE, placeY = 0, placeZ = 0;
                double eyeX = state.x[actor], eyeY = state.y[actor] + 1.62, eyeZ = state.z[actor];
                // UHC web drain: prefer placing water right above the cobweb stack when adjacent support exists
                int aboveY = topWebY + 1;
                if (aboveY < world.getMaxHeight()) {
                    org.bukkit.block.Block above = world.getBlockAt(webX, aboveY, webZ);
                    if (isWaterReplaceable(above) && hasAdjacentSupport(world, webX, aboveY, webZ)
                            && hasVanillaReachAndLos(eyeX, eyeY, eyeZ, world, webX, aboveY, webZ, VANILLA_PLACE_REACH)) {
                        placeX = webX; placeY = aboveY; placeZ = webZ;
                    }
                }
                // Prefer adjacent air touching the cobweb stack so real flowing water washes the webs away.
                if (placeX == Integer.MIN_VALUE) {
                    int[][] offsets = {{1, 1, 0}, {-1, 1, 0}, {0, 1, 1}, {0, 1, -1},
                            {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};
                    int[] yLevels = botWebY < topWebY ? new int[] {topWebY, botWebY} : new int[] {botWebY};
                    for (int baseY : yLevels) {
                        for (int[] off : offsets) {
                            int nx = webX + off[0], ny = baseY + off[1], nz = webZ + off[2];
                            if (ny < world.getMinHeight() || ny >= world.getMaxHeight()) continue;
                            org.bukkit.block.Block cand = world.getBlockAt(nx, ny, nz);
                            if (cand.getType().isAir() && hasAdjacentSupport(world, nx, ny, nz)
                                    && hasVanillaReachAndLos(eyeX, eyeY, eyeZ, world, nx, ny, nz, VANILLA_PLACE_REACH)) {
                                placeX = nx; placeY = ny; placeZ = nz;
                                break;
                            }
                        }
                        if (placeX != Integer.MIN_VALUE) break;
                    }
                }
                if (placeX == Integer.MIN_VALUE) {
                    int[] yTry = botWebY < topWebY ? new int[] {topWebY, botWebY} : new int[] {botWebY};
                    for (int wy : yTry) {
                        org.bukkit.block.Block atWeb = world.getBlockAt(webX, wy, webZ);
                        if (isWaterReplaceable(atWeb) && hasAdjacentSupport(world, webX, wy, webZ)
                                && hasVanillaReachAndLos(eyeX, eyeY, eyeZ, world, webX, wy, webZ, VANILLA_PLACE_REACH)) {
                            placeX = webX; placeY = wy; placeZ = webZ;
                            break;
                        }
                    }
                }
                if (placeX == Integer.MIN_VALUE) continue;
                pendingWebDrainX[actor] = placeX;
                pendingWebDrainY[actor] = placeY;
                pendingWebDrainZ[actor] = placeZ;
                pendingWebDrainTicks[actor] = 2;
                aimNpcAt(state, actor, placeX + 0.5, placeY + 0.5, placeZ + 0.5);
                if ((state.hotbarSlot[actor] & 0xff) != bucketSlot) {
                    state.hotbarSlot[actor] = (byte) bucketSlot;
                    state.dirtyEquipmentMask[actor] |= 1;
                }
                continue;
            }
            int px = pendingWebDrainX[actor], py = pendingWebDrainY[actor], pz = pendingWebDrainZ[actor];
            aimNpcAt(state, actor, px + 0.5, py + 0.5, pz + 0.5);
            if ((state.hotbarSlot[actor] & 0xff) != bucketSlot) {
                state.hotbarSlot[actor] = (byte) bucketSlot;
                state.dirtyEquipmentMask[actor] |= 1;
            }
            if (timer > 1) {
                pendingWebDrainTicks[actor] = (byte) (timer - 1);
                continue;
            }
            pendingWebDrainTicks[actor] = 0;
            if (!world.isChunkLoaded(px >> 4, pz >> 4) || py < world.getMinHeight() || py >= world.getMaxHeight()) continue;
            org.bukkit.block.Block target = world.getBlockAt(px, py, pz);
            if (!isWaterReplaceable(target)) continue;
            if (!canPlaceBlockAt(state, actor, world, px, py, pz, true)) continue;
            if (!temporaryWater.trackSource(state.worldIndex[actor], actor, px, py, pz,
                    (short) org.bukkit.Material.AIR.ordinal())) continue;
            if (target.getType() == org.bukkit.Material.COBWEB) {
                target.breakNaturally();
            }
            target.setType(org.bukkit.Material.WATER, UtilityPlacementRules.APPLY_FLUID_PHYSICS);
            terrain.markExternalBlockChange(target);
            world.playSound(target.getLocation(), org.bukkit.Sound.ITEM_BUCKET_EMPTY, 0.8f, 1.0f);
            waterMlgActive[actor] = true;
            waterMlgIsWebDrain[actor] = true;
            waterMlgScoopTick[actor] = tick + 9L;
            waterMlgPlacedTick[actor] = tick;
            waterMlgPlaceX[actor] = px;
            waterMlgPlacementY[actor] = py;
            waterMlgPlaceZ[actor] = pz;
            waterMlgSourceSlot[actor] = (byte) bucketSlot;
            waterMlgEmptySlot[actor] = (byte) bucketSlot;
            state.weaponKindByHotbar[actor * CrowdState.HOTBAR_SIZE + bucketSlot] = ItemKinds.EMPTY_BUCKET;
            state.hotbarSlot[actor] = (byte) bucketSlot;
            state.dirtyEquipmentMask[actor] |= 1;
            state.flags[actor] |= CrowdState.ANIMATE_INTENT;
        }
    }

    private void webPlayer(CrowdState state, int actor) {
        int webCap = websPerLife <= 0 ? 0 : Math.max(websPerLife, state.websCarried[actor]);
        if (state.websUsed[actor] >= Math.min(webCap, state.websCarried[actor])
                || (state.flags[actor] & (CrowdState.ACTIVE | CrowdState.PVP | CrowdState.DEAD))
                != (CrowdState.ACTIVE | CrowdState.PVP)) return;
        int id = state.combatTargetPlayerId[actor];
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (((CraftPlayer) player).getHandle().getId() != id
                    || terrain.worldIndexFor(player.getWorld()) != state.worldIndex[actor]) continue;
            double dx = player.getX() - state.x[actor], dz = player.getZ() - state.z[actor];
            if (!UtilityPlacementRules.shouldWebPlayer(dx * dx + dz * dz, state.websUsed[actor], webCap, tick,
                    lastWebbed.getOrDefault(id, -1_000L))) return;
            org.bukkit.block.Block block = player.getLocation().getBlock();
            if (!block.getType().isAir()) return;
            if (!canPlaceBlockAt(state, actor, player.getWorld(), block.getX(), block.getY(), block.getZ(), true)) return;
            if (!permanentBlocks) temporaryBlocks.schedule(state.worldIndex[actor], block.getX(), block.getY(), block.getZ(),
                    (short) block.getType().ordinal(), (short) org.bukkit.Material.COBWEB.ordinal(), (int) tick, 100);
            block.setType(org.bukkit.Material.COBWEB, false);
            terrain.markExternalBlockChange(block);
            state.websUsed[actor]++;
            lastWebbed.put(id, tick);
            state.flags[actor] |= CrowdState.ANIMATE_INTENT;
            return;
        }
    }

    private void placeWaterMlg(CrowdState state, int activeCount) {
        for (int actor = 0; actor < activeCount; actor++) {
            if ((state.flags[actor] & (CrowdState.ACTIVE | CrowdState.PVP | CrowdState.DEAD))
                    != (CrowdState.ACTIVE | CrowdState.PVP) || state.vy[actor] >= -0.35f
                    || waterMlgActive[actor]) continue;
            int bucketSlot = -1;
            for (int hotbar = 0; hotbar < CrowdState.HOTBAR_SIZE; hotbar++)
                if (state.weaponKindByHotbar[actor * CrowdState.HOTBAR_SIZE + hotbar] == ItemKinds.BUCKET) {
                    bucketSlot = hotbar; break;
                }
            if (bucketSlot < 0) continue;
            org.bukkit.World world = terrain.worldAt(state.worldIndex[actor]);
            if (world == null) continue;
            int blockX = (int) Math.floor(state.x[actor]);
            int blockZ = (int) Math.floor(state.z[actor]);
            if (!world.isChunkLoaded(blockX >> 4, blockZ >> 4)) continue;
            CollisionWorldCache collision = terrain.cacheAt(state.worldIndex[actor]);
            if (collision == null) continue;
            int solidY = collision.surfaceHeightAt(blockX, blockZ);
            if (solidY == Integer.MIN_VALUE || !collision.isSolid(blockX, solidY, blockZ)) continue;
            int blockY = UtilityPlacementRules.waterPlacementY(solidY);
            double distanceAboveGround = state.y[actor] - blockY;
            if (!UtilityPlacementRules.fallWouldHurt(state.fallDistance[actor], distanceAboveGround)) continue;
            if (!canPlaceBlockAt(state, actor, world, blockX, blockY, blockZ, true)) continue;
            org.bukkit.block.Block block = world.getBlockAt(blockX, blockY, blockZ);
            boolean air = block.getType().isAir();
            if (!UtilityPlacementRules.shouldPlaceWater(true, state.vy[actor], true, air, true,
                    distanceAboveGround)) continue;
            if (!temporaryWater.trackSource(state.worldIndex[actor], actor, blockX, blockY, blockZ,
                    (short) org.bukkit.Material.AIR.ordinal())) continue;
            block.setType(org.bukkit.Material.WATER, UtilityPlacementRules.APPLY_FLUID_PHYSICS);
            terrain.markExternalBlockChange(block);
            waterMlgActive[actor] = true;
            waterMlgIsWebDrain[actor] = false;
            waterMlgScoopTick[actor] = -1L;
            waterMlgPlacedTick[actor] = tick;
            waterMlgPlaceX[actor] = blockX;
            waterMlgPlacementY[actor] = blockY;
            waterMlgPlaceZ[actor] = blockZ;
            waterMlgSourceSlot[actor] = (byte) bucketSlot;
            waterMlgEmptySlot[actor] = (byte) bucketSlot;
            state.weaponKindByHotbar[actor * CrowdState.HOTBAR_SIZE + bucketSlot] = ItemKinds.EMPTY_BUCKET;
            state.hotbarSlot[actor] = (byte) bucketSlot;
            state.dirtyEquipmentMask[actor] |= 1;
            state.flags[actor] |= CrowdState.ANIMATE_INTENT;
        }
    }

    private void processWaterMlg(CrowdState state) {
        for (int actor = 0; actor < spawner.activeCount(); actor++) {
            if (!waterMlgActive[actor]) continue;
            boolean actorUnavailable = (state.flags[actor] & CrowdState.ACTIVE) == 0
                    || (state.flags[actor] & CrowdState.DEAD) != 0;
            if (waterMlgIsWebDrain[actor]) {
                if (actorUnavailable) waterMlgScoopTick[actor] = tick;
            } else {
                boolean landed = (state.flags[actor] & CrowdState.GROUNDED) != 0
                        || (state.vy[actor] <= 0.0f && state.y[actor] <= waterMlgPlacementY[actor] + 0.2);
                if (waterMlgScoopTick[actor] < 0L && landed) waterMlgScoopTick[actor] = tick + 12L;
                if (waterMlgScoopTick[actor] < 0L && (actorUnavailable || tick - waterMlgPlacedTick[actor] >= 60L))
                    waterMlgScoopTick[actor] = tick;
            }
            if (waterMlgScoopTick[actor] < 0L || tick < waterMlgScoopTick[actor]) continue;
            if (waterMlgIsWebDrain[actor] && !actorUnavailable) {
                aimNpcAt(state, actor, waterMlgPlaceX[actor] + 0.5, waterMlgPlacementY[actor] + 0.5, waterMlgPlaceZ[actor] + 0.5);
                state.flags[actor] |= CrowdState.ANIMATE_INTENT;
            }
            while (temporaryWater.pollActorCell(actor, temporaryWaterCell)) {
                org.bukkit.World world = terrain.worldAt(temporaryWaterCell.worldIndex);
                if (world == null) continue;
                org.bukkit.block.Block block = world.getBlockAt(temporaryWaterCell.x,
                        temporaryWaterCell.y, temporaryWaterCell.z);
                if (block.getType() == org.bukkit.Material.WATER) {
                    org.bukkit.Material[] materials = org.bukkit.Material.values();
                    if (temporaryWaterCell.originalType >= 0
                            && temporaryWaterCell.originalType < materials.length)
                        block.setType(materials[temporaryWaterCell.originalType], UtilityPlacementRules.APPLY_FLUID_PHYSICS);
                    else block.setType(org.bukkit.Material.AIR, UtilityPlacementRules.APPLY_FLUID_PHYSICS);
                    terrain.markExternalBlockChange(block);
                    if (waterMlgIsWebDrain[actor]) {
                        world.playSound(block.getLocation(), org.bukkit.Sound.ITEM_BUCKET_FILL, 0.8f, 1.0f);
                    }
                }
            }
            int emptyBucketSlot = waterMlgEmptySlot[actor];
            if (emptyBucketSlot >= 0) {
                state.weaponKindByHotbar[actor * CrowdState.HOTBAR_SIZE + emptyBucketSlot] = ItemKinds.BUCKET;
                state.hotbarSlot[actor] = waterMlgIsWebDrain[actor]
                        ? (byte) dev.smp.crowdsim.ai.FighterBrain.meleeSlot(state, actor)
                        : waterMlgSourceSlot[actor];
                state.dirtyEquipmentMask[actor] |= 1;
            }
            if (waterMlgIsWebDrain[actor]) webDrainCooldown[actor] = tick + 25L;
            waterMlgActive[actor] = false;
            waterMlgIsWebDrain[actor] = false;
            waterMlgScoopTick[actor] = -1L;
            waterMlgEmptySlot[actor] = -1;
        }
    }

    private void drainHits() {

        NativeHitDeduplicator recycled = earlierFallbackHits;
        earlierFallbackHits = fallbackHits;
        fallbackHits = recycled;
        fallbackHits.clear();
        while (hits.poll(hit)) {
            if (hit.diagnosticOnly) {
                debugHit(hit.playerId, hit.targetEntityId, hit.npcSlot, hitReason(hit.reason));
                continue;
            }
            if (nativeHits.contains(hit.playerId, hit.targetEntityId)) continue;
            Player attacker = null;
            for (Player player : Bukkit.getOnlinePlayers()) if (((CraftPlayer) player).getHandle().getId() == hit.playerId) { attacker = player; break; }
            if (attacker == null) debugHit(hit.playerId, hit.targetEntityId, hit.npcSlot,
                    "rejected: attacker unavailable");
            else if (applyPlayerAttack(attacker, hit.targetEntityId, hit.npcSlot))
                fallbackHits.record(hit.playerId, hit.targetEntityId);
        }
    }

    private boolean applyPlayerAttack(Player attacker, int entityId, int slot) {
        CrowdState state = arena.current();
        int exactSlot = NativeNpcHitRouter.activeSlot(true, state, entityId, capacity);
        if (exactSlot < 0 || exactSlot != slot) {
            debugHit(((CraftPlayer) attacker).getHandle().getId(), entityId, slot,
                    "rejected: stale entity ID or inactive slot");
            return false;
        }

        if (!attacker.isOnline() || attacker.isDead() || attacker.getGameMode() == org.bukkit.GameMode.SPECTATOR
                || terrain.worldIndexFor(attacker.getWorld()) != state.worldIndex[slot]) {
            debugHit(((CraftPlayer) attacker).getHandle().getId(), entityId, slot,
                    "rejected: attacker unavailable, ineligible, or in another world");
            return false;
        }
        int viewer = viewerIndex(attacker, false);
        if (viewer < 0 || viewerStates[viewer] == null || !viewerStates[viewer].isVisibleEntityId(entityId)) {
            debugHit(((CraftPlayer) attacker).getHandle().getId(), entityId, slot,
                    "rejected: NPC is not visible to attacker");
            return false;
        }
        ServerPlayer handle = ((CraftPlayer) attacker).getHandle();
        if (!melee.inReach(attacker, state, slot)) {
            debugHit(handle.getId(), entityId, slot, "rejected: beyond hitbox reach");
            return false;
        }
        int outcome = melee.attack(attacker, state, slot);
        if (outcome > NpcDamage.REJECTED) state.provoke(slot, handle.getId());
        flush(slot);
        debugHit(handle.getId(), entityId, slot, "Hit NPC #" + entityId + " | outcome=" + outcome + " | hp="
                + String.format(java.util.Locale.ROOT, "%.1f", state.health[slot]) + " | " + melee.lastSwing()
                + " | velocity=" + String.format(java.util.Locale.ROOT, "%.3f", Math.hypot(
                        state.knockbackVelocityX[slot], state.knockbackVelocityZ[slot])));

        return true;
    }

    private void debugHit(int playerId, int entityId, int slot, String result) {
        if (!hitDebug.enabled) return;
        Player attacker = null;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (((CraftPlayer) player).getHandle().getId() == playerId) { attacker = player; break; }
        }
        String message = "NPC hit packet id=" + entityId + " slot=" + slot + " " + result;
        plugin.getLogger().info(message + " (player=" + playerId + ")");
        if (attacker != null) attacker.sendActionBar(net.kyori.adventure.text.Component.text(message));
    }

    private static String hitReason(byte reason) {
        return switch (reason) {
            case MpscHitQueue.REASON_UNKNOWN_ID -> "rejected: no arena slot matches packet ID";
            case MpscHitQueue.REASON_NOT_VISIBLE -> "rejected: slot match is not visible to viewer";
            case MpscHitQueue.REASON_QUEUE_FULL -> "rejected: main-thread hit queue is full";
            default -> "queued for main-thread validation";
        };
    }

    private void releaseExpiredNames(CrowdState state, int count) {
        for (int slot = 0; slot < count; slot++) {
            if ((state.flags[slot] & CrowdState.ACTIVE) == 0 && names.nameFor(slot) != null) names.release(slot);
        }
    }

    private int slotForEntityId(int id) {
        return NativeNpcHitRouter.activeSlot(true, arena.current(), id, capacity);
    }

    private final java.util.HashMap<UUID, long[]> resyncAt = new java.util.HashMap<>();

    private void scheduleResync(Player player) { resyncAt.put(player.getUniqueId(), new long[] {tick + 2, tick + 50}); }

    private boolean resyncDue(Player player) {
        long[] due = resyncAt.get(player.getUniqueId());
        if (due == null) return false;
        boolean now = false;
        for (int i = 0; i < due.length; i++) if (due[i] != Long.MAX_VALUE && tick >= due[i]) { due[i] = Long.MAX_VALUE; now = true; }
        if (due[0] == Long.MAX_VALUE && due[1] == Long.MAX_VALUE) resyncAt.remove(player.getUniqueId());
        return now;
    }

    private final class ViewerRefresh implements org.bukkit.event.Listener {
        @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
        public void onRespawn(org.bukkit.event.player.PlayerRespawnEvent event) { scheduleResync(event.getPlayer()); }

        @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
        public void onWorld(org.bukkit.event.player.PlayerChangedWorldEvent event) { scheduleResync(event.getPlayer()); }

        @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
        public void onTeleport(org.bukkit.event.player.PlayerTeleportEvent event) {
            Location to = event.getTo();
            if (to == null) return;
            if (event.getFrom().getWorld() != to.getWorld() || event.getFrom().distanceSquared(to) >= 40.0 * 40.0)
                scheduleResync(event.getPlayer());
        }
    }

    private void resetViewerState(int index) {
        ViewerState state = viewerStates[index];
        if (state == null) return;
        Player viewer = viewers[index];
        if (viewer != null && viewer.isOnline() && state.visibleCount > 0) {
            int[] ids = new int[state.visibleCount];
            for (int i = 0; i < state.visibleCount; i++) ids[i] = state.visibleEntityId(i);
            send(viewer, new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(ids));
        }
        state.publishEmpty();
        java.util.Arrays.fill(state.lastSentTick, Long.MIN_VALUE);
        java.util.Arrays.fill(state.lastHotbar, (byte) -1);
        java.util.Arrays.fill(state.lastItemUse, (byte) -1);
        java.util.Arrays.fill(state.lastPose, (byte) -1);
        viewerTeamReady[index] = false;
    }
    private void ensureViewerState(int index) {
        if (viewerStates[index] != null) return;
        ViewerState state = new ViewerState(capacity);
        state.setVisibleCap(visibleCap);
        state.setBandwidthMultiplier(bandwidthMultiplier);
        viewerStates[index] = state;
        viewerSchedulers[index] = new ViewerScheduler(capacity);
        sentX[index] = new double[capacity];
        sentY[index] = new double[capacity];
        sentZ[index] = new double[capacity];
        lastExactTick[index] = new long[capacity];
        java.util.Arrays.fill(lastExactTick[index], Long.MIN_VALUE);
    }
    private int viewerIndex(Player player, boolean create) { for (int i = 0; i < MAX_VIEWERS; i++) if (viewers[i] == player) return i; return -1; }
    private static UUID profileId(int slot) { return new UUID(0x43524f57444e5043L, slot + 1L); }
    private String npcName(int slot) { return names.nameFor(slot); }

    private String skinTexture(int slot, LoadoutRegistry.Kit kit) {
        if (actorProfile[slot] != null && !actorProfile[slot].skinTexture().isEmpty()) return actorProfile[slot].skinTexture();
        return isNull(slot) ? nullSkin[0] : kit.skinTexture();
    }

    private String skinSignature(int slot, LoadoutRegistry.Kit kit) {
        if (actorProfile[slot] != null && !actorProfile[slot].skinTexture().isEmpty()) return actorProfile[slot].skinSignature();
        return isNull(slot) ? nullSkin[1] : kit.skinSignature();
    }

    private SkillTier.Mix configuredMix(String path, String fallback) {
        String text = plugin.getConfig().getString(path, fallback);
        if (text == null || text.isBlank()) return null;
        try {
            return SkillTier.Mix.parse(text);
        } catch (IllegalArgumentException bad) {
            plugin.getLogger().warning(path + ": " + bad.getMessage() + ". Using the default.");
            return SkillTier.Mix.parse(fallback);
        }
    }

    public void setTiers(String text) {        if (text == null || text.isBlank()) {
            tierMix = configuredMix("skill.tiers", DEFAULT_TIERS);
            nullTierMix = configuredMix("skill.null-tiers", DEFAULT_NULL_TIERS);
        } else {
            tierMix = nullTierMix = SkillTier.Mix.parse(text);
        }
    }

    public String tierSummary() {        CrowdState state = arena.current();
        int[] counts = new int[SkillTier.values().length];
        for (int slot = 0; slot < spawner.activeCount(); slot++) {
            if ((state.flags[slot] & (CrowdState.ACTIVE | CrowdState.DEAD)) != CrowdState.ACTIVE) continue;
            SkillTier tier = SkillTier.of(state, slot);
            if (tier != null) counts[tier.ordinal()]++;
        }
        StringBuilder out = new StringBuilder();
        for (SkillTier tier : SkillTier.values())
            if (counts[tier.ordinal()] > 0) out.append(tier).append(' ').append(counts[tier.ordinal()]).append("  ");
        return out.isEmpty() ? "No rated NPCs alive." : out.toString().trim();
    }

    public boolean nullSoldiers() { return nullSoldiers; }

    public void setNullSoldiers(boolean on) {
        nullSoldiers = on;
        names.setScrambled(on);
    }

    private static String[] readNullSkin() {
        try (var in = NpcRuntime.class.getResourceAsStream("/null-skin.txt")) {
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.US_ASCII).split("\n");
        } catch (java.io.IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }
    private static int stateTeam(CrowdState state, int slot) {
        return (state.flags[slot] & CrowdState.NEUTRAL) != 0 ? NpcTeamPackets.NEUTRAL_TEAM
                : NpcTeamPackets.teamIndex(state.team[slot]);
    }
    private static byte angle(float degrees) { return (byte) Math.floor(degrees * 256.0 / 360.0); }
    private static void send(Player player, Packet<?> packet) { ((CraftPlayer) player).getHandle().connection.send(packet); }

    private final class PlayerDeathNames implements org.bukkit.event.Listener {
        @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.HIGH)
        public void onDeath(org.bukkit.event.entity.PlayerDeathEvent event) {
            if (attackingSlot < 0 || event.deathMessage() == null) return;
            if (!deathMessages) {

                event.deathMessage(null);
                return;
            }
            String killer = npcName(attackingSlot);
            event.deathMessage(DeathMessages.of(DamageKind.PLAYER_ATTACK, event.getEntity().displayName(),
                    Component.text(killer == null ? "NPC" : killer), null, null, 0.0));
        }
    }
}
