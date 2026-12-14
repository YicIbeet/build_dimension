package org.ibeet.builddimension.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * 传送器的「绑定维度」读写（1.18.2 版）。
 *
 * <p>1.21 用 {@code DataComponentType<ResourceLocation>}，1.18.2 没有数据组件，
 * 改用物品 NBT 的字符串标签 {@link #TAG}。物品 NBT 本来就会随物品栏同步到客户端，
 * 所以三态材质与 tooltip 不需要额外发包。</p>
 */
public final class TeleporterBinding {

    /** NBT 标签名。改这个名字会让旧存档里的传送器失去绑定。 */
    public static final String TAG = "bound_dimension";

    private TeleporterBinding() {
    }

    /** 绑定的维度 id；未绑定返回 {@code null}。 */
    public static ResourceLocation get(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG)) {
            return null;
        }
        String value = tag.getString(TAG);
        if (value.isEmpty()) {
            return null;
        }
        try {
            return new ResourceLocation(value);
        } catch (RuntimeException exception) {
            // 存档被改坏时不崩游戏，按未绑定处理
            return null;
        }
    }

    public static boolean has(ItemStack stack) {
        return get(stack) != null;
    }

    public static void set(ItemStack stack, ResourceLocation dimension) {
        stack.getOrCreateTag().putString(TAG, dimension.toString());
    }

    public static void clear(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag != null) {
            tag.remove(TAG);
        }
    }

    /** 复制一件并去掉绑定：砂轮与锻造台「去绑定」共用同一条路径。 */
    public static ItemStack unboundCopy(ItemStack source) {
        ItemStack result = source.copy();
        result.setCount(1);
        clear(result);
        return result;
    }
}
