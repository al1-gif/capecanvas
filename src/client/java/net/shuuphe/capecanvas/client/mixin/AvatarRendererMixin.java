package net.shuuphe.capecanvas.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.PlayerSkin;
import net.shuuphe.capecanvas.client.cape.CapeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin<AvatarlikeEntity extends Avatar & ClientAvatarEntity> {

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("RETURN"))
    private void capecanvas$applyCape(AvatarlikeEntity entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
        if (!CapeManager.isActive() || (Object) entity != Minecraft.getInstance().player) {
            return;
        }
        PlayerSkin skin = state.skin;
        ClientAsset.Texture cape = new ClientAsset.ResourceTexture(CapeManager.getTextureId(), CapeManager.getTextureId());
        ClientAsset.Texture elytra = skin.elytra() != null ? skin.elytra()
                : new ClientAsset.ResourceTexture(Identifier.withDefaultNamespace("entity/equipment/wings/elytra"));
        state.skin = new PlayerSkin(skin.body(), cape, elytra, skin.model(), skin.secure());
    }
}