package org.ibeet.builddimension.item;

import net.minecraft.world.item.ItemStack;

import java.util.function.Predicate;

/**
 * 「附魔光效」的跨端开关。
 *
 * <p>原版 {@code Item#isFoil(ItemStack)} 只有堆本身、拿不到玩家所在维度，而「当前维度」这个状态
 * 只有客户端知道（{@code Minecraft.getInstance().player}）。所以这里放一个默认恒为 false 的谓词：
 * 客户端初始化时用 {@code ClientGlint} 把它替换掉，服务端永远不安装 —— 端上也就不会引用任何
 * 客户端类，避免服务端加载崩溃。</p>
 */
public final class GlintState {

    private static volatile boolean clientSide;
    private static volatile Predicate<ItemStack> predicate = stack -> false;

    private GlintState() {
    }

    /** 只在客户端初始化时调用一次。 */
    public static void install(Predicate<ItemStack> glintPredicate) {
        predicate = glintPredicate;
        clientSide = true;
    }

    public static boolean glint(ItemStack stack) {
        return clientSide && predicate.test(stack);
    }
}
