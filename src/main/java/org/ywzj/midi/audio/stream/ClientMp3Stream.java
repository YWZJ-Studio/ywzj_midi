package org.ywzj.midi.audio.stream;

import org.ywzj.midi.audio.MusicPlayer;
import org.ywzj.midi.audio.sound.ClientNetMusicSound;
import org.ywzj.midi.network.Channel;
import org.ywzj.midi.network.message.CPlayMusic;

import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.IOException;

public class ClientMp3Stream extends Mp3Stream {

    private final ClientNetMusicSound soundInstance;
    private int nextSync;

    public ClientMp3Stream(ClientNetMusicSound soundInstance) throws UnsupportedAudioFileException, IOException {
        super(soundInstance.url, soundInstance.readOffset);
        this.soundInstance = soundInstance;
    }

    @Override
    protected void syncPlayback(int offset, boolean seek) {
        if (!soundInstance.isHost || soundInstance.isStopped() || (!seek && offset < nextSync)) {
            return;
        }
        CPlayMusic message = new CPlayMusic(soundInstance.getPlayPos(), offset,
                soundInstance.url.toString(), soundInstance.musicName, soundInstance.soundUuid,
                soundInstance.playerInstance.portable, soundInstance.deviceUuid,
                soundInstance.playerInstance.isDeviceCarried());
        message.seek = seek;
        Channel.CHANNEL.sendToServer(message);
        nextSync = offset + bytesPerSecond;
    }

    @Override
    public void close() {
        soundInstance.stop();
        MusicPlayer.MUSIC_INSTANCES.remove(soundInstance.soundUuid, soundInstance);
        if (soundInstance.isHost) {
            soundInstance.playerInstance.callbackSyncPlayEnd(soundInstance.soundUuid, soundInstance.isKilled());
        }
    }

}
