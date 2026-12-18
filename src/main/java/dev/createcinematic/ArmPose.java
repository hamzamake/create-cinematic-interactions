package dev.createcinematic;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

/**
 * Where a player's hands are while they work a station, so the players around them see the arms move. Scenes are
 * client-only: the scene sends its two hand targets every other tick, the server checks the player really is working
 * that block and passes them on to the players tracking them, with the item on the player's cursor.
 * {@code client.RemoteArms} poses the arms from what arrives. Both go on {@link CreateCinematic#CHANNEL}.
 */
public final class ArmPose {
    private static final double MAX_REACH_SQR = 8 * 8;
    /** A hand target further than this from the block centre is not work on the block. */
    private static final double MAX_OFFSET_SQR = 2 * 2;

    /** Client to server: the working (right) hand and the other hand, as offsets from the block centre. */
    public record Up(BlockPos pos, Vec3 right, Vec3 left) {
        static void encode(Up msg, FriendlyByteBuf buf) {
            buf.writeBlockPos(msg.pos);
            writeVec(buf, msg.right);
            writeVec(buf, msg.left);
        }

        static Up decode(FriendlyByteBuf buf) {
            return new Up(buf.readBlockPos(), readVec(buf), readVec(buf));
        }

        static void handle(Up msg, Supplier<NetworkEvent.Context> context) {
            context.get().enqueueWork(() -> {
                ServerPlayer player = context.get().getSender();
                if (player != null) {
                    relay(player, msg);
                }
            });
            context.get().setPacketHandled(true);
        }
    }

    /** Server to the players tracking {@code entity}: the same, plus the item on that player's cursor (a registry id). */
    public record Down(int entity, BlockPos pos, Vec3 right, Vec3 left, int item) {
        static void encode(Down msg, FriendlyByteBuf buf) {
            buf.writeVarInt(msg.entity);
            buf.writeBlockPos(msg.pos);
            writeVec(buf, msg.right);
            writeVec(buf, msg.left);
            buf.writeVarInt(msg.item);
        }

        static Down decode(FriendlyByteBuf buf) {
            return new Down(buf.readVarInt(), buf.readBlockPos(), readVec(buf), readVec(buf), buf.readVarInt());
        }

        static void handle(Down msg, Supplier<NetworkEvent.Context> context) {
            context.get().enqueueWork(() -> receive(msg));
            context.get().setPacketHandled(true);
        }
    }

    /** The last pose heard for a player (world points), and how far the drawn arms have eased towards it. Client only. */
    public static final class Heard {
        public Vec3 right = Vec3.ZERO, left = Vec3.ZERO;
        public ItemStack item = ItemStack.EMPTY;
        public long at;
        public Vec3 shownRight, shownLeft;
        public long shownAt;
    }

    /** By entity id; touched only on the client's main thread. */
    public static final Map<Integer, Heard> HEARD = new HashMap<>();
    /** The tick each player's last pose was passed on, so a client can't flood the players around it. */
    private static final Map<ServerPlayer, Integer> LAST = new WeakHashMap<>();

    private ArmPose() {}

    /** Client: the scene's hand targets, in world coordinates. */
    public static void send(BlockPos pos, Vec3 right, Vec3 left) {
        Vec3 c = Vec3.atCenterOf(pos);
        CreateCinematic.CHANNEL.sendToServer(new Up(pos, right.subtract(c), left.subtract(c)));
    }

    /** Server: passed on only while the player has this block's menu open, near it, with both hands on it. */
    static void relay(ServerPlayer player, Up up) {
        Level level = player.level();
        if (player.isSpectator() || player.tickCount == LAST.getOrDefault(player, -1) || !level.isLoaded(up.pos())
                || player.distanceToSqr(Vec3.atCenterOf(up.pos())) > MAX_REACH_SQR || !onBlock(up.right()) || !onBlock(up.left())) {
            return;
        }
        Stations.Entry entry = Stations.forState(level.getBlockState(up.pos()));
        if (entry == null || !entry.kind().menu.isInstance(player.containerMenu)) {
            return;
        }
        LAST.put(player, player.tickCount);
        int item = BuiltInRegistries.ITEM.getId(player.containerMenu.getCarried().getItem());
        CreateCinematic.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> player),
                new Down(player.getId(), up.pos(), up.right(), up.left(), item));
    }

    /** Client. */
    static void receive(Down down) {
        Heard h = HEARD.computeIfAbsent(down.entity(), id -> new Heard());
        Vec3 c = Vec3.atCenterOf(down.pos());
        h.right = c.add(down.right());
        h.left = c.add(down.left());
        Item item = BuiltInRegistries.ITEM.byId(down.item());
        if (h.item.getItem() != item) {
            h.item = new ItemStack(item);
        }
        h.at = System.nanoTime();
    }

    private static boolean onBlock(Vec3 offset) {
        return offset.lengthSqr() <= MAX_OFFSET_SQR; // false for NaN too
    }

    private static Vec3 readVec(FriendlyByteBuf buf) {
        return new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    private static void writeVec(FriendlyByteBuf buf, Vec3 v) {
        buf.writeFloat((float) v.x);
        buf.writeFloat((float) v.y);
        buf.writeFloat((float) v.z);
    }
}
