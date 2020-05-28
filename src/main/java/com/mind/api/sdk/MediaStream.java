package com.mind.api.sdk;

import androidx.annotation.MainThread;
import org.webrtc.AudioTrack;
import org.webrtc.VideoTrack;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

@MainThread
public abstract class MediaStream {

    public static MediaStream of(Microphone microphone, Camera camera) {
        MediaStream stream = new MediaStream() {

            @Override
            public void onConsumptionStarted() {
                if (microphone != null) {
                    if (getMode().isAudio()) {
                        microphone.acquire();
                        setAudioTrack(microphone.getAudioTrack());
                    }
                }
                if (camera != null) {
                    if (getMode().isVideo()) {
                        camera.acquire();
                        setVideoTrack(camera.getVideoTrack());
                    }
                }
            }

            @Override
            public void onModeChanged() {
                throw new UnsupportedOperationException();
            }

            @Override
            public void onConsumptionStopped() {
                if (microphone != null) {
                    if (getMode().isAudio()) {
                        setAudioTrack(null);
                        microphone.release();
                    }
                }
                if (camera != null) {
                    if (getMode().isVideo()) {
                        setVideoTrack(null);
                        camera.release();
                    }
                }
            }

        };
        stream.setMode(new StreamingMode(camera != null, microphone != null));
        return stream;
    }

    private final Set<MediaStreamConsumer> consumers = new HashSet<>();

    private AudioTrack audioTrack;
    private VideoTrack videoTrack;

    private StreamingMode mode;

    MediaStream() {}

    abstract void onConsumptionStarted();
    abstract void onModeChanged();
    abstract void onConsumptionStopped();

    StreamingMode getMode() {
        return mode;
    }

    void setMode(StreamingMode mode) {
        if (!Objects.equals(mode, this.mode)) {
            this.mode = mode;
            if (consumers.size() > 0) {
                onModeChanged();
            }
        }
    }

    /**
     * @deprecated There is no need to close MediaStream explicitly anymore because now it is closed automatically when the last consumer stops consuming the MediaStream.
     */
    @Deprecated
    public void close() {}

    AudioTrack getAudioTrack() {
        return audioTrack;
    }

    void setAudioTrack(AudioTrack newAudioTrack) {
        AudioTrack oldAudioTrack = audioTrack;
        if (newAudioTrack != oldAudioTrack) {
            audioTrack = newAudioTrack;
            for (MediaStreamConsumer consumer : consumers) {
                consumer.onAudioTrackReplaced(newAudioTrack, oldAudioTrack);
            }
        }
    }

    VideoTrack getVideoTrack() {
        return videoTrack;
    }

    void setVideoTrack(VideoTrack newVideoTrack) {
        VideoTrack oldVideoTrack = videoTrack;
        if (newVideoTrack != oldVideoTrack) {
            videoTrack = newVideoTrack;
            for (MediaStreamConsumer consumer : consumers) {
                consumer.onVideoTrackReplaced(newVideoTrack, oldVideoTrack);
            }
        }
    }

    boolean isEmpty() {
        return audioTrack == null && videoTrack == null;
    }

    void acquire(MediaStreamConsumer consumer) {
        if (consumers.isEmpty()) {
            onConsumptionStarted();
            consumers.add(consumer);
        }
    }

    void release(MediaStreamConsumer consumer) {
        if (consumers.remove(consumer) && consumers.isEmpty()) {
            onConsumptionStopped();
        }
    }

}
