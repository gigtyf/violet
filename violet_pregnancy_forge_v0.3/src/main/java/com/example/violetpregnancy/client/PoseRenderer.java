package com.example.violetpregnancy.client;

import com.example.violetpregnancy.PregnancyCapability;
import com.example.violetpregnancy.PregnancyData;
import com.example.violetpregnancy.VioletPregnancyMod;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Zombie;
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

    /** Vanilla parts hidden for one entity's render pass (own-body zombies/endermen), restored after. */
    private static final Map<Integer, boolean[]> HIDDEN_PARTS = new HashMap<>();

    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void onPre(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        PregnancyData data = PregnancyCapability.get(entity).orElse(null);
        int pose = data == null ? 0 : data.pose;
        if (pose <= 0 && entity instanceof AbstractClientPlayer player
                && !NudePlayerRenderer.isActive() && NudePlayerRenderer.shouldReplace(player)) {
            event.setCanceled(true);
            NudePlayerRenderer.renderNude(player, event.getPartialTick(), event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
            return;
        }
        // Finished mobs (own smooth body): hide the vanilla body cubes for this pass only,
        // BodyFeaturesLayer draws the rigged body between Pre and Post.
        if (data != null && pose <= 0 && (entity instanceof Zombie || entity instanceof EnderMan)
                && BodyFeatures.useOwnBody(entity, data)) {
            LivingEntityRenderer renderer = event.getRenderer();
            if (renderer.getModel() instanceof HumanoidModel<?> humanoid) {
                boolean[] bodySaved = PosedRenderer.hideBodyParts(humanoid, true);
                boolean[] headSaved = PosedRenderer.hideHeadParts(humanoid, true);
                boolean[] both = new boolean[7];
                System.arraycopy(bodySaved, 0, both, 0, Math.min(bodySaved.length, 5));
                if (headSaved.length > 1) { both[5] = headSaved[0]; both[6] = headSaved[1]; }
                HIDDEN_PARTS.put(entity.getId(), both);
            }
            return;
        }
        if (data == null || pose <= 0) return;
        LivingEntityRenderer renderer = event.getRenderer();
        Object model = renderer.getModel();
        if (!(model instanceof HumanoidModel<?> humanoid)) return;
        event.setCanceled(true);
        ResourceLocation texture = renderer.getTextureLocation(entity);
        if (entity instanceof AbstractClientPlayer player && data.undressed) {
            // A posed, undressed player must keep the chosen nude skin instead of the vanilla player skin.
            texture = NudePlayerRenderer.textureFor(data);
        }
        PosedRenderer.render(entity, renderer, humanoid, data.pose,
                event.getPartialTick(), event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), texture);
    }

    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void onPost(RenderLivingEvent.Post<?, ?> event) {
        boolean[] saved = HIDDEN_PARTS.remove(event.getEntity().getId());
        if (saved == null) return;
        if (event.getRenderer().getModel() instanceof HumanoidModel<?> humanoid) {
            PosedRenderer.restoreBodyParts(humanoid, saved);
            if (saved.length >= 7) {
                PosedRenderer.restoreHeadParts(humanoid, new boolean[]{saved[5], saved[6]});
            }
        }
    }
}
