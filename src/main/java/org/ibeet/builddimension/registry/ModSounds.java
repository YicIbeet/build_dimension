package org.ibeet.builddimension.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.ibeet.builddimension.BuildDimension;

/**
 * 本模组自己的声音事件。
 *
 * <p>sounds.json 里用 {@code {"type": "event", "name": "minecraft:..."}} 复用原版音效，
 * 但字幕（隐藏式字幕）走本模组自己的 {@code subtitle} 键，所以字幕显示为
 * 「传送器：传送 / 传送器：绑定」而不是原版字幕。</p>
 */
public final class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, BuildDimension.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> TELEPORT = SOUNDS.register("teleporter_teleport",
            () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(BuildDimension.MOD_ID, "teleporter_teleport")));

    public static final DeferredHolder<SoundEvent, SoundEvent> BIND = SOUNDS.register("teleporter_bind",
            () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(BuildDimension.MOD_ID, "teleporter_bind")));

    private ModSounds() {
    }

    public static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }
}
