package org.ibeet.builddimension.mixin;

import net.minecraft.server.level.ServerLevel;
import org.ibeet.builddimension.worldgen.BuildDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 建筑维度不跑天气循环。
 *
 * <p>1.18.2 的 {@code ServerLevel#advanceWeatherCycle} 每个 tick 从共享的 {@code level.dat} 读
 * 雨/雷状态，再把本维度的 {@code rainLevel/thunderLevel} 慢慢涨上去，并给这个维度里的玩家发
 * 天气包。建筑维度要恒晴，所以直接跳过整个循环：内部天气等级保持 0，一个天气包都不发。</p>
 *
 * <p>这是双保险：{@link LevelWeatherMixin} 已经把 getter 压成 0，即使这条注入因为原版签名变化
 * 而失效（{@code require = 0}），可见天气也不会回来。</p>
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelWeatherMixin {

    @Inject(method = {"advanceWeatherCycle", "m_184096_"}, at = @At("HEAD"),
            cancellable = true, require = 0, remap = false)
    private void builddimension$skipWeatherCycle(CallbackInfo ci) {
        if (BuildDimensions.isBuildDimension(((ServerLevel) (Object) this).dimension())) {
            ci.cancel();
        }
    }
}
