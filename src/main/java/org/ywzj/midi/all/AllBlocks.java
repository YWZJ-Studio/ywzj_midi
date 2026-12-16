package org.ywzj.midi.all;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.block.*;
import org.ywzj.midi.block.piano.U1HBlock;
import org.ywzj.midi.item.InstrumentBlockItem;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public class AllBlocks {

    public static final ConcurrentHashMap<String, DeferredRegister<Block>> BLOCKS = new ConcurrentHashMap<>();

    public static final RegistryObject<Block> MUSIC_STAND_BLOCK = registerBlock("music_stand_block", () -> new MusicStandBlock(BlockBehaviour.Properties.of().strength(1f)), true);
    public static final RegistryObject<Block> INSTRUMENT_RACK_BLOCK = registerBlock("instrument_rack_block", () -> new InstrumentRackBlock(BlockBehaviour.Properties.of().strength(1.5f).sound(SoundType.WOOD).noOcclusion()), true);
    public static final RegistryObject<Block> PIANO_BENCH_BLOCK = registerBlock("piano_bench_block", () -> new PianoBenchBlock(BlockBehaviour.Properties.of().strength(1f)), true);
    public static final RegistryObject<Block> ORCHESTRA_CHAIR_BLOCK = registerBlock("orchestra_chair_block", () -> new OrchestraChairBlock(BlockBehaviour.Properties.of().strength(1f).noOcclusion()), true);
    public static final RegistryObject<Block> SPEAKER_BLOCK = registerBlock("speaker_block", () -> new SpeakerBlock(BlockBehaviour.Properties.of().strength(1f)), true);
    public static final RegistryObject<Block> BASS_DRUM_BLOCK = registerBlock("bass_drum", () -> new BassDrumBlock(BlockBehaviour.Properties.of().strength(1f)), false);
    public static final RegistryObject<Block> TIMPANI_BLOCK = registerBlock("timpani", () -> new TimpaniBlock(BlockBehaviour.Properties.of().strength(1f)), false);
    public static final RegistryObject<Block> AA775_BLOCK = registerBlock("aa775", () -> new AABlock(BlockBehaviour.Properties.of().strength(1f)), false);
    public static final RegistryObject<Block> U1H_BLOCK = registerBlock("u1h", () -> new U1HBlock(BlockBehaviour.Properties.of().strength(1f)), false);

    public static <T extends Block> RegistryObject<Block> registerBlock(String name, Supplier<T> block, boolean miscTab) {
        return registerBlock(YwzjMidi.MOD_ID, name, block, miscTab);
    }

    public static <T extends Block> RegistryObject<Block> registerBlock(String namespace, String name, Supplier<T> block, boolean miscTab) {
        DeferredRegister<Block> blockDeferredRegister = BLOCKS.computeIfAbsent(namespace, k -> DeferredRegister.create(ForgeRegistries.BLOCKS, namespace));
        RegistryObject<Block> toReturn = blockDeferredRegister.register(name, block);
        registerBlockItem(namespace, name, toReturn, miscTab);
        return toReturn;
    }

    private static <T extends Block> RegistryObject<Item> registerBlockItem(String namespace, String name, RegistryObject<T> block, boolean miscTab) {
        DeferredRegister<Item> itemDeferredRegister = AllItems.ITEMS.computeIfAbsent(namespace, k -> DeferredRegister.create(ForgeRegistries.ITEMS, namespace));
        RegistryObject<Item> registryObject = itemDeferredRegister.register(name, () -> {
            Block registeredBlock = block.get();
            if (registeredBlock instanceof BedrockInstrumentBlock) {
                return new InstrumentBlockItem(registeredBlock, new Item.Properties());
            }
            return new BlockItem(registeredBlock, new Item.Properties());
        });
        if (miscTab) {
            AllTabs.MISC_ITEMS.add(registryObject);
        }
        AllItems.ITEMS_LOOKUP.put(name, registryObject);
        return registryObject;
    }

    public static void register(IEventBus eventBus, String namespace) {
        if (BLOCKS.get(namespace) != null) {
            BLOCKS.get(namespace).register(eventBus);
        }
    }

}
