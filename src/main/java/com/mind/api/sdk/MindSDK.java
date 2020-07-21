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

/**
 * MindSDK class is the entry point of Mind Android SDK. It contains static methods for {@link MindSDK#join(String,
 * String, ConferenceListener) joining} and {@link MindSDK#exit(Conference)} leaving} conferences, for getting {@link
 * MindSDK#getCamera() camera} and {@link MindSDK#getMicrophone() microphone}, and for {@link
 * MindSDK#createMediaStream(MediaStreamAudioSupplier, MediaStreamVideoSupplier) creating local media streams}. But
 * before you can do all this, the SDK should be initialized:
 *
 * <pre>
 * public class MyApplication extends Application {
 *
 *     &#064;Override
 *     public void onCreate() {
 *         super.onCreate();
 *         MindSDK.initialize(getApplication());
 *         // Initialization of Mind SDK is completed, now you can participate in conferences.
 *     }
 *
 * }
 * </pre>
 */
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

    /**
     * Initializes Mind Android SDK. The initialization should be completed only once before calling any other method
     * of the MindSDK class.
     */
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

    /**
     * Returns the {@link Microphone microphone} of the Android device.
     *
     * @return The microphone of the Android device.
     */
    public synchronized static Microphone getMicrophone() {
        return microphone;
    }

    /**
     * Returns the {@link Camera camera} of the Android device.
     *
     * @return The camera of the Android device.
     */
    public synchronized static Camera getCamera() {
        return camera;
    }

    /**
     * Creates {@link MediaStream local media stream} with audio and video from the specified suppliers. The `null`
     * value can be passed instead of one of the suppliers to create audio-only or video-only media stream. Even if
     * audio/video supplier wasn't `null` it doesn't mean that the result media stream would automatically contain
     * audio/video, e.g. {@link Microphone} (as a supplier of audio) and {@link Camera} (as a supplier of video) supply
     * no audio and no video, respectively, till they are acquired and after they were released.
     *
     * @param audioSupplier The audio supplier or `null` to create video-only media stream.
     * @param videoSupplier The video supplier or `null` to create audio-only media stream.
     *
     * @return The created media stream.
     */
    public synchronized static MediaStream createMediaStream(MediaStreamAudioSupplier audioSupplier, MediaStreamVideoSupplier videoSupplier) {
        if (audioSupplier == null && videoSupplier == null) {
            throw new Error("Can't create MediaStream of `" + audioSupplier + "` audio supplier and `" + videoSupplier + "` video supplier");
        }
        return new MediaStream(audioSupplier, videoSupplier);
    }

    /**
     * Joins the conference on behalf of the participant with the specified token. The third argument is a listener
     * which will be notified about all the changes in the conference. The joining is an asynchronous operation, that's
     * why this method returns a {@link CompletableFuture} that completes (on the main thread) with either a {@link
     * Conference} (if the operation succeeded) or an exception (if the operation failed).
     *
     * @param uri The URI of the conference.
     * @param token The token of the participant on behalf of whom we are joining the conference.
     * @param listener The listener that should notifications about all the changes in the conference.
     *
     * @return The completable future that completes (on the main thread) with either a {@link Conference} or an
     *         exception.
     */
    public static CompletableFuture<Conference> join(String uri, String token, ConferenceListener listener) {
        Conference conference = new Conference(uri, listener);
        return conference.join(token).thenApply(me -> conference);
    }

    /**
     * Leaves the conference if it has been {@link MindSDK#join(String, String, ConferenceListener) joined}. The
     * leaving is an idempotent synchronous operation. After the leaving the conference object itself and all other
     * objects related to the conference aren't functional.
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
