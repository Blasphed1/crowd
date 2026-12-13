package dev.smp.crowdsim.net;

import dev.smp.crowdsim.state.CrowdState;
import dev.smp.crowdsim.combat.LivingHazards;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPromise;
import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import net.minecraft.network.Connection;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

public final class NettyHitBridge {
    private static final Field CONNECTION = findField(net.minecraft.server.network.ServerCommonPacketListenerImpl.class, "connection");
    private static final Field CHANNEL = findField(Connection.class, "channel");
    private final MpscHitQueue queue;
    private final IntUnaryOperator slotLookup;
    private final HitDebugState debug;
    private final Map<Player, Hook> hooks = new IdentityHashMap<>();

    private final java.util.function.IntConsumer stab;

    public NettyHitBridge(MpscHitQueue queue, IntUnaryOperator slotLookup, HitDebugState debug,
                          java.util.function.IntConsumer stab) {
        this.stab = stab;
        this.queue = queue; this.slotLookup = slotLookup; this.debug = debug;
    }

    public void attach(Player player, ViewerState viewer, CrowdState ids) {
        Hook existing = hooks.get(player);
        if (existing != null) { existing.viewer = viewer; return; }
        try {
            Object handle = ((CraftPlayer) player).getHandle().connection;
            Connection connection = (Connection) CONNECTION.get(handle);
            Channel channel = (Channel) CHANNEL.get(connection);
            Hook hook = new Hook(() -> ((CraftPlayer) player).getHandle().getId(), viewer,
                    ((CraftPlayer) player).getHandle().connection);
            hooks.put(player, hook);
            Runnable insert = () -> {
                if (!installAfterDecoder(channel.pipeline(), "crowd_virtual_hits", hook)) {
                    java.util.logging.Logger.getLogger("PurpurCrowdSim").warning(
                            "Could not install hit interceptor: expected decoder and packet_handler pipeline entries");
                }
            };
            if (channel.eventLoop().inEventLoop()) insert.run(); else channel.eventLoop().execute(insert);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not link 26.2 player Netty channel", exception);
        }
    }

    public static boolean installAfterDecoder(ChannelPipeline pipeline, String name, ChannelHandler handler) {        if (pipeline.get(name) != null) return true;
        if (pipeline.get("decoder") == null || pipeline.get("packet_handler") == null) return false;
        pipeline.addAfter("decoder", name, handler);
        return true;
    }

    public void detach(Player player) {
        Hook hook = hooks.remove(player);
        if (hook == null) return;
        try {
            Object handle = ((CraftPlayer) player).getHandle().connection;
            Connection connection = (Connection) CONNECTION.get(handle);
            Channel channel = (Channel) CHANNEL.get(connection);
            Runnable remove = () -> { if (channel.pipeline().get("crowd_virtual_hits") == hook) channel.pipeline().remove(hook); };
            if (channel.eventLoop().inEventLoop()) remove.run(); else channel.eventLoop().execute(remove);
        } catch (ReflectiveOperationException ignored) { }
    }

    private final class Hook extends ChannelDuplexHandler {
        private final java.util.function.IntSupplier playerId;
        private volatile ViewerState viewer;
        private final VirtualHitAttackHandler attackHandler;
        private final net.minecraft.network.protocol.game.ServerGamePacketListener listener;
        private Hook(java.util.function.IntSupplier playerId, ViewerState viewer,
                     net.minecraft.network.protocol.game.ServerGamePacketListener listener) {
            this.listener = listener;
            this.playerId = playerId;
            this.viewer = viewer;
            attackHandler = new VirtualHitAttackHandler(playerId, viewer, queue, slotLookup, debug);
        }
        @Override public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
            if (message instanceof net.minecraft.network.protocol.game.ServerboundAttackPacket packet) {
                attackHandler.prepare(packet.entityId());
                attackHandler.onAttack();
                if (attackHandler.consumed()) return;
            }
            if (message instanceof net.minecraft.network.protocol.game.ServerboundPlayerActionPacket action
                    && action.getAction() == net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.STAB
                    && listener != null) {

                LivingHazards.schedule(listener, LivingHazards.ahead(action, () -> stab.accept(playerId.getAsInt())));
            }
            context.fireChannelRead(message);
        }
    }

    private static Field findField(Class<?> type, String name) {
        try { Field field = type.getDeclaredField(name); field.setAccessible(true); return field; }
        catch (ReflectiveOperationException exception) { throw new ExceptionInInitializerError(exception); }
    }
}
