package com.example.violetpregnancy.client;

import com.example.violetpregnancy.PregnancyCapability;
import com.example.violetpregnancy.PregnancyData;
import com.example.violetpregnancy.VioletPregnancyMod;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Hooks into living entity rendering:
 * <ul>
 *   <li>"раздет" mode: the player is redrawn by {@link NudePlayerRenderer} with the nude skin;</li>
 *   <li>pose mode (PregnancyData#pose &gt; 0): the vanilla pass is skipped and {@link PosedRenderer}
 *       draws the entity with a real body pose (bent over / topping / lying on the back).</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = VioletPregnancyMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class PoseRenderer {
    private PoseRenderer() {}

    @SubscribeEvent
    public static void onPre(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (entity instanceof AbstractClientPlayer player && !NudePlayerRenderer.isActive() && NudePlayerRenderer.shouldReplace(player)) {
            event.setCanceled(true);
            NudePlayerRenderer.renderNude(player, event.getPartialTick(), event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
            return;
        }
        PregnancyData data = PregnancyCapability.get(entity).orElse(null);
        if (data == null || data.pose <= 0) return;
        Object model = event.getRenderer().getModel();
        if (!(model instanceof HumanoidModel<?> humanoid)) return;
        event.setCanceled(true);
        PosedRenderer.render(entity, event.getRenderer(), humanoid, data.pose,
                event.getPartialTick(), event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
    }
}
