package dev.createcinematic.mixin;

import dev.createcinematic.client.RemoteArms;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Other players' arms while they work a station. The end of PlayerModel#setupAnim comes after HumanoidModel's (and the
 * host's pose there), whatever the mixin order; RemoteArms copies the sleeves again itself.
 */
@Mixin(PlayerModel.class)
abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void createcinematic$remoteArms(LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks,
            float netHeadYaw, float headPitch, CallbackInfo ci) {
        RemoteArms.pose(entity, (PlayerModel<?>) (Object) this);
    }
}
