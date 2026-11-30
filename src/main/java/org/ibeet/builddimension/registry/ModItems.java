package org.ibeet.builddimension.registry;

import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.ibeet.builddimension.BuildDimension;
import org.ibeet.builddimension.item.BuildTeleporterItem;

/** 物品注册：目前只有「建筑维度传送器」。 */
public final class ModItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BuildDimension.MOD_ID);

    /** 遥控器材质的传送器：单件不可堆叠，绑定信息走数据组件。 */
    public static final DeferredItem<Item> BUILD_TELEPORTER = ITEMS.registerItem("build_teleporter",
            properties -> new BuildTeleporterItem(properties.stacksTo(1)));

    private ModItems() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }
}
