package com.mind.api.sdk;

import android.Manifest;
import android.app.Application;
import android.content.pm.PackageManager;
import android.os.Process;
import android.support.annotation.AnyThread;
import org.webrtc.AudioSource;
import org.webrtc.AudioTrack;
import org.webrtc.MediaConstraints;
import org.webrtc.PeerConnectionFactory;

import java.util.UUID;

@AnyThread
public class Microphone {

    private final Application application;
    private final PeerConnectionFactory peerConnectionFactory;

    private AudioSource audioSource;
    private AudioTrack audioTrack;

    private int acquisitions;

    Microphone(Application application, PeerConnectionFactory peerConnectionFactory) {
        this.application = application;
        this.peerConnectionFactory = peerConnectionFactory;
    }

    synchronized void acquire() {
        if (acquisitions == 0) {
            if (application.checkPermission(Manifest.permission.RECORD_AUDIO, android.os.Process.myPid(), Process.myUid()) == PackageManager.PERMISSION_GRANTED) {
                audioSource = peerConnectionFactory.createAudioSource(new MediaConstraints());
                audioTrack = peerConnectionFactory.createAudioTrack(UUID.randomUUID().toString(), audioSource);
            }
        }
        acquisitions++;
    }

    synchronized void release() {
        if (acquisitions == 0) {
            throw new IllegalStateException(getClass().getSimpleName() + " should be acquired first");
        }
        acquisitions--;
        if (acquisitions == 0) {
            if (audioTrack != null) {
                audioTrack.dispose();
                audioTrack = null;
                audioSource.dispose();
                audioSource = null;
            }
        }
    }

    synchronized AudioTrack getAudioTrack() {
        return audioTrack;
    }

}
