package com.mind.api.sdk;

import android.Manifest;
import android.app.Application;
import android.content.pm.PackageManager;
import android.os.Process;
import android.util.Log;
import androidx.annotation.MainThread;
import java9.util.concurrent.CompletableFuture;
import org.webrtc.AudioSource;
import org.webrtc.AudioTrack;
import org.webrtc.MediaConstraints;
import org.webrtc.PeerConnectionFactory;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@MainThread
public class Microphone implements MediaStreamAudioSupplier {

    private static final String LOGGER_TAG = "MindSDK";

    private final Set<MediaStream> consumers = new HashSet<>();

    private final Application application;
    private final PeerConnectionFactory peerConnectionFactory;
    @Deprecated
    private boolean autoAcquiring = true;

    private AudioSource audioSource;
    private AudioTrack audioTrack;

    Microphone(Application application, PeerConnectionFactory peerConnectionFactory, boolean autoAcquiring) {
        this.application = application;
        this.peerConnectionFactory = peerConnectionFactory;
        this.autoAcquiring = autoAcquiring;
    }

    public CompletableFuture<Void> acquire() {
        if (audioTrack != null) {
            return CompletableFuture.completedFuture(null);
        }
        if (application.checkPermission(Manifest.permission.RECORD_AUDIO, android.os.Process.myPid(), Process.myUid()) != PackageManager.PERMISSION_GRANTED) {
            return CompletableFuture.failedFuture(new SecurityException("Can't acquire microphone: permission denied"));
        }
        audioSource = peerConnectionFactory.createAudioSource(new MediaConstraints());
        audioTrack = peerConnectionFactory.createAudioTrack(UUID.randomUUID().toString(), audioSource);
        fireAudioTrack(audioTrack);
        return CompletableFuture.completedFuture(null);
    }

    public void release() {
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
        if (autoAcquiring && consumers.isEmpty()) {
            Log.e(LOGGER_TAG, "You are using Microphone in auto-acquiring mode which is considered deprecated, instead you should switch to manual acquiring mode (call `setAutoAcquiring(false)`) and call `acquire()` and `release()` on your own");
            acquire();
        }
        if (consumers.add(consumer)) {
            consumer.onAudioTrack(audioTrack);
        }
    }

    @Override
    public void removeAudioConsumer(MediaStream consumer) {
        if (consumers.remove(consumer)) {
            consumer.onAudioTrack(null);
        }
        if (autoAcquiring && consumers.isEmpty()) {
            release();
        }
    }

    private void fireAudioTrack(AudioTrack audioTrack) {
        for (MediaStream consumer : consumers) {
            consumer.onAudioTrack(audioTrack);
        }
    }

}
