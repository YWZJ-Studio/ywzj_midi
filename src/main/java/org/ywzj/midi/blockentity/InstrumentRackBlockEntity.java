package org.ywzj.midi.blockentity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.ywzj.midi.all.AllBlockEntities;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.block.InstrumentRackBlock;
import org.ywzj.midi.item.InstrumentItem;

import java.util.Arrays;

public class InstrumentRackBlockEntity extends BlockEntity {

    public static final int MAX_SLOTS = 5;
    public static final int AXES = 6;
    private final NonNullList<ItemStack> instruments = NonNullList.withSize(MAX_SLOTS, ItemStack.EMPTY);
    // 每个槽位先存 X、Y、Z 三轴的偏移量（单位为 0.01 格），再存各轴的旋转角度（单位为 0.01 度）。
    private final int[][] poses = new int[MAX_SLOTS][AXES];
    private int capacity = 3;
    private boolean legacy;

    public InstrumentRackBlockEntity(BlockPos pos, BlockState state) {
        super(AllBlockEntities.INSTRUMENT_RACK_BLOCK_ENTITY.get(), pos, state);
    }

    public int capacity() {
        return capacity;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (legacy && level != null && !level.isClientSide) {
            level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }

    public ItemStack getInstrument(int slot) {
        return instruments.get(slot);
    }

    public int[] pose(int slot) {
        return poses[slot];
    }

    public static int limit(int axis) {
        return axis < 3 ? 25 : 18000;
    }

    public static int firstColumn(int count) {
        return -((count - 1) / 2);
    }

    public float hookHeight() {
        double height = 1.66;
        for (ItemStack stack : instruments) {
            if (stack.isEmpty()) {
                continue;
            }
            var instrument = InstrumentItem.resolveInstrument(stack);
            if (instrument != null) {
                var data = instrument.getData();
                // 估算乐器按默认方式悬挂时高出挂钩的长度。
                double aboveHook = data.getFamily() == AllInstruments.Family.STRING ? 0.233 : 0.14;
                height = Math.max(height, data.getLength() - aboveHook + 0.25);
            }
        }
        return (float) Math.min(height, 2.72);
    }

    public int rows() {
        return hookHeight() > 1.72f ? 3 : 2;
    }

    public boolean canResize(int count) {
        if (count < 1 || count > MAX_SLOTS) {
            return false;
        }
        for (int i = count; i < MAX_SLOTS; i++) {
            if (!instruments.get(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public boolean configure(int count, int slot, int[] values) {
        if (!canResize(count) || slot < 0 || slot >= count || values.length != AXES) {
            return false;
        }
        if (count != capacity && !resize(count)) {
            return false;
        }
        for (int i = 0; i < AXES; i++) {
            poses[slot][i] = Mth.clamp(values[i], -limit(i), limit(i));
        }
        sync();
        return true;
    }

    private boolean resize(int count) {
        if (!InstrumentRackBlock.hasRoom(this, count)) {
            return false;
        }
        capacity = count;
        InstrumentRackBlock.updateParts(this);
        return true;
    }

    public boolean setInstrument(int slot, ItemStack instrument) {
        if (slot < 0 || slot >= capacity) {
            return false;
        }
        ItemStack previous = instruments.set(slot, instrument);
        if (instrument.isEmpty()) {
            InstrumentRackBlock.updateParts(this);
        } else if (!resize(capacity)) {
            instruments.set(slot, previous);
            return false;
        }
        Arrays.fill(poses[slot], 0);
        sync();
        return true;
    }

    public void sync() {
        setChanged();
        if (level != null) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(3, 4, 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, instruments);
        tag.putInt("Capacity", capacity);
        for (int i = 0; i < MAX_SLOTS; i++) tag.putIntArray("Pose" + i, poses[i]);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        instruments.clear();
        ContainerHelper.loadAllItems(tag, instruments);
        legacy = !tag.contains("Capacity");
        capacity = legacy ? 3 : Mth.clamp(tag.getInt("Capacity"), 1, MAX_SLOTS);
        for (int slot = 0; slot < MAX_SLOTS; slot++) {
            if (!instruments.get(slot).isEmpty()) {
                capacity = Math.max(capacity, slot + 1);
            }
            int[] values = tag.getIntArray("Pose" + slot);
            for (int i = 0; i < AXES; i++) {
                poses[slot][i] = values.length == AXES ? Mth.clamp(values[i], -limit(i), limit(i)) : 0;
            }
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

}
