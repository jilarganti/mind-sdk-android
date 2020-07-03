package com.mind.api.sdk;

import android.app.Application;
import android.hardware.camera2.CameraCharacteristics;
import androidx.annotation.MainThread;
import java9.util.concurrent.CompletableFuture;
import org.webrtc.DefaultVideoDecoderFactory;
import org.webrtc.DefaultVideoEncoderFactory;
import org.webrtc.EglBase;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnection.Observer;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.audio.AudioDeviceModule;
import org.webrtc.audio.JavaAudioDeviceModule;

import java.util.Collections;

@MainThread
public class MindSDK {

    private static Application application;
    private static AudioDeviceModule audioDeviceModule;
    private static EglBase eglBase;
    private static EglBase.Context eglBaseContext;
    private static PeerConnectionFactory peerConnectionFactory;
    private static Microphone microphone;
    private static Camera camera;
    private static MediaDeviceRegistry mediaDeviceRegistry;

    private MindSDK() {}

    public static synchronized void initialize(Application application) {
        if (MindSDK.application == null) {
            MindSDK.application = application;
        }
        if (audioDeviceModule == null) {
            audioDeviceModule = JavaAudioDeviceModule.builder(application).createAudioDeviceModule();
        }
        if (eglBase == null) {
            eglBase = EglBase.create();
            eglBaseContext = eglBase.getEglBaseContext();
        }
        if (peerConnectionFactory == null) {
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(application).createInitializationOptions());
            peerConnectionFactory = PeerConnectionFactory.builder().setOptions(new PeerConnectionFactory.Options())
                                                                   .setAudioDeviceModule(audioDeviceModule)
                                                                   .setVideoEncoderFactory(new DefaultVideoEncoderFactory(eglBaseContext, true, true))
                                                                   .setVideoDecoderFactory(new DefaultVideoDecoderFactory(eglBaseContext)).createPeerConnectionFactory();
        }
        if (microphone == null) {
            microphone = new Microphone(application, peerConnectionFactory, false);
        }
        if (camera == null) {
            camera = new Camera(application, peerConnectionFactory, eglBaseContext);
        }
        if (mediaDeviceRegistry == null) {
            mediaDeviceRegistry = new MediaDeviceRegistry(new Camera(application, peerConnectionFactory, eglBaseContext, CameraCharacteristics.LENS_FACING_FRONT),
                                                          new Camera(application, peerConnectionFactory, eglBaseContext, CameraCharacteristics.LENS_FACING_BACK),
                                                          new Microphone(application, peerConnectionFactory, true));
        }
    }

    /**
     * @deprecated Use {@link #initialize(Application)} instead.
     */
    @Deprecated
    public static synchronized void prepare(Application application) {
        initialize(application);
    }

    public synchronized static Microphone getMicrophone() {
        return microphone;
    }

    public synchronized static Camera getCamera() {
        return camera;
    }

    public synchronized static MediaStream createMediaStream(MediaStreamAudioSupplier audioSupplier, MediaStreamVideoSupplier videoSupplier) {
        if (audioSupplier == null && videoSupplier == null) {
            throw new Error("Can't create MediaStream of `" + audioSupplier + "` audio supplier and `" + videoSupplier + "` video supplier");
        }
        return new MediaStream(audioSupplier, videoSupplier);
    }

    /**
     * Joins the conference on behalf of a participant with a given token. The third argument is a listener which will
     * be notified about all the changes in the conference. The joining is asynchronous operation which assumes
     * establishing a connection with Mind API cloud and loading the current conference state. The method returns a
     * {@link CompletableFuture} that either resolves to a {@link Conference} if joining succeed, or throws an exception
     * if joining failed. Any failure of the connection that happened after the {@link CompletableFuture} had been
     * resolved, would be recovered automatically.
     *
     * @param uri The URI of the conference.
     * @param token The token of the participant on behalf of whom we are joining the conference.
     * @param listener The listener to get notifications about all the changes in the conference.
     *
     * @return The {@link CompletableFuture} that resolves to {@link Conference}.
     */
    public static CompletableFuture<Conference> join(String uri, String token, ConferenceListener listener) {
        Conference conference = new Conference(uri, listener);
        return conference.join(token).thenApply(me -> conference);
    }

    /**
     * Leaves the conference if it has been [joined]{@link MindSDK#join(String, String, ConferenceListener)}. The
     * leaving is a synchronous idempotent operation which assumes closing all connections with the Mind API cloud and
     * freeing all allocated resources. After the leaving the conference object itself and all other objects related
     * to the conference aren't functional.
     *
     * @param conference The conference which we are leaving.
     */
    public static void exit(Conference conference) {
        conference.exit();
    }

    /**
     * @deprecated Use {@link #getCamera()} and {@link #getMicrophone()} directly instead.
     */
    @Deprecated
    public static synchronized MediaDeviceRegistry getMediaDeviceRegistry() {
        return mediaDeviceRegistry;
    }

    /**
     * @deprecated There is no need to call this method anymore.
     */
    @Deprecated
    public static synchronized void release() {
        if (MindSDK.application != null) {
            mediaDeviceRegistry = null;
            camera = null;
            microphone = null;
            peerConnectionFactory.dispose();
            peerConnectionFactory = null;
            eglBase.release();
            eglBase = null;
            audioDeviceModule.release();
            audioDeviceModule = null;
            MindSDK.application = null;
        }
    }

    static synchronized PeerConnection createPeerConnection(Observer observer) {
        PeerConnection.RTCConfiguration configuration = new PeerConnection.RTCConfiguration(Collections.emptyList());
        configuration.sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN;
        return peerConnectionFactory.createPeerConnection(configuration, observer);
    }

    static synchronized EglBase.Context getEglBaseContext() {
        return eglBaseContext;
    }

}
