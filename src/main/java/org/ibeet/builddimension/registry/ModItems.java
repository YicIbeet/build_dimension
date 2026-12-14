package org.ibeet.builddimension.registry;

import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.ibeet.builddimension.BuildDimension;
import org.ibeet.builddimension.item.BuildTeleporterItem;

/** 物品注册：目前只有「建筑维度传送器」。 */
public final class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, BuildDimension.MOD_ID);

    /** 遥控器材质的传送器：单件不可堆叠，绑定信息走 NBT。 */
    public static final RegistryObject<Item> BUILD_TELEPORTER = ITEMS.register("build_teleporter",
            () -> new BuildTeleporterItem(new Item.Properties().stacksTo(1)));

    private ModItems() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }
}
