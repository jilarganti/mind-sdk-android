package com.mind.api.sdk;

import androidx.annotation.UiThread;
import org.webrtc.AudioTrack;

public class Audio implements MediaStreamAudioConsumer {

    private MediaStream stream;

    @UiThread
    public Audio() {}

    /**
     * Sets {@code MediaStream} that should be used as a source of audio. The {@code null} value can be used for
     * stopping playing previously set {@code MediaStream}.
     */
    @UiThread
    public void setMediaStream(MediaStream stream) {
        if (this.stream != stream) {
            if (this.stream != null) {
                this.stream.removeAudioConsumer(this);
            }
            if (stream != null) {
                stream.addAudioConsumer(this);
            }
            this.stream = stream;
        }
    }

    @Override
    public void onAudioTrack(AudioTrack audioTrack) {}

}
