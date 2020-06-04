package com.mind.api.sdk;

import android.Manifest;
import android.app.Application;
import android.content.pm.PackageManager;
import android.os.Process;
import androidx.annotation.MainThread;
import org.webrtc.AudioSource;
import org.webrtc.MediaConstraints;
import org.webrtc.PeerConnectionFactory;

@MainThread
public class Microphone {

    private final Application application;
    private final PeerConnectionFactory peerConnectionFactory;

    private AudioSource audioSource;

    private int acquisitions;

    Microphone(Application application, PeerConnectionFactory peerConnectionFactory) {
        this.application = application;
        this.peerConnectionFactory = peerConnectionFactory;
    }

    void acquire() {
        if (acquisitions == 0) {
            if (application.checkPermission(Manifest.permission.RECORD_AUDIO, android.os.Process.myPid(), Process.myUid()) == PackageManager.PERMISSION_GRANTED) {
                audioSource = peerConnectionFactory.createAudioSource(new MediaConstraints());
            }
        }
        acquisitions++;
    }

    void release() {
        if (acquisitions == 0) {
            throw new IllegalStateException(getClass().getSimpleName() + " should be acquired first");
        }
        acquisitions--;
        if (acquisitions == 0) {
            if (audioSource != null) {
                audioSource.dispose();
                audioSource = null;
            }
        }
    }

    AudioSource getAudioSource() {
        return audioSource;
    }

}
