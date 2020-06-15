package com.mind.api.sdk;

import android.app.Application;
import android.hardware.camera2.CameraCharacteristics;
import androidx.annotation.AnyThread;
import androidx.annotation.MainThread;
import org.webrtc.DefaultVideoDecoderFactory;
import org.webrtc.DefaultVideoEncoderFactory;
import org.webrtc.EglBase;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnection.Observer;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.audio.AudioDeviceModule;
import org.webrtc.audio.JavaAudioDeviceModule;

import java.util.Collections;

@AnyThread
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

    public static synchronized void prepare(Application application) {
        if (MindSDK.application == null) {
            MindSDK.application = application;
            audioDeviceModule = JavaAudioDeviceModule.builder(application).createAudioDeviceModule();
            eglBase = EglBase.create();
            eglBaseContext = eglBase.getEglBaseContext();
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(application).createInitializationOptions());
            peerConnectionFactory = PeerConnectionFactory.builder().setOptions(new PeerConnectionFactory.Options())
                                                                   .setAudioDeviceModule(audioDeviceModule)
                                                                   .setVideoEncoderFactory(new DefaultVideoEncoderFactory(eglBaseContext, true, true))
                                                                   .setVideoDecoderFactory(new DefaultVideoDecoderFactory(eglBaseContext)).createPeerConnectionFactory();
            microphone = new Microphone(application, peerConnectionFactory);
            camera = new Camera(application, peerConnectionFactory, eglBaseContext);
            mediaDeviceRegistry = new MediaDeviceRegistry(new Camera(application, peerConnectionFactory, eglBaseContext, CameraCharacteristics.LENS_FACING_FRONT),
                                                          new Camera(application, peerConnectionFactory, eglBaseContext, CameraCharacteristics.LENS_FACING_BACK),
                                                          microphone);

        }
    }

    public synchronized static Microphone getMicrophone() {
        return microphone;
    }

    public synchronized static Camera getCamera() {
        return camera;
    }

    @MainThread
    public synchronized static MediaStream createMediaStream(MediaStreamAudioSupplier audioSupplier, MediaStreamVideoSupplier videoSupplier) {
        return new MediaStream() {

            @Override
            public void onConsumptionStarted() {
                if (audioSupplier != null) {
                    if (getMode().isStreamingAudio()) {
                        audioSupplier.addAudioConsumer(this);
                    }
                }
                if (videoSupplier != null) {
                    if (getMode().isStreamingVideo()) {
                        videoSupplier.addVideoConsumer(this);
                    }
                }
            }

            @Override
            public void onModeChanged() {
                if (audioSupplier != null) {
                    if (getMode().isStreamingAudio()) {
                        audioSupplier.addAudioConsumer(this);
                    } else {
                        audioSupplier.removeAudioConsumer(this);
                    }
                }
                if (videoSupplier != null) {
                    if (getMode().isStreamingVideo()) {
                        videoSupplier.addVideoConsumer(this);
                    } else {
                        videoSupplier.removeVideoConsumer(this);
                    }
                }
            }

            @Override
            public void onConsumptionStopped() {
                if (audioSupplier != null) {
                    audioSupplier.removeAudioConsumer(this);
                }
                if (videoSupplier != null) {
                    videoSupplier.removeVideoConsumer(this);
                }
            }

        };
    }

    /**
     * @deprecated Use {@link #getCamera()} and {@link #getMicrophone()} directly instead.
     */
    @Deprecated
    public static synchronized MediaDeviceRegistry getMediaDeviceRegistry() {
        return mediaDeviceRegistry;
    }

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
