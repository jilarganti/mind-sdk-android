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

import java.util.UUID;

@MainThread
public class Microphone extends MediaStreamSupplier {

    private final Application application;
    private final PeerConnectionFactory peerConnectionFactory;

    private AudioSource audioSource;
    private AudioTrack audioTrack;

    Microphone(Application application, PeerConnectionFactory peerConnectionFactory) {
        super(true, false);
        this.application = application;
        this.peerConnectionFactory = peerConnectionFactory;
    }

    @Override
    void acquire() {
        if (application.checkPermission(Manifest.permission.RECORD_AUDIO, android.os.Process.myPid(), Process.myUid()) == PackageManager.PERMISSION_GRANTED) {
            if (audioSource == null) {
                audioSource = peerConnectionFactory.createAudioSource(new MediaConstraints());
                audioTrack = peerConnectionFactory.createAudioTrack(UUID.randomUUID().toString(), audioSource);
                fireAudioTrack(audioTrack);
            }
        }
    }

    @Override
    void release() {
        if (audioTrack != null) {
            fireAudioTrack(null);
            audioTrack.dispose();
            audioTrack = null;
            audioSource.dispose();
            audioSource = null;
        }
    }

    AudioTrack getAudioTrack() {
        return audioTrack;
    }

}
