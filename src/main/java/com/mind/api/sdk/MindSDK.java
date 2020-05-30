package com.mind.api.sdk;

import android.app.Application;
import android.hardware.camera2.CameraCharacteristics;
import androidx.annotation.AnyThread;
import androidx.annotation.MainThread;
import org.webrtc.AudioTrack;
import org.webrtc.DefaultVideoDecoderFactory;
import org.webrtc.DefaultVideoEncoderFactory;
import org.webrtc.EglBase;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnection.Observer;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.VideoTrack;
import org.webrtc.audio.AudioDeviceModule;
import org.webrtc.audio.JavaAudioDeviceModule;

import java.util.Collections;
import java.util.UUID;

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
    public synchronized static MediaStream createMediaStream(Microphone microphone, Camera camera) {
        MediaStream stream = new MediaStream() {

            @Override
            public void onConsumptionStarted() {
                if (microphone != null) {
                    if (getMode().isStreamingAudio()) {
                        microphone.acquire();
                        setAudioTrack(peerConnectionFactory.createAudioTrack(UUID.randomUUID().toString(), microphone.getAudioSource()));
                    }
                }
                if (camera != null) {
                    if (getMode().isStreamingVideo()) {
                        camera.acquire();
                        setVideoTrack(peerConnectionFactory.createVideoTrack(UUID.randomUUID().toString(), camera.getVideoSource()));
                    }
                }
            }

            @Override
            public void onModeChanged() {
                if (microphone != null) {
                    if (getMode().isStreamingAudio()) {
                        if (getAudioTrack() == null) {
                            microphone.acquire();
                            setAudioTrack(peerConnectionFactory.createAudioTrack(UUID.randomUUID().toString(), microphone.getAudioSource()));
                        }
                    } else {
                        AudioTrack audioTrack = getAudioTrack();
                        if (audioTrack != null) {
                            setAudioTrack(null);
                            audioTrack.dispose();
                            microphone.release();
                        }
                    }
                }
                if (camera != null) {
                    if (getMode().isStreamingVideo()) {
                        if (getVideoTrack() == null) {
                            camera.acquire();
                            setVideoTrack(peerConnectionFactory.createVideoTrack(UUID.randomUUID().toString(), camera.getVideoSource()));
                        }
                    } else {
                        VideoTrack videoTrack = getVideoTrack();
                        if (videoTrack != null) {
                            setVideoTrack(null);
                            videoTrack.dispose();
                            camera.release();
                        }
                    }
                }
            }

            @Override
            public void onConsumptionStopped() {
                if (microphone != null) {
                    AudioTrack audioTrack = getAudioTrack();
                    if (audioTrack != null) {
                        setAudioTrack(null);
                        audioTrack.dispose();
                        microphone.release();
                    }
                }
                if (camera != null) {
                    VideoTrack videoTrack = getVideoTrack();
                    if (videoTrack != null) {
                        setVideoTrack(null);
                        videoTrack.dispose();
                        camera.release();
                    }
                }
            }

        };
        stream.setMode(MediaStreamMode.of(microphone != null, camera != null));
        return stream;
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
