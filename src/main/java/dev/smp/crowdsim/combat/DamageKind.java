package dev.smp.crowdsim.combat;

public enum DamageKind {
    PLAYER_ATTACK("player", 0, Scaling.NON_PLAYER),
    MACE_SMASH("mace_smash", 0, Scaling.NON_PLAYER),
    ARROW("arrow", Flag.PROJECTILE, Scaling.NON_PLAYER),
    FIREBALL("fireball", Flag.PROJECTILE | Flag.FIRE, Scaling.NON_PLAYER),
    TRIDENT("trident", Flag.PROJECTILE, Scaling.NON_PLAYER),
    FIREWORKS("fireworks", Flag.EXPLOSION, Scaling.NON_PLAYER),
    EXPLOSION("explosion", Flag.EXPLOSION, Scaling.ALWAYS),
    BAD_RESPAWN_POINT("badRespawnPoint", Flag.EXPLOSION, Scaling.ALWAYS),
    WIND_CHARGE("mob", Flag.PROJECTILE, Scaling.NON_PLAYER),
    MAGIC("magic", Flag.BYPASS_ARMOR, Scaling.NON_PLAYER),
    INDIRECT_MAGIC("indirectMagic", Flag.BYPASS_ARMOR, Scaling.NON_PLAYER),
    WITHER("wither", Flag.BYPASS_ARMOR, Scaling.NON_PLAYER),
    IN_FIRE("inFire", Flag.FIRE | Flag.BYPASS_SHIELD, Scaling.NON_PLAYER),
    CAMPFIRE("inFire", Flag.FIRE | Flag.BYPASS_SHIELD, Scaling.NON_PLAYER),
    ON_FIRE("onFire", Flag.FIRE | Flag.BYPASS_ARMOR, Scaling.NON_PLAYER),
    LAVA("lava", Flag.FIRE | Flag.BYPASS_SHIELD, Scaling.NON_PLAYER),
    HOT_FLOOR("hotFloor", Flag.FIRE | Flag.BYPASS_SHIELD, Scaling.NON_PLAYER),
    DROWN("drown", Flag.BYPASS_ARMOR, Scaling.NON_PLAYER),
    IN_WALL("inWall", Flag.BYPASS_ARMOR, Scaling.NON_PLAYER),
    CACTUS("cactus", Flag.BYPASS_SHIELD, Scaling.NON_PLAYER),
    SWEET_BERRY_BUSH("sweetBerryBush", Flag.BYPASS_SHIELD, Scaling.NON_PLAYER),
    FREEZE("freeze", Flag.BYPASS_ARMOR, Scaling.NON_PLAYER),
    FALL("fall", Flag.BYPASS_ARMOR | Flag.FALL, Scaling.NON_PLAYER),
    FLY_INTO_WALL("flyIntoWall", Flag.BYPASS_ARMOR, Scaling.NON_PLAYER),
    LIGHTNING("lightningBolt", Flag.BYPASS_SHIELD, Scaling.NON_PLAYER),
    OUT_OF_WORLD("outOfWorld", Flag.BYPASS_ARMOR | Flag.BYPASS_INVULNERABILITY | Flag.BYPASS_RESISTANCE,
            Scaling.NON_PLAYER),
    SPEAR("spear", 0, Scaling.NON_PLAYER),
    MOB_ATTACK("mob", 0, Scaling.NON_PLAYER),
    MOB_PROJECTILE("mob", Flag.PROJECTILE, Scaling.NON_PLAYER),
    THORNS("thorns", 0, Scaling.NON_PLAYER),
    WITHER_SKULL("witherSkull", Flag.PROJECTILE, Scaling.NON_PLAYER),
    SONIC_BOOM("sonic_boom", Flag.BYPASS_ARMOR | Flag.BYPASS_ENCHANTMENTS, Scaling.ALWAYS),
    STALAGMITE("stalagmite", Flag.BYPASS_ARMOR | Flag.FALL, Scaling.NON_PLAYER),
    FALLING_ANVIL("anvil", Flag.BYPASS_SHIELD | Flag.HELMET, Scaling.NON_PLAYER),
    FALLING_STALACTITE("fallingStalactite", Flag.BYPASS_SHIELD | Flag.HELMET, Scaling.NON_PLAYER),
    FALLING_BLOCK("fallingBlock", Flag.HELMET, Scaling.NON_PLAYER),
    CRAMMING("cramming", Flag.BYPASS_ARMOR, Scaling.NON_PLAYER),
    OUTSIDE_BORDER("outsideBorder", Flag.BYPASS_ARMOR, Scaling.NON_PLAYER),
    KILL("genericKill", Flag.BYPASS_ARMOR | Flag.BYPASS_INVULNERABILITY | Flag.BYPASS_RESISTANCE, Scaling.NON_PLAYER);

    public enum Scaling { NON_PLAYER, ALWAYS }

    private static final class Flag {
        public static final int BYPASS_ARMOR = 1, BYPASS_SHIELD = 2, FIRE = 4, EXPLOSION = 8,                PROJECTILE = 16, FALL = 32, BYPASS_INVULNERABILITY = 64, BYPASS_RESISTANCE = 128,
                BYPASS_ENCHANTMENTS = 256, HELMET = 512;
    }

    private static final DamageKind[] VALUES = values();
    private final String messageId;
    private final int flags;
    private final Scaling scaling;

    DamageKind(String messageId, int flags, Scaling scaling) {        this.messageId = messageId;
        this.flags = flags;
        this.scaling = scaling;
    }

    public static DamageKind byOrdinal(int ordinal) { return VALUES[ordinal]; }
    public String messageId() { return messageId; }
    public Scaling scaling() { return scaling; }
    public boolean bypassesArmor() { return (flags & Flag.BYPASS_ARMOR) != 0; }

    public boolean bypassesShield() { return (flags & (Flag.BYPASS_SHIELD | Flag.BYPASS_ARMOR)) != 0; }
    public boolean fire() { return (flags & Flag.FIRE) != 0; }
    public boolean explosion() { return (flags & Flag.EXPLOSION) != 0; }
    public boolean projectile() { return (flags & Flag.PROJECTILE) != 0; }
    public boolean fall() { return (flags & Flag.FALL) != 0; }
    public boolean bypassesResistance() { return (flags & Flag.BYPASS_RESISTANCE) != 0; }
    public boolean bypassesEnchantments() { return (flags & Flag.BYPASS_ENCHANTMENTS) != 0; }
    public boolean damagesHelmet() { return (flags & Flag.HELMET) != 0; }
    public boolean bypassesInvulnerability() { return (flags & Flag.BYPASS_INVULNERABILITY) != 0; }
}
