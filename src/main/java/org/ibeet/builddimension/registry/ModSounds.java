package org.ibeet.builddimension.registry;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.ibeet.builddimension.BuildDimension;

/**
 * 本模组自己的声音事件（1.18.2 版）。
 *
 * <p>1.18.2 的 sounds.json 不支持 {@code type: event}，直接引用原版 ogg：
 * {@code mob/endermen/portal} / {@code mob/endermen/portal2} / {@code random/orb}。
 * 字幕用本模组自己的 {@code subtitle} 键，所以显示「传送器：传送 / 传送器：绑定」。</p>
 */
public final class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, BuildDimension.MOD_ID);

    public static final RegistryObject<SoundEvent> TELEPORT = SOUNDS.register("teleporter_teleport",
            () -> new SoundEvent(new ResourceLocation(BuildDimension.MOD_ID, "teleporter_teleport")));

    public static final RegistryObject<SoundEvent> BIND = SOUNDS.register("teleporter_bind",
            () -> new SoundEvent(new ResourceLocation(BuildDimension.MOD_ID, "teleporter_bind")));

    private ModSounds() {
    }

    public static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }
}
