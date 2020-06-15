package com.mind.api.sdk;

import android.Manifest;
import android.app.Application;
import android.content.pm.PackageManager;
import android.os.Process;
import androidx.annotation.MainThread;
import org.webrtc.AudioSource;
import org.webrtc.AudioTrack;
import org.webrtc.MediaConstraints;
import org.webrtc.PeerConnectionFactory;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@MainThread
public class Microphone implements MediaStreamAudioSupplier {

    private final Set<MediaStream> consumers = new HashSet<>();

    private final Application application;
    private final PeerConnectionFactory peerConnectionFactory;

    private AudioSource audioSource;
    private AudioTrack audioTrack;

    Microphone(Application application, PeerConnectionFactory peerConnectionFactory) {
        this.application = application;
        this.peerConnectionFactory = peerConnectionFactory;
    }

    void acquire() {
        if (application.checkPermission(Manifest.permission.RECORD_AUDIO, android.os.Process.myPid(), Process.myUid()) == PackageManager.PERMISSION_GRANTED) {
            if (audioSource == null) {
                audioSource = peerConnectionFactory.createAudioSource(new MediaConstraints());
                audioTrack = peerConnectionFactory.createAudioTrack(UUID.randomUUID().toString(), audioSource);
                fireAudioTrack(audioTrack);
            }
        }
    }

    void release() {
        if (audioTrack != null) {
            fireAudioTrack(null);
            audioTrack.dispose();
            audioTrack = null;
            audioSource.dispose();
            audioSource = null;
        }
    }

    @Override
    public void addAudioConsumer(MediaStream consumer) {
        if (consumers.isEmpty()) {
            acquire();
        }
        if (consumers.add(consumer)) {
            consumer.setAudioTrack(audioTrack);
        }
    }

    @Override
    public void removeAudioConsumer(MediaStream consumer) {
        if (consumers.remove(consumer)) {
            consumer.setAudioTrack(null);
        }
        if (consumers.isEmpty()) {
            release();
        }
    }

    private void fireAudioTrack(AudioTrack audioTrack) {
        for (MediaStream consumer : consumers) {
            consumer.setAudioTrack(audioTrack);
        }
    }

}
