package com.mind.api.sdk;

import android.support.annotation.AnyThread;
import org.webrtc.AudioSource;
import org.webrtc.AudioTrack;
import org.webrtc.MediaConstraints;
import org.webrtc.PeerConnectionFactory;

import java.util.UUID;

@AnyThread
public class Microphone {

    private final PeerConnectionFactory peerConnectionFactory;

    private AudioSource audioSource;
    private AudioTrack audioTrack;

    private boolean muted;

    private int acquisitions;

    Microphone(PeerConnectionFactory peerConnectionFactory) {
        this.peerConnectionFactory = peerConnectionFactory;
    }

    /**
     * @deprecated Use {@link Me#setMediaStream(MediaStream)} instead.
     */
    @Deprecated
    public synchronized void setMuted(boolean muted) {
        this.muted = muted;
        if (acquisitions > 0) {
            audioTrack.setEnabled(!muted);
        }
    }

    synchronized void acquire() {
        if (acquisitions == 0) {
            audioSource = peerConnectionFactory.createAudioSource(new MediaConstraints());
            audioTrack = peerConnectionFactory.createAudioTrack(UUID.randomUUID().toString(), audioSource);
            audioTrack.setEnabled(!muted);
        }
        acquisitions++;
    }

    synchronized void release() {
        if (acquisitions == 0) {
            throw new IllegalStateException(getClass().getSimpleName() + " should be acquired first");
        }
        acquisitions--;
        if (acquisitions == 0) {
            audioTrack.dispose();
            audioSource.dispose();
        }
    }

    synchronized AudioTrack getAudioTrack() {
        if (audioTrack == null) {
            throw new IllegalStateException(getClass().getSimpleName() + " should be acquired first");
        }
        return audioTrack;
    }

}
