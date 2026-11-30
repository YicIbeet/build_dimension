package org.ibeet.builddimension.mixin;

import net.minecraft.world.level.Level;
import org.ibeet.builddimension.worldgen.BuildDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 建筑维度恒为「晴天中午」：天气等级一律按 0 返回。
 *
 * <p>原版天气是存档级的（所有维度共用主世界的 {@code level.dat} 状态），而建筑维度用的是
 * {@code DerivedLevelData}，它的 getter 会把主世界的雨/雷状态转发进来。不拦的话，主世界下雨时
 * 建筑维度的 {@code rainLevel} 也会涨，客户端据此把天光/雾色压暗、播雨声（雨滴粒子本来就被
 * 两个群系的 {@code has_precipitation=false} 挡住）。</p>
 *
 * <p>这里直接改 {@link Level#getRainLevel(float)} / {@link Level#getThunderLevel(float)} 的返回值，
 * 客户端渲染（{@code getSkyDarken}、{@code FogRenderer}、{@code LevelRenderer#tickRain}）和服务端
 * 判定（{@code isRaining}、{@code isRainingAt}）都走这两个 getter，所以一处就够。维度类型里的
 * {@code fixed_time=6000} 仍然负责太阳角度。</p>
 */
@Mixin(Level.class)
public abstract class LevelWeatherMixin {

    @Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true, require = 0)
    private void builddimension$clearRainLevel(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (BuildDimensions.isBuildDimension(((Level) (Object) this).dimension())) {
            cir.setReturnValue(0.0F);
        }
    }

    @Inject(method = "getThunderLevel", at = @At("HEAD"), cancellable = true, require = 0)
    private void builddimension$clearThunderLevel(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (BuildDimensions.isBuildDimension(((Level) (Object) this).dimension())) {
            cir.setReturnValue(0.0F);
        }
    }
}
