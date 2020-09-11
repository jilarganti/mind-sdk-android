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

/**
 * Microphone class is used for representing the microphone of the Android device. The instance of Microphone class
 * that represent the built-in microphone can be got with {@link MindSDK#getMicrophone() getMicrophone} method of
 * {@link MindSDK} class. Microphone class implements {@link MediaStreamAudioSupplier} interface, so it can be used as
 * a source of audio for local {@link MediaStream}.
 *
 * <pre>
 * Microphone microphone = MindSDK.getMicrophone();
 * MediaStream myStream = MindSDK.createMediaStream(microphone, null);
 * me.setMediaStream(myStream);
 * microphone.acquire().exceptionally((exception) -> {
 *     Log.e("MyApplication", "Microphone can't be acquired", exception);
 *     return null;
 * });
 * </pre>
 */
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

    /**
     * Starts microphone recording. This is an asynchronous operation which assumes acquiring the underlying microphone
     * device and distributing microphone's audio among all {@link MediaStream consumers}. This method returns a {@link
     * CompletableFuture} that completes (on the main thread) with either no value (if the microphone recording starts
     * successfully) or an exception (if there is no permission to access the microphone or if the microphone was
     * unplugged). If the microphone recording has been already started, this method returns already completed {@link
     * CompletableFuture}.
     *
     * @return The completable future that completes (on the main thread) with either no value or an exception.
     */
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

    /**
     * Stops microphone recording. This is a synchronous operation which assumes revoking the previously distributed
     * microphone's audio and releasing the underlying microphone device. The stopping is idempotent: the method does
     * nothing if the microphone is not acquired.
     */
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
