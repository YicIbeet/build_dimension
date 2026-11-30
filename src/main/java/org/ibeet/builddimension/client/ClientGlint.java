package org.ibeet.builddimension.client;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.ibeet.builddimension.registry.ModDataComponents;
import org.ibeet.builddimension.worldgen.BuildDimensions;

/** 客户端判断：传送器是否「就在自己绑定的维度里」（只有这种状态才发光）。 */
public final class ClientGlint {

    private ClientGlint() {
    }

    public static boolean inBoundDimension(ItemStack stack) {
        ResourceLocation bound = stack.get(ModDataComponents.BOUND_DIMENSION.get());
        if (bound == null) {
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player != null && BuildDimensions.isInBoundDimension(minecraft.player.level(), bound);
    }
}
