package org.ywzj.midi.audio.stream;

import net.minecraft.client.sounds.AudioStream;
import org.lwjgl.BufferUtils;
import org.ywzj.midi.audio.sound.ClientBufferMusicSound;

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public class ClientBufferStream implements AudioStream {

    private final ClientBufferMusicSound soundInstance;
    private final AudioFormat audioFormat;
    private final Queue<byte[]> packets = new ConcurrentLinkedQueue<>();
    private int missedPackets;

    public ClientBufferStream(ClientBufferMusicSound soundInstance, float sampleRate, float frameRate) {
        audioFormat = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, sampleRate, 16,
                1, 2, frameRate, false);
        this.soundInstance = soundInstance;
    }

    public void writeBytes(byte[] bytes) {
        packets.add(bytes);
    }

    @Override
    public AudioFormat getFormat() {
        return audioFormat;
    }

    @Override
    public ByteBuffer read(int size) {
        // 每个缓冲区只放一包音频，减少跳转后的播放延迟。
        byte[] packet = packets.poll();
        if (packet == null) {
            if (++missedPackets >= 100) {
                soundInstance.stop();
            }
            return BufferUtils.createByteBuffer(size / 10);
        }
        missedPackets = 0;
        return BufferUtils.createByteBuffer(packet.length).put(packet).flip();
    }

    @Override
    public void close() {
        soundInstance.stop();
    }

}
