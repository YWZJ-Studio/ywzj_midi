package org.ywzj.midi.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.blockentity.AABlockEntity;
import org.ywzj.midi.blockentity.InstrumentRackBlockEntity;
import org.ywzj.midi.blockentity.PianoBlockEntity;
import org.ywzj.midi.blockentity.TimpaniBlockEntity;
import org.ywzj.midi.entity.FakePlayerEntity;
import org.ywzj.midi.entity.InstrumentEntity;
import org.ywzj.midi.gui.screen.*;
import org.ywzj.midi.gui.waterfall.WaterfallPlayer;
import org.ywzj.midi.instrument.Instrument;
import org.ywzj.midi.util.ComponentUtils;
import org.ywzj.midi.util.MathUtils;

import java.util.HashMap;
import java.util.UUID;

@OnlyIn(Dist.CLIENT)
public class ScreenManager {

    private static final ConductorScreen CONDUCTOR_SCREEN = new ConductorScreen(ComponentUtils.translatable("ui.ywzj_midi.conductor"));
    private static final HashMap<String, MidiInstrumentScreen> instrumentScreens = new HashMap<>();
    private static final HashMap<UUID, MidiInstrumentScreen> entityInstrumentScreens = new HashMap<>();
    private static final HashMap<UUID, ServerMidiScreen> fakePlayerConductorScreens = new HashMap<>();

    public static void openRackScreen(InstrumentRackBlockEntity rack, int slot) {
        Minecraft.getInstance().setScreen(new InstrumentRackScreen(rack, slot));
    }

    public static void openBatonScreen() {
        Minecraft.getInstance().tell(() -> Minecraft.getInstance().setScreen(CONDUCTOR_SCREEN));
    }

    public static void openPianoScreen(BlockPos pos, Instrument instrument, PianoBlockEntity pianoBlockEntity) {
        if (!checkDistance(pos, 3)) {
            return;
        }
        if (pianoBlockEntity.clavichordScreen == null) {
            pianoBlockEntity.clavichordScreen = new ClavichordScreen(instrument, pos, ComponentUtils.translatable("ui.ywzj_midi.piano"));
        }
        openMidiInstrumentScreen(pianoBlockEntity.clavichordScreen);
    }

    public static void openInstrumentScreen(Instrument instrument, Player player) {
        String name = instrument.getName();
        MidiInstrumentScreen screen = instrumentScreens.get(name);
        if (screen == null) {
            screen = createScreen(instrument, player);
            if (screen != null) {
                instrumentScreens.put(name, screen);
            }
        }
        if (screen != null) {
            openMidiInstrumentScreen(screen);
        }
    }

    public static void openInstrumentEntityScreen(Instrument instrument, InstrumentEntity entity) {
        MidiInstrumentScreen screen = entityInstrumentScreens.get(entity.getUUID());
        if (screen == null) {
            screen = createEntityScreen(instrument, entity);
            if (screen != null) {
                entityInstrumentScreens.put(entity.getUUID(), screen);
            }
        }
        if (screen != null) {
            entity.setReceiver(screen.receiver);
            screen.instrumentEntityId = entity.getId();
            screen.pos = entity.position();
            openMidiInstrumentScreen(screen);
        }
    }

    private static void openMidiInstrumentScreen(MidiInstrumentScreen screen) {
        Minecraft.getInstance().tell(() -> {
            if (screen.canOpen()) {
                Minecraft.getInstance().setScreen(screen);
            }
        });
    }

    private static MidiInstrumentScreen createEntityScreen(Instrument instrument, InstrumentEntity entity) {
        return createScreenByFamily(instrument, entity.blockPosition(), entity.position());
    }

    private static MidiInstrumentScreen createScreen(Instrument instrument, Player player) {
        return createScreenByFamily(instrument, player.blockPosition(), player.position());
    }

