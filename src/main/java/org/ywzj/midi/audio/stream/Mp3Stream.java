package org.ywzj.midi.audio.stream;

import javazoom.spi.mpeg.sampled.file.MpegAudioFileReader;
import net.minecraft.client.sounds.AudioStream;
import org.lwjgl.BufferUtils;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.IOException;
import java.net.URL;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicInteger;

public abstract class Mp3Stream implements AudioStream {

    protected final byte[] pcm;
    protected final int bytesPerSecond;
    private final AudioFormat format;
    private final AtomicInteger pendingSeek = new AtomicInteger(-1);
    private volatile int position;
    private int readOffset;
    private int bufferSize;
    private int lastBufferSize;

    protected Mp3Stream(URL url, int start) throws UnsupportedAudioFileException, IOException {
        try (AudioInputStream input = new MpegAudioFileReader().getAudioInputStream(url)) {
            float rate = input.getFormat().getSampleRate();
            AudioFormat decoded = new AudioFormat(rate, 16, input.getFormat().getChannels(), true, false);
            format = new AudioFormat(rate, 16, 1, true, false);
            try (AudioInputStream samples = AudioSystem.getAudioInputStream(decoded, input);
                 AudioInputStream mono = AudioSystem.getAudioInputStream(format, samples)) {
                pcm = mono.readAllBytes();
            }
        }
        bytesPerSecond = (int) format.getSampleRate() * format.getFrameSize();
        readOffset = position = frameOffset(start);
    }

    @Override
    public AudioFormat getFormat() {
        return format;
    }

    public long getDurationMillis() {
        return pcm.length * 1000L / bytesPerSecond;
    }

    public long getPositionMillis() {
        int target = pendingSeek.get();
        return (target >= 0 ? target : position) * 1000L / bytesPerSecond;
    }

    public void requestSeek(int value) {
        requestOffset((int) (pcm.length * (long) Math.max(0, Math.min(value, 10000)) / 10000));
    }

    public void requestOffset(int offset) {
        pendingSeek.set(frameOffset(offset));
    }

    private int frameOffset(int offset) {
        int clamped = Math.max(0, Math.min(offset, pcm.length));
        return clamped - clamped % format.getFrameSize();
    }

    @Override
    public ByteBuffer read(int size) {
        if (readOffset >= pcm.length) {
            return null;
        }
        bufferSize = size;
        lastBufferSize = Math.min(size, pcm.length - readOffset);
        ByteBuffer buffer = BufferUtils.createByteBuffer(lastBufferSize);
        buffer.put(pcm, readOffset, lastBufferSize);
        readOffset += lastBufferSize;
        return buffer.flip();
    }

    // OpenAL 从队首计算播放偏移，已播放但尚未出队的缓冲区也计入其中。
    public boolean updatePlayback(int queued, int byteOffset) {
        int target = pendingSeek.getAndSet(-1);
        if (target >= 0) {
            readOffset = position = target;
        } else if (queued > 0) {
            int head = readOffset - lastBufferSize - (queued - 1) * bufferSize;
            position = Math.max(position, Math.min(readOffset, head + byteOffset));
        }
        syncPlayback(position, target >= 0);
        return target >= 0;
    }

    protected abstract void syncPlayback(int offset, boolean seek);

}
