package com.mind.api.sdk;

import org.webrtc.AudioTrack;
import org.webrtc.VideoTrack;

import javax.annotation.concurrent.ThreadSafe;
import java.util.HashSet;
import java.util.Set;

@ThreadSafe
public class MediaStream {

    public static MediaStream of(Microphone microphone, Camera camera) {
        if (microphone != null) {
            microphone.acquire();
        }
        if (camera != null) {
            camera.acquire();
        }
        AudioTrack audioTrack = microphone != null ? microphone.getAudioTrack() : null;
        VideoTrack videoTrack = camera != null ? camera.getVideoTrack() : null;
        return new MediaStream(audioTrack, videoTrack) {

            @Override
            public void close() {
                super.close();
                if (microphone != null) {
                    microphone.release();
                }
                if (camera != null) {
                    camera.release();
                }
            }

        };
    }

    private Set<MediaStreamListener> listeners = new HashSet<>();

    private AudioTrack audioTrack;
    private VideoTrack videoTrack;

    MediaStream() {}

    MediaStream(AudioTrack audioTrack, VideoTrack videoTrack) {
        this.audioTrack = audioTrack;
        this.videoTrack = videoTrack;
    }

    public void close() {
        setAudioTrack(null);
        setVideoTrack(null);
    }

    synchronized AudioTrack getAudioTrack() {
        return audioTrack;
    }

    synchronized void setAudioTrack(AudioTrack newAudioTrack) {
        AudioTrack oldAudioTrack = audioTrack;
        if (newAudioTrack != oldAudioTrack) {
            audioTrack = newAudioTrack;
            for (MediaStreamListener listener : listeners) {
                listener.onAudioTrackReplaced(newAudioTrack, oldAudioTrack);
            }
        }
    }

    synchronized VideoTrack getVideoTrack() {
        return videoTrack;
    }

    synchronized void setVideoTrack(VideoTrack newVideoTrack) {
        VideoTrack oldVideoTrack = videoTrack;
        if (newVideoTrack != oldVideoTrack) {
            videoTrack = newVideoTrack;
            for (MediaStreamListener listener : listeners) {
                listener.onVideoTrackReplaced(newVideoTrack, oldVideoTrack);
            }
        }
    }

    synchronized void addListener(MediaStreamListener listener) {
        listeners.add(listener);
    }

    synchronized void removeListener(MediaStreamListener listener) {
        listeners.remove(listener);
    }

}
