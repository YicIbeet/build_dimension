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
 * <p>{@code ServerLevel#advanceWeatherCycle} 每个 tick 从共享的 {@code level.dat} 读
 * {@code isRaining()/isThundering()}，再把本维度的 {@code rainLevel/thunderLevel} 慢慢涨上去，
 * 并通过 {@code ClientboundGameEventPacket.RAIN_LEVEL_CHANGE} 发给这个维度里的玩家。建筑维度
 * 要的是「恒晴」，所以直接跳过整个循环：内部的雨/雷等级保持 0，<b>一个天气包都不发</b>，
 * 也不会白跑天气随机数。</p>
 *
 * <p>这是双保险：{@link LevelWeatherMixin} 已经把 getter 压成 0，即使这条注入因为原版改签名
 * 而失效（{@code require = 0}），可见天气也不会回来。</p>
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelWeatherMixin {

    @Inject(method = "advanceWeatherCycle", at = @At("HEAD"), cancellable = true, require = 0)
    private void builddimension$skipWeatherCycle(CallbackInfo ci) {
        if (BuildDimensions.isBuildDimension(((ServerLevel) (Object) this).dimension())) {
            ci.cancel();
        }
    }
}
