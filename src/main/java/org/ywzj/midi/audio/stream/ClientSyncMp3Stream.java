package org.ywzj.midi.audio.stream;

import org.ywzj.midi.audio.MusicPlayer;
import org.ywzj.midi.audio.sound.ClientSyncMusicSound;
import org.ywzj.midi.network.Channel;
import org.ywzj.midi.network.message.CSyncMusic;

import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.IOException;
import java.util.Arrays;

public class ClientSyncMp3Stream extends Mp3Stream {

    private final ClientSyncMusicSound soundInstance;
    private int sendOffset;

    public ClientSyncMp3Stream(ClientSyncMusicSound soundInstance) throws UnsupportedAudioFileException, IOException {
        super(soundInstance.url, 0);
        this.soundInstance = soundInstance;
    }

    @Override
    protected void syncPlayback(int offset, boolean seek) {
        if (soundInstance.isStopped()) {
            return;
        }
        if (seek) {
            sendOffset = offset;
        }
        // 按实际播放进度提前发送四包音频，避免受本地 OpenAL 预读影响。
        int packetSize = bytesPerSecond / 10;
        while (sendOffset < pcm.length && sendOffset < offset + 4 * packetSize) {
            int end = Math.min(sendOffset + packetSize, pcm.length);
            CSyncMusic message = new CSyncMusic(soundInstance.getPlayPos(),
                    getFormat().getSampleRate(), getFormat().getFrameRate(), soundInstance.musicName,
                    soundInstance.soundUuid, soundInstance.playerInstance.portable, soundInstance.deviceUuid,
                    soundInstance.playerInstance.isDeviceCarried(), Arrays.copyOfRange(pcm, sendOffset, end));
            message.seek = seek;
            Channel.CHANNEL.sendToServer(message);
            seek = false;
            sendOffset = end;
        }
    }

    @Override
    public void close() {
        MusicPlayer.MUSIC_INSTANCES.remove(soundInstance.soundUuid, soundInstance);
        soundInstance.stopThis();
        soundInstance.playerInstance.callbackSyncPlayEnd(soundInstance.soundUuid, soundInstance.isKilled());
    }

}
