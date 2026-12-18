package org.ywzj.midi.entity;

import com.github.mcmodderanchor.simplebedrockmodel.v1.common.model.BedrockModel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.ywzj.midi.YwzjMidi;
import org.ywzj.midi.all.AllEntities;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.all.AllItems;
import org.ywzj.midi.custom.CommonAssetsManager;
import org.ywzj.midi.gui.ScreenManager;
import org.ywzj.midi.instrument.receiver.MidiReceiver;
import org.ywzj.midi.item.InstrumentEntityItem;
import org.ywzj.midi.item.InstrumentItem;
import org.ywzj.midi.item.SeatItem;
import org.ywzj.midi.structure.OBB;

import java.util.Collections;
import java.util.List;
import java.util.Set;

public class InstrumentEntity extends PlaceableEntity {

    public static final String TAG_INSTRUMENT_ID = "instrument_id";
    public static final String TAG_DISPLAY_ID = "instrument_display_id";
    public static final String TAG_SWITCHABLE_ON = "switchable_on";
    public static final String TAG_INSTRUMENT_NAME = "instrument_name";
    private static final EntityDataAccessor<String> DISPLAY_ID = SynchedEntityData.defineId(InstrumentEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> SWITCHABLE_ON = SynchedEntityData.defineId(InstrumentEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> INSTRUMENT_NAME = SynchedEntityData.defineId(InstrumentEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> INSTRUMENT_ID = SynchedEntityData.defineId(InstrumentEntity.class, EntityDataSerializers.STRING);
    private MidiReceiver receiver;
    private Set<Integer> activeNotes = Collections.emptySet();
    private BedrockModel structureModel;

    public InstrumentEntity(EntityType<? extends InstrumentEntity> type, Level level) {
        super(type, level);
        this.noCulling = true;
    }

    public InstrumentEntity(Level level, ResourceLocation displayId, String instrumentName) {
        this(AllEntities.GENERIC_INSTRUMENT.get(), level);
        setDisplayId(displayId);
        setInstrumentId(displayId);
        setInstrumentName(instrumentName);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DISPLAY_ID, "");
        this.entityData.define(SWITCHABLE_ON, false);
        this.entityData.define(INSTRUMENT_NAME, "");
        this.entityData.define(INSTRUMENT_ID, "");
    }

    public ResourceLocation getDisplayId() {
        String raw = this.entityData.get(DISPLAY_ID);
        return raw.isEmpty() ? null : ResourceLocation.tryParse(raw);
    }

    public void setDisplayId(ResourceLocation displayId) {
        this.entityData.set(DISPLAY_ID, displayId != null ? displayId.toString() : "");
    }

    public String getInstrumentName() {
        return this.entityData.get(INSTRUMENT_NAME);
    }

    public void setInstrumentName(String name) {
        this.entityData.set(INSTRUMENT_NAME, name != null ? name : "");
    }

    public ResourceLocation getInstrumentId() {
        String raw = this.entityData.get(INSTRUMENT_ID);
        if (!raw.isEmpty()) {
            return ResourceLocation.tryParse(raw);
        }
        String name = getInstrumentName();
        return name.isEmpty() ? null : new ResourceLocation(YwzjMidi.MOD_ID, name);
    }

    public void setInstrumentId(ResourceLocation id) {
        this.entityData.set(INSTRUMENT_ID, id != null ? id.toString() : "");
    }

    public boolean isSwitchableOn() {
        return this.entityData.get(SWITCHABLE_ON);
    }

    public void setSwitchableOn(boolean switchableOn) {
        this.entityData.set(SWITCHABLE_ON, switchableOn);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.getItem() instanceof SeatItem seat) {
            updateOBBs();
            AABB localBounds = obbs.isEmpty() ? getDimensions(getPose()).makeBoundingBox(0, 0, 0) : OBB.toAABB(obbs);
            return seat.placeAtInstrument(player, stack, position(), localBounds, getYRot());
        }
        if (player.isShiftKeyDown()) {
            if (!this.level().isClientSide) {
                if (hand == InteractionHand.OFF_HAND) {
                    dropAsItem();
                } else if (hand == InteractionHand.MAIN_HAND) {
                    setSwitchableOn(!isSwitchableOn());
                }
            }
        } else if (this.level().isClientSide) {
            var instrument = AllInstruments.fromId(getInstrumentId());
            if (instrument != null) {
                ScreenManager.openInstrumentEntityScreen(instrument, this);
            }
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide);
    }

    @Override
    public void dropAsItem() {
        if (this.level().isClientSide || isRemoved()) {
            return;
        }
        ResourceLocation instrumentId = getInstrumentId();
        var instrument = instrumentId == null ? null : AllInstruments.fromId(instrumentId);
        if (instrument != null) {
            if ("entity".equals(instrument.getData().getItemType())) {
                this.spawnAtLocation(InstrumentEntityItem.createInstance(instrumentId, instrument.getData().getName()));
            } else if ("item".equals(instrument.getData().getItemType())) {
                this.spawnAtLocation(InstrumentItem.createInstance(instrumentId, instrument.getData().getName()));
            } else {
                var itemSupplier = AllItems.ITEMS_LOOKUP.get(instrumentId.getPath());
                if (itemSupplier != null && itemSupplier.get() != null) {
                    this.spawnAtLocation(new ItemStack(itemSupplier.get()));
                }
            }
        }
        this.discard();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains(TAG_INSTRUMENT_ID)) {
            setInstrumentId(ResourceLocation.tryParse(tag.getString(TAG_INSTRUMENT_ID)));
        }
        if (tag.contains(TAG_DISPLAY_ID)) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString(TAG_DISPLAY_ID));
            if (id != null) {
                setDisplayId(id);
            }
        }
        if (tag.contains(TAG_SWITCHABLE_ON)) {
            setSwitchableOn(tag.getBoolean(TAG_SWITCHABLE_ON));
        }
        if (tag.contains(TAG_INSTRUMENT_NAME)) {
            setInstrumentName(tag.getString(TAG_INSTRUMENT_NAME));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        ResourceLocation instrumentId = getInstrumentId();
        if (instrumentId != null) {
            tag.putString(TAG_INSTRUMENT_ID, instrumentId.toString());
        }
        ResourceLocation id = getDisplayId();
        if (id != null) {
            tag.putString(TAG_DISPLAY_ID, id.toString());
        }
        tag.putBoolean(TAG_SWITCHABLE_ON, isSwitchableOn());
        String name = getInstrumentName();
        if (!name.isEmpty()) {
            tag.putString(TAG_INSTRUMENT_NAME, name);
        }
    }

    @Override
    public void updateOBBs() {
        ResourceLocation instrumentId = getInstrumentId();
        BedrockModel model = null;
        if (instrumentId != null) {
            var data = CommonAssetsManager.instrumentDataManager(this.level().isClientSide)
                    .getInstrumentData(instrumentId).orElse(null);
            if (data != null && data.getStructureModel() != null) {
                model = CommonAssetsManager.structureModelManager(this.level().isClientSide)
                        .getStructureModel(data.getStructureModel()).orElse(null);
            }
        }
        if (structureModel != model) {
            structureModel = model;
            obbs = model == null ? List.of() : OBB.fromModel(model);
        }
        super.updateOBBs();
    }

    public void setReceiver(MidiReceiver receiver) {
        this.receiver = receiver;
        if (receiver != null) receiver.setInstrumentEntityId(getId());
    }

    public MidiReceiver getReceiver() {
        return receiver;
    }

    public Set<Integer> getActiveNotes() {
        return activeNotes;
    }

    public void setActiveNotes(java.util.List<Integer> notes) {
        activeNotes = notes == null || notes.isEmpty() ? Collections.emptySet() : Set.copyOf(notes);
    }

}
