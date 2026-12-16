package org.ywzj.midi.all;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.block.BedrockInstrumentBlock;
import org.ywzj.midi.blockentity.InstrumentRackBlockEntity;
import org.ywzj.midi.blockentity.NoteBlockEntity;
import org.ywzj.midi.blockentity.SpeakerBlockEntity;

import java.util.stream.Stream;

public class AllBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, YwzjMidi.MOD_ID);

    public static final RegistryObject<BlockEntityType<NoteBlockEntity>> NOTE_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("note_block_entity", () -> {
                var instruments = ForgeRegistries.BLOCKS.getValues().stream().filter(BedrockInstrumentBlock.class::isInstance);
                var otherBlocks = Stream.of(AllBlocks.SPEAKER_BLOCK.get(), AllBlocks.AA775_BLOCK.get(), AllBlocks.U1H_BLOCK.get());
                var blocks = Stream.concat(instruments, otherBlocks).toArray(Block[]::new);
                return BlockEntityType.Builder.of(AllBlockEntities::createNoteBlockEntity, blocks).build(null);
            });

    public static final RegistryObject<BlockEntityType<InstrumentRackBlockEntity>> INSTRUMENT_RACK_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("instrument_rack_block_entity", () ->
                    BlockEntityType.Builder.of(InstrumentRackBlockEntity::new,
                            AllBlocks.INSTRUMENT_RACK_BLOCK.get()).build(null));

    public static final RegistryObject<BlockEntityType<SpeakerBlockEntity>> SPEAKER_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("speaker_block_entity", () ->
                    BlockEntityType.Builder.of(SpeakerBlockEntity::new,
                            AllBlocks.SPEAKER_BLOCK.get()).build(null));

    private static NoteBlockEntity createNoteBlockEntity(BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof BedrockInstrumentBlock instrument) {
            return instrument.newBlockEntity(pos, state);
        }
        return new NoteBlockEntity(pos, state);
    }

    public static void register(IEventBus eventBus) {
        BLOCK_ENTITIES.register(eventBus);
    }

}
