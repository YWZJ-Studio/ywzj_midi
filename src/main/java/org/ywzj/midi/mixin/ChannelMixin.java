package org.ywzj.midi.mixin;

import com.mojang.blaze3d.audio.Channel;
import net.minecraft.client.sounds.AudioStream;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.ywzj.midi.audio.stream.Mp3Stream;

@Mixin(Channel.class)
public abstract class ChannelMixin {

    @Shadow private AudioStream stream;
    @Shadow @Final private int source;
    @Shadow protected abstract int removeProcessedBuffers();

    @Inject(method = "updateStream", at = @At("HEAD"))
    private void ywzjMidi$updatePlayback(CallbackInfo ci) {
        if (!(stream instanceof Mp3Stream mp3)) {
            return;
        }
        int state = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE);
        if (state == AL10.AL_STOPPED || !mp3.updatePlayback(AL10.alGetSourcei(source, AL10.AL_BUFFERS_QUEUED), AL10.alGetSourcei(source, AL11.AL_BYTE_OFFSET))) {
            return;
        }
        // 跳转时在音频线程清空旧缓冲，保留当前音频流，避免触发自动切歌。
        Channel channel = (Channel) (Object) this;
        channel.stop();
        removeProcessedBuffers();
        channel.attachBufferStream(mp3);
        channel.play();
        if (state == AL10.AL_PAUSED) {
            channel.pause();
        }
    }

}
