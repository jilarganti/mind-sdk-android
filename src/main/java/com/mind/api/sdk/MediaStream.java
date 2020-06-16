package com.mind.api.sdk;

import androidx.annotation.MainThread;
import org.webrtc.AudioTrack;
import org.webrtc.VideoTrack;

import java.util.HashSet;
import java.util.Set;

@MainThread
public class MediaStream {

    /**
     * @deprecated Use {@link MindSDK#createMediaStream(MediaStreamAudioSupplier, MediaStreamVideoSupplier)} instead.
     */
    @Deprecated
    public static MediaStream of(Microphone microphone, Camera camera) {
        return MindSDK.createMediaStream(microphone, camera);
    }

    private final Set<MediaStreamConsumer> consumers = new HashSet<>();

    private final MediaStreamAudioSupplier audioSupplier;
    private final MediaStreamVideoSupplier videoSupplier;

    private AudioTrack audioTrack;
    private VideoTrack videoTrack;

    private boolean audioMuted;
    private boolean videoMuted;

    private MediaStreamMode mode;

    MediaStream(MediaStreamAudioSupplier audioSupplier, MediaStreamVideoSupplier videoSupplier) {
        this.audioSupplier = audioSupplier;
        this.videoSupplier = videoSupplier;
        this.mode = MediaStreamMode.AUDIO_AND_VIDEO;
    }

    /**
     * Returns the current {@link MediaStreamMode mode} of the media stream. The mode determines a set of tracks which
     * the stream should transmit to its consumers.
     *
     * @return The current mode of the media stream.
     */
    public MediaStreamMode getMode() {
        return mode;
    }

    /**
     * Changes the {@link MediaStreamMode mode} of the media stream. The mode determines a set of tracks which the
     * stream should transmit to its consumers, i.e. it can be used to disable and enable video- or/and audio-track of
     * the stream, but it can not be used to force the stream to transmit the track which the stream has never had. The
     * mode can be changed at any time, even while the stream is being consumed.
     *
     * @param mode The mode which determines the sets of tracks which the stream should transmit to its consumers.
     */
    public void setMode(MediaStreamMode mode) {
        if (this.mode != mode) {
            this.mode = mode;
            if (consumers.size() > 0) {
                if (audioSupplier != null) {
                    if (mode.isStreamingAudio()) {
                        audioSupplier.addAudioConsumer(this);
                    } else {
                        audioSupplier.removeAudioConsumer(this);
                    }
                }
                if (videoSupplier != null) {
                    if (mode.isStreamingVideo()) {
                        videoSupplier.addVideoConsumer(this);
                    } else {
                        videoSupplier.removeVideoConsumer(this);
                    }
                }
            }
        }
    }

    public boolean isAudioMuted() {
        return audioMuted;
    }

    public void setAudioMuted(boolean audioMuted) {
        this.audioMuted = audioMuted;
        if (audioTrack != null) {
            audioTrack.setEnabled(!audioMuted);
        }
    }

    public boolean isVideoMuted() {
        return videoMuted;
    }

    public void setVideoMuted(boolean videoMuted) {
        this.videoMuted = videoMuted;
        if (videoTrack != null) {
            videoTrack.setEnabled(!videoMuted);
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

    void setAudioTrack(AudioTrack audioTrack) {
        if (this.audioTrack != audioTrack) {
            this.audioTrack = audioTrack;
            if (this.audioTrack != null) {
                this.audioTrack.setEnabled(!audioMuted);
            }
            for (MediaStreamConsumer consumer : consumers) {
                consumer.onMediaStreamChanged(this);
            }
        }
    }

    VideoTrack getVideoTrack() {
        return videoTrack;
    }

    void setVideoTrack(VideoTrack videoTrack) {
        if (this.videoTrack != videoTrack) {
            this.videoTrack = videoTrack;
            if (this.videoTrack != null) {
                this.videoTrack.setEnabled(!videoMuted);
            }
            for (MediaStreamConsumer consumer : consumers) {
                consumer.onMediaStreamChanged(this);
            }
        }
    }

    boolean isEmpty() {
        return audioTrack == null && videoTrack == null;
    }

    void acquire(MediaStreamConsumer consumer) {
        if (consumers.isEmpty()) {
            if (audioSupplier != null) {
                if (mode.isStreamingAudio()) {
                    audioSupplier.addAudioConsumer(this);
                }
            }
            if (videoSupplier != null) {
                if (mode.isStreamingVideo()) {
                    videoSupplier.addVideoConsumer(this);
                }
            }
        }
        consumers.add(consumer);
    }

    void release(MediaStreamConsumer consumer) {
        if (consumers.remove(consumer) && consumers.isEmpty()) {
            if (audioSupplier != null) {
                audioSupplier.removeAudioConsumer(this);
            }
            if (videoSupplier != null) {
                videoSupplier.removeVideoConsumer(this);
            }
        }
    }

}
