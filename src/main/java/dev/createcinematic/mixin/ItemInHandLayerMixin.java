package dev.createcinematic.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.createcinematic.client.RemoteArms;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Another player working a station holds the item on their cursor in the working (right) hand. Only then is vanilla's
 * layer replaced, by the same two calls with that item; vanilla skips the layer when both hands are empty, so a
 * change further in would not show the item.
 */
@Mixin(ItemInHandLayer.class)
abstract class ItemInHandLayerMixin {
    @Shadow
    protected abstract void renderArmWithItem(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm,
            PoseStack poseStack, MultiBufferSource buffers, int light);

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void createcinematic$carried(PoseStack poseStack, MultiBufferSource buffers, int light, LivingEntity entity, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        ItemStack carried = RemoteArms.carried(entity);
        if (carried.isEmpty()) {
            return;
        }
        ci.cancel();
        ItemStack other = entity.getMainArm() == HumanoidArm.RIGHT ? entity.getOffhandItem() : entity.getMainHandItem();
        poseStack.pushPose(); // players are never baby-sized, so none of vanilla's scaling
        renderArmWithItem(entity, carried, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, HumanoidArm.RIGHT, poseStack, buffers, light);
        renderArmWithItem(entity, other, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, HumanoidArm.LEFT, poseStack, buffers, light);
        poseStack.popPose();
    }
}