    private static MidiInstrumentScreen createScreenByFamily(Instrument instrument, BlockPos blockPos, Vec3 pos) {
        AllInstruments.Family family = instrument.getFamily();
        if (family == null) {
            return null;
        }

        var displayName = instrument.getData().getName();
        return switch (family) {
            case KEYBOARD, PERCUSSION ->
                new ClavichordScreen(instrument, blockPos, displayName);
            case STRING ->
                new ViolScreen(instrument, pos, displayName);
            case WOODWIND ->
                new WoodwindScreen(instrument, pos, displayName);
            case BRASS ->
                new BrassScreen(instrument, pos, displayName);
            case PLUCKED ->
                new PluckedScreen(instrument, pos, displayName);
            default -> null;
        };
    }

    public static void openSpeakerScreen(BlockPos pos, MusicPlayerScreen musicPlayerScreen) {
        if (!checkDistance(pos, 2)) {
            return;
        }
        Minecraft.getInstance().tell(() -> Minecraft.getInstance().setScreen(musicPlayerScreen));
    }

    public static void openMusicPlayerScreen(MusicPlayerScreen musicPlayerScreen) {
        Minecraft.getInstance().tell(() -> Minecraft.getInstance().setScreen(musicPlayerScreen));
    }

    public static void openAABlockScreen(BlockPos pos, AABlockEntity aaBlockEntity) {
        if (aaBlockEntity.aaBlockScreen == null) {
            aaBlockEntity.aaBlockScreen = new AABlockScreen(pos, ComponentUtils.literal("AA775"), aaBlockEntity);
        }
        Minecraft.getInstance().tell(() -> Minecraft.getInstance().setScreen(aaBlockEntity.aaBlockScreen));
    }

    public static void openTimpaniScreen(BlockPos pos, TimpaniBlockEntity timpaniBlockEntity) {
        if (timpaniBlockEntity.timpaniScreen == null) {
            timpaniBlockEntity.timpaniScreen = new TimpaniScreen(pos, timpaniBlockEntity);
        }
        Minecraft.getInstance().tell(() -> Minecraft.getInstance().setScreen(timpaniBlockEntity.timpaniScreen));
    }

    public static void openFakePlayerScreen(FakePlayerEntity fakePlayerEntity) {
        FakePlayerScreen fakePlayerScreen = new FakePlayerScreen(ComponentUtils.translatable("ui.ywzj_midi.musician_title"), fakePlayerEntity);
        Minecraft.getInstance().tell(() -> Minecraft.getInstance().setScreen(fakePlayerScreen));
    }

    public static void openFakePlayerConductorScreen(FakePlayerEntity fakePlayerEntity) {
        ServerMidiScreen serverMidiScreen = fakePlayerConductorScreens.computeIfAbsent(
                fakePlayerEntity.getUUID(), k -> new ServerMidiScreen(ComponentUtils.translatable("ui.ywzj_midi.server_conductor"), fakePlayerEntity));
        serverMidiScreen.setConductor(fakePlayerEntity);
        Minecraft.getInstance().tell(() -> Minecraft.getInstance().setScreen(serverMidiScreen));
    }

    public static void openWaterfallScreen(WaterfallPlayer waterfallPlayer, Screen parent) {
        WaterfallScreen waterfallScreen = new WaterfallScreen(waterfallPlayer, parent, ComponentUtils.translatable("ui.ywzj_midi.waterfall"));
        Minecraft.getInstance().tell(() -> Minecraft.getInstance().setScreen(waterfallScreen));
    }

    private static boolean checkDistance(BlockPos pos, int distance) {
        Player player = Minecraft.getInstance().player;
        if (player != null) {
            if (MathUtils.distance(player.getX(), player.getY(), player.getZ(), pos.getX(), pos.getY(), pos.getZ()) > distance) {
                player.sendSystemMessage(ComponentUtils.translatable("info.ywzj_midi.warn_2"));
                return false;
            }
        }
        return true;
    }

}
