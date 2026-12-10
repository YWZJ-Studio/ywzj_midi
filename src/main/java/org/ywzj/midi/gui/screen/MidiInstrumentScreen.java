package org.ywzj.midi.gui.screen;

import com.sighs.apricityui.element.Item;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.ywzj.midi.all.AllInstruments;
import org.ywzj.midi.client.resource.BaseInstrumentDisplay;
import org.ywzj.midi.client.resource.ClientAssetsManager;
import org.ywzj.midi.gui.ScreenManager;
import org.ywzj.midi.gui.waterfall.WaterfallPlayer;
import org.ywzj.midi.instrument.Instrument;
import org.ywzj.midi.instrument.receiver.MidiReceiver;
import org.ywzj.midi.pose.PoseManager;
import org.ywzj.midi.storage.MidiFiles;
import org.ywzj.midi.util.MathUtils;

import javax.sound.midi.MidiDevice;
import javax.sound.midi.MidiSystem;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;

@OnlyIn(Dist.CLIENT)
public abstract class MidiInstrumentScreen extends ConcertScreen {

    protected final Instrument instrument;
    public Vec3 pos;
    public MidiReceiver receiver;
    public int instrumentEntityId = -1;
    protected final WaterfallPlayer midiPlayer;
    protected int variantId;
    private Path selectedMidi;
    private MidiDevice.Info selectedDevice;

    public MidiInstrumentScreen(Instrument instrument, Vec3 pos, Component titleIn) {
        super("instrument", titleIn);
        this.instrument = instrument;
        this.pos = pos;
        this.midiPlayer = new WaterfallPlayer(this::refreshPlayback);
        this.receiver = instrument.receiver(Minecraft.getInstance().player, pos);
    }

    public void closeMidiReceiver() {
        if (receiver != null) {
            receiver.close();
        }
    }

    protected void publishPose(PoseManager.PlayPose pose) {
        if (pose != null) {
            pose.setInstrumentEntityId(instrumentEntityId);
        }
        PoseManager.publish(Minecraft.getInstance().player, pose);
    }

    protected void publishPose(PoseManager.PlayPose pose, Instrument instrument, List<Integer> notes) {
        if (pose != null) {
            pose.setInstrumentEntityId(instrumentEntityId);
        }
        PoseManager.publish(Minecraft.getInstance().player, pose, instrument, notes);
    }

    protected void clearPublishedPose() {
        PoseManager.PlayPose pose = new PoseManager.PlayPose();
        pose.setNotes(instrument.getInstrumentId(), List.of());
        publishPose(pose);
    }

    @Override
    protected void bind() {
        var texture = ClientAssetsManager.INSTANCE.getInstrumentDisplay(instrument.getInstrumentId())
                .map(BaseInstrumentDisplay::getSlotTexture);
        if (texture.isPresent()) {
            var artwork = append(el("showcase"), "texture", "instrument-art", "");
            artwork.setAttribute("src", texture.get().toString());
            artwork.setAttribute("blur", "true");
        } else {
            var stacks = AllInstruments.createCreativeTabStacks(instrument);
            if (!stacks.isEmpty()) {
                var model = (Item) append(el("showcase"), "item", "instrument-art", "");
                model.setAttribute("interactive", "none");
                // 带演奏工具的乐器把工具放在首位，最后一项才是乐器本体。
                model.setIngredientStack(stacks.get(stacks.size() - 1));
            }
        }
        List<Path> files = MidiFiles.getMids();
        if (!files.contains(selectedMidi)) selectedMidi = null;
        choices(el("midi"), files, ConcertScreen::filename, selectedMidi, ui("select_mid"), path -> {
            selectedMidi = path;
            updateTransport();
        });
        show("no-midi", files.isEmpty());

        List<MidiDevice.Info> devices = Arrays.asList(MidiSystem.getMidiDeviceInfo());
        if (!devices.contains(selectedDevice)) selectedDevice = devices.isEmpty() ? null : devices.get(0);
        choices(el("device"), devices, info -> info.getName() + " · " + info.getDescription(), selectedDevice,
                ui("midi_device"), info -> {
                    selectedDevice = info;
                    updateTransport();
                });
        List<Instrument.Variant> variants = List.copyOf(instrument.getAllVariants());
        Instrument.Variant selected = variants.stream().filter(v -> v.getIndex() == variantId).findFirst().orElse(null);
        choices(el("variant"), variants, v -> "raw".equals(v.getName()) ? ui("variant_default") : v.getName(),
                selected, ui("select"), v -> variantId = v == null ? 0 : v.getIndex());
        click("connect", this::toggleDevice);
        click("play", this::togglePlayback);
        click("waterfall", () -> ScreenManager.openWaterfallScreen(midiPlayer, this));
        bindProgress(midiPlayer);
        updateTransport();
    }

    private static final String[] PITCH_CLASSES = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};

    protected static String pitchLabel(int note) {
        return PITCH_CLASSES[note % 12] + (note / 12 - 1);
    }

    protected void bindTuning(int note, int min, int max, IntConsumer change) {
        show("tuning", true);
        var input = el("pitch");
        input.setAttribute("min", Integer.toString(min));
        input.setAttribute("max", Integer.toString(max));
        el("pitch-value").setTextContent(pitchLabel(note));
        range(input, note, value -> {
            change.accept(value);
            el("pitch-value").setTextContent(pitchLabel(value));
        });
    }

    private boolean connected() {
        return receiver.getMidiInputDevice() != null && receiver.getMidiInputDevice().isOpen();
    }

    private void toggleDevice() {
        String message;
        if (connected()) {
            receiver.closeDevice();
            message = "midi_disconnected";
        } else if (selectedDevice != null) {
            message = receiver.initDevice(selectedDevice) ? "connect_succeed" : "connect_failed";
        } else {
            return;
        }
        minecraft.player.sendSystemMessage(Component.translatable("info.ywzj_midi." + message));
        updateTransport();
    }

    private void togglePlayback() {
        if (midiPlayer.isPlaying()) {
            midiPlayer.stopPlay();
        } else if (!midiPlayer.isPlaybackActive() && selectedMidi != null && midiPlayer.open(selectedMidi.toFile())) {
            midiPlayer.getChannels().forEach(channel -> {
                channel.use(instrument);
                channel.volume(1);
                channel.registerReceiver(receiver);
            });
            midiPlayer.play(0);
        }
        updateTransport();
    }

    private void updateTransport() {
        el("connect").setTextContent(ui(connected() ? "disconnect" : "open_midi_device"));
        el("connect").setDisabled(!connected() && selectedDevice == null);
        el("play").setDisabled(!midiPlayer.isPlaying() && (selectedMidi == null || midiPlayer.isPlaybackActive()));
        el("play").setTextContent(ui(midiPlayer.isPlaying() ? "server_stop" : "to_play"));
    }

    private void refreshPlayback() {
        Minecraft.getInstance().execute(() -> {
            if (getLinkedDocument() != null) updateTransport();
        });
    }

    @Override
    public void tick() {
        if (!canOpen()) {
            onClose();
        } else if (getLinkedDocument() != null) {
            syncProgress(midiPlayer);
        }
    }

    public boolean canOpen() {
        if (instrument.isPortable()) {
            return true;
        }
        Player player = Minecraft.getInstance().player;
        return player != null && player.isAlive()
                && MathUtils.distance(player.getX(), player.getY(), player.getZ(), pos.x, pos.y, pos.z) <= 3;
    }

}
