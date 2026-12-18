package dev.createcinematic.client;

import dev.createcinematic.ArmPose;
import javax.annotation.Nullable;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Poses another player's arms from the {@link ArmPose} the server passed on, while they work a station. */
public final class RemoteArms {
    /** Poses come every 0.1 s; one this old means the scene ended. */
    private static final long FRESH_NANOS = 600_000_000L;
    /** How fast the drawn arms ease towards the latest pose (per second), so 10 updates a second look smooth. */
    private static final double FOLLOW = 14;
    /** Shoulder pivot above the feet, standing and crouching (vanilla's arm pivots, crouch offset included). */
    private static final double SHOULDER = 1.375, SHOULDER_CROUCHED = 1.05, SHOULDER_SIDE = 0.3125;

    private RemoteArms() {}

    @Nullable
    private static ArmPose.Heard heard(LivingEntity entity) {
        ArmPose.Heard h = ArmPose.HEARD.get(entity.getId());
        if (h != null && System.nanoTime() - h.at > FRESH_NANOS) {
            ArmPose.HEARD.remove(entity.getId());
            return null;
        }
        return h;
    }

    /** After vanilla and the host have posed the model: both arms reach for the hand targets. */
    public static void pose(LivingEntity entity, PlayerModel<?> model) {
        ArmPose.Heard h = heard(entity);
        if (h == null) {
            return;
        }
        long now = System.nanoTime();
        double k = h.shownRight == null ? 1 : 1 - Math.exp(-FOLLOW * Math.min(0.1, (now - h.shownAt) / 1e9));
        h.shownAt = now;
        h.shownRight = h.shownRight == null ? h.right : h.shownRight.lerp(h.right, k);
        h.shownLeft = h.shownLeft == null ? h.left : h.shownLeft.lerp(h.left, k);
        double y = entity.getY() + (entity.isCrouching() ? SHOULDER_CROUCHED : SHOULDER);
        aim(model.rightArm, entity, y, 1, h.shownRight);
        aim(model.leftArm, entity, y, -1, h.shownLeft);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
    }

    /** The item on that player's cursor, or empty. */
    public static ItemStack carried(LivingEntity entity) {
        ArmPose.Heard h = heard(entity);
        return h == null ? ItemStack.EMPTY : h.item;
    }

    /** Points the arm from its shoulder at {@code target}, the way vanilla aims a bow (yaw and pitch off the body). */
    private static void aim(ModelPart arm, LivingEntity entity, double shoulderY, int side, Vec3 target) {
        float bodyYaw = entity.yBodyRot;
        double yaw = Math.toRadians(bodyYaw);
        // the body's right is (-cos yaw, 0, -sin yaw) in Minecraft's yaw convention
        Vec3 shoulder = new Vec3(entity.getX() - Math.cos(yaw) * SHOULDER_SIDE * side, shoulderY,
                entity.getZ() - Math.sin(yaw) * SHOULDER_SIDE * side);
        Vec3 d = target.subtract(shoulder);
        double targetYaw = Math.toDegrees(Math.atan2(-d.x, d.z));
        double pitch = Math.atan2(-d.y, Math.hypot(d.x, d.z));
        arm.yRot = (float) Math.toRadians(Mth.wrapDegrees(targetYaw - bodyYaw));
        arm.xRot = (float) (-Math.PI / 2 + pitch);
        arm.zRot = 0;
    }
}
