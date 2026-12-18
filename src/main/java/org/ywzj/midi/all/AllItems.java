package org.ywzj.midi.all;

import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.item.*;

import java.util.LinkedHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public class AllItems {

    public static final ConcurrentHashMap<String, DeferredRegister<Item>> ITEMS = new ConcurrentHashMap<>();
    public static final LinkedHashMap<String, RegistryObject<? extends Item>> ITEMS_LOOKUP = new LinkedHashMap<>();

    public static final RegistryObject<SeatItem> PIANO_BENCH = registerItem("piano_bench", () -> new SeatItem(AllEntities.PIANO_BENCH), true);
    public static final RegistryObject<SeatItem> ORCHESTRA_CHAIR = registerItem("orchestra_chair", () -> new SeatItem(AllEntities.ORCHESTRA_CHAIR), true);
    public static final RegistryObject<MusicPlayerItem> MUSIC_PLAYER = registerItem("music_player_item", () -> new MusicPlayerItem(new Item.Properties().stacksTo(1)), true);
    public static final RegistryObject<BatonItem> BATON = registerItem("baton_item", () -> new BatonItem(new Item.Properties().stacksTo(1)), true);
    public static final RegistryObject<InstrumentItem> INSTRUMENT_ITEM = registerItem("instrument_item", () -> new InstrumentItem(new Item.Properties().stacksTo(1)), false);
    public static final RegistryObject<InstrumentEntityItem> INSTRUMENT_ENTITY_ITEM = registerItem("instrument_entity_item", () -> new InstrumentEntityItem(new Item.Properties().stacksTo(1)), false);
    public static final RegistryObject<InstrumentToolItem> INSTRUMENT_TOOL_ITEM = registerItem("instrument_tool_item", () -> new InstrumentToolItem(new Item.Properties().stacksTo(1)), false);
    public static final RegistryObject<PlainTextureItem> PLAIN_TEXTURE_ITEM = registerItem("plain_texture_item", () -> new PlainTextureItem(new Item.Properties().stacksTo(1)), false);

    public static <T extends Item> RegistryObject<T> registerItem(String name, Supplier<T> item, boolean tab) {
        return registerItem(YwzjMidi.MOD_ID, name, item, tab);
    }

    public static <T extends Item> RegistryObject<T> registerItem(String namespace, String name, Supplier<T> item, boolean tab) {
        DeferredRegister<Item> itemDeferredRegister = ITEMS.computeIfAbsent(namespace, k -> DeferredRegister.create(ForgeRegistries.ITEMS, namespace));
        RegistryObject<T> registryObject = itemDeferredRegister.register(name, item);
        if (tab) {
            AllTabs.MISC_ITEMS.add(registryObject);
        }
        AllItems.ITEMS_LOOKUP.put(name, registryObject);
        return registryObject;
    }

    public static void register(IEventBus eventBus, String namespace) {
        if (ITEMS.get(namespace) != null) {
            ITEMS.get(namespace).register(eventBus);
        }
    }

}
