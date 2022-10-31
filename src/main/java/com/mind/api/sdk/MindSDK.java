package com.mind.api.sdk;

import android.app.Application;
import android.util.Log;
import androidx.annotation.MainThread;
import java9.util.concurrent.CompletableFuture;
import org.webrtc.DataChannel;
import org.webrtc.EglBase;
import org.webrtc.IceCandidate;
import org.webrtc.MediaConstraints;
import org.webrtc.MediaStreamTrack;
import org.webrtc.PeerConnection.Observer;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.RTCStatsCollectorCallback;
import org.webrtc.RtpReceiver;
import org.webrtc.RtpTransceiver;
import org.webrtc.SdpObserver;
import org.webrtc.SessionDescription;
import org.webrtc.SoftwareVideoDecoderFactory;
import org.webrtc.SoftwareVideoEncoderFactory;
import org.webrtc.VideoCodecInfo;
import org.webrtc.audio.AudioDeviceModule;
import org.webrtc.audio.JavaAudioDeviceModule;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * MindSDK class is the entry point of Mind Android SDK. It contains static methods for {@link MindSDK#join2(String,
 * String, SessionListener) joining} and {@link MindSDK#exit2(Session) leaving} conferences, for getting {@link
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
 *         MindSDK.initialize(this);
 *         // Initialization of Mind SDK is completed, now you can participate in conferences.
 *     }
 *
 * }
 * </pre>
 */
@MainThread
public class MindSDK {

    /**
     * @deprecated This map should be removed in the Mind Android SDK 5.0.0
     */
    @Deprecated
    private static final Map<Conference, Session> sessions = new HashMap<>();

    private static Application application;
    private static AudioDeviceModule audioDeviceModule;
    private static EglBase eglBase;
    private static EglBase.Context eglBaseContext;
    private static PeerConnectionFactory peerConnectionFactory;
    private static Microphone microphone;
    private static Camera camera;

    private MindSDK() {}

    /**
     * Initializes Mind Android SDK. The initialization should be completed only once before calling any other method
     * of the MindSDK class.
     */
    public static void initialize(Application application) {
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
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(application).setFieldTrials("WebRTC-LegacySimulcastLayerLimit/Disabled/WebRTC-FlexFEC-03-Advertised/Disabled/WebRTC-FlexFEC-03/Disabled/").createInitializationOptions());
            peerConnectionFactory = PeerConnectionFactory.builder().setOptions(new PeerConnectionFactory.Options())
                                                                   .setAudioDeviceModule(audioDeviceModule)
                                                                   .setVideoEncoderFactory(new SoftwareVideoEncoderFactory() {

                                                                       @Override
                                                                       public VideoCodecInfo[] getSupportedCodecs() {
                                                                           return new VideoCodecInfo[]{ new VideoCodecInfo("VP8", new HashMap<>()) };
                                                                       }

                                                                   })
                                                                   .setVideoDecoderFactory(new SoftwareVideoDecoderFactory() {

                                                                       @Override
                                                                       public VideoCodecInfo[] getSupportedCodecs() {
                                                                           return new VideoCodecInfo[]{ new VideoCodecInfo("VP8", new HashMap<>()) };
                                                                       }

                                                                   }).createPeerConnectionFactory();
        }
        if (microphone == null) {
            microphone = new Microphone(application, peerConnectionFactory);
        }
        if (camera == null) {
            camera = new Camera(application, peerConnectionFactory, eglBaseContext);
        }
    }

    /**
     * Returns the {@link Microphone microphone} of the Android device.
     *
     * @return The microphone of the Android device.
     */
    public static Microphone getMicrophone() {
        return microphone;
    }

    /**
     * Returns the {@link Camera camera} of the Android device.
     *
     * @return The camera of the Android device.
     */
    public static Camera getCamera() {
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
    public static MediaStream createMediaStream(MediaStreamAudioSupplier audioSupplier, MediaStreamVideoSupplier videoSupplier) {
        if (audioSupplier == null && videoSupplier == null) {
            throw new IllegalArgumentException("Can't create MediaStream of `" + audioSupplier + "` audio supplier and `" + videoSupplier + "` video supplier");
        }
        return new MediaStream("local", audioSupplier, videoSupplier);
    }

    /**
     * Establishes a participation session (aka joins the conference) on behalf of the participant with the specified
     * token. The third argument is a listener which will be notified about all the changes in the conference. The
     * establishment is an asynchronous operation, that's why this method returns a {@link CompletableFuture} that
     * completes (on the main thread) with either a {@link Session participation session} (if the operation succeeded)
     * or an exception (if the operation failed).
     *
     * @param uri The URI of the conference.
     * @param token The token of the participant on behalf of whom we are joining the conference.
     * @param listener The listener that should notifications about all the changes in the conference.
     *
     * @return The completable future that completes (on the main thread) with either a participation session or an
     *         exception.
     */
    public static CompletableFuture<Session> join2(String uri, String token, SessionListener listener) {
        if (listener == null) {
            listener = new SessionListener(){};
        }
        SessionListener sessionListener = listener;
        ConferenceListener conferenceListener = new ConferenceListener() {

            @Override
            public void onConferenceNameChanged(Conference conference) {
                sessionListener.onConferenceNameChanged(conference);
            }

            @Override
            public void onConferenceRecordingStarted(Conference conference) {
                sessionListener.onConferenceRecordingStarted(conference);
            }

            @Override
            public void onConferenceRecordingStopped(Conference conference) {
                sessionListener.onConferenceRecordingStopped(conference);
            }

            @Override
            public void onConferenceEnded(Conference conference) {
                sessionListener.onConferenceEnded(conference);
            }

            @Override
            public void onParticipantJoined(Participant participant) {
                sessionListener.onParticipantJoined(participant);
            }

            @Override
            public void onParticipantExited(Participant participant) {
                sessionListener.onParticipantExited(participant);
            }

            @Override
            public void onParticipantNameChanged(Participant participant) {
                sessionListener.onParticipantNameChanged(participant);
            }

            @Override
            public void onParticipantPriorityChanged(Participant participant) {
                sessionListener.onParticipantPriorityChanged(participant);
            }

            @Override
            public void onParticipantRoleChanged(Participant participant) {
                sessionListener.onParticipantRoleChanged(participant);
            }

            @Override
            public void onParticipantMediaChanged(Participant participant) {
                sessionListener.onParticipantMediaChanged(participant);
            }

            @Override
            public void onParticipantSecondaryMediaChanged(Participant participant) {
                sessionListener.onParticipantSecondaryMediaChanged(participant);
            }

            @Override
            public void onMeExpelled(Me me) {
                sessionListener.onMeExpelled(me);
            }

            @Override
            public void onMeNameChanged(Me me) {
                sessionListener.onMeNameChanged(me);
            }

            @Override
            public void onMePriorityChanged(Me me) {
                sessionListener.onMePriorityChanged(me);
            }

            @Override
            public void onMeRoleChanged(Me me) {
                sessionListener.onMeRoleChanged(me);
            }

            @Override
            public void onMeReceivedMessageFromApplication(Me me, String message) {
                sessionListener.onMeReceivedMessageFromApplication(me, message);
            }

            @Override
            public void onMeReceivedMessageFromParticipant(Me me, String message, Participant participant) {
                sessionListener.onMeReceivedMessageFromParticipant(me, message, participant);
            }

        };
        if (uri == null || !uri.matches("^https?://[^/]+/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/?$")) {
            throw new IllegalArgumentException("Conference URI is malformed");
        }
        Session session = new Session(uri, token, conferenceListener);
        return session.open().thenApply(conference -> {
            sessions.put(conference, session);
            return session;
        });
    }

    /**
     * @deprecated Use {@link #join2(String, String, SessionListener)} instead.
     */
    @Deprecated
    public static CompletableFuture<Conference> join(String uri, String token, ConferenceListener listener) {
        Log.w("MindSDK", MindSDK.class.getSimpleName() + ".join(String, String, ConferenceListener) is deprecated and will be removed in the Mind Android SDK 5.0.0");
        if (uri == null || !uri.matches("^https?://[^/]+/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/?$")) {
            throw new IllegalArgumentException("Conference URI is malformed");
        }
        Session session = new Session(uri, token, listener != null ? listener : new ConferenceListener(){});
        return session.open().thenApply(conference -> {
            sessions.put(conference, session);
            return conference;
        });
    }

    /**
     * Terminates an {@link MindSDK#join2(String, String, SessionListener) established participation session} (aka
     * leaves the conference). The termination is an idempotent synchronous operation. The session object itself and
     * all other objects related to the session are not functional after the leaving.
     *
     * @param session The participation session which should be terminated.
     */
    public static void exit2(Session session) {
        if (session != null) {
            sessions.remove(session.getConference());
            session.close();
        }
    }

    /**
     * @deprecated Use {@link #exit2(Session)} instead.
     */
    @Deprecated
    public static void exit(Conference conference) {
        Log.w("MindSDK", MindSDK.class.getSimpleName() + ".exit(Conference) is deprecated and will be removed in the Mind Android SDK 5.0.0");
        Session session = sessions.remove(conference);
        if (session != null) {
            session.close();
        }
    }

    static EglBase.Context getEglBaseContext() {
        return eglBaseContext;
    }

    public static class PeerConnection implements Observer {

        private final org.webrtc.PeerConnection pc;

        public PeerConnection() {
            org.webrtc.PeerConnection.RTCConfiguration configuration = new org.webrtc.PeerConnection.RTCConfiguration(Collections.emptyList());
            configuration.sdpSemantics = org.webrtc.PeerConnection.SdpSemantics.UNIFIED_PLAN;
            this.pc = peerConnectionFactory.createPeerConnection(configuration, this);
        }

        public SessionDescription getLocalDescription() {
            return pc.getLocalDescription();
        }

        public SessionDescription getRemoteDescription() {
            return pc.getRemoteDescription();
        }

        public DataChannel createDataChannel(String label, DataChannel.Init init, DataChannel.Observer observer) {
            DataChannel dataChannel = pc.createDataChannel(label, init);
            dataChannel.registerObserver(observer);
            return dataChannel;
        }

        public void createOffer(SdpObserver observer, MediaConstraints constraints) {
            pc.createOffer(observer, constraints);
        }

        public void createAnswer(SdpObserver observer, MediaConstraints constraints) {
            pc.createAnswer(observer, constraints);
        }

        public void setLocalDescription(SdpObserver observer, SessionDescription sdp) {
            pc.setLocalDescription(observer, sdp);
        }

        public void setRemoteDescription(SdpObserver observer, SessionDescription sdp) {
            pc.setRemoteDescription(observer, sdp);
        }

        public boolean addIceCandidate(IceCandidate candidate) {
            return pc.addIceCandidate(candidate);
        }

        public boolean removeIceCandidates(IceCandidate[] candidates) {
            return pc.removeIceCandidates(candidates);
        }

        public List<RtpTransceiver> getTransceivers() {
            return pc.getTransceivers();
        }

        public RtpTransceiver addTransceiver(MediaStreamTrack track) {
            return pc.addTransceiver(track);
        }

        public RtpTransceiver addTransceiver(MediaStreamTrack track, RtpTransceiver.RtpTransceiverInit init) {
            return pc.addTransceiver(track, init);
        }

        public RtpTransceiver addTransceiver(MediaStreamTrack.MediaType mediaType) {
            return pc.addTransceiver(mediaType);
        }

        public RtpTransceiver addTransceiver(MediaStreamTrack.MediaType mediaType, RtpTransceiver.RtpTransceiverInit init) {
            return pc.addTransceiver(mediaType, init);
        }

        public void getStats(RTCStatsCollectorCallback callback) {
            pc.getStats(callback);
        }

        public org.webrtc.PeerConnection.SignalingState signalingState() {
            return pc.signalingState();
        }

        public org.webrtc.PeerConnection.IceConnectionState iceConnectionState() {
            return pc.iceConnectionState();
        }

        public org.webrtc.PeerConnection.PeerConnectionState connectionState() {
            return pc.connectionState();
        }

        public org.webrtc.PeerConnection.IceGatheringState iceGatheringState() {
            return pc.iceGatheringState();
        }

        public void close() {
            pc.close();
        }

        public void dispose() {
            pc.dispose();
        }

        @Override
        public void onSignalingChange(org.webrtc.PeerConnection.SignalingState signalingState) {}

        @Override
        public void onIceConnectionChange(org.webrtc.PeerConnection.IceConnectionState iceConnectionState) {}

        @Override
        public void onIceConnectionReceivingChange(boolean receiving) {}

        @Override
        public void onIceGatheringChange(org.webrtc.PeerConnection.IceGatheringState iceGatheringState) {}

        @Override
        public void onIceCandidate(IceCandidate iceCandidate) {}

        @Override
        public void onIceCandidatesRemoved(IceCandidate[] iceCandidates) {}

        @Override
        public void onAddStream(org.webrtc.MediaStream mediaStream) {}

        @Override
        public void onRemoveStream(org.webrtc.MediaStream mediaStream) {}

        @Override
        public void onDataChannel(DataChannel dataChannel) {}

        @Override
        public void onRenegotiationNeeded() {}

        @Override
        public void onAddTrack(RtpReceiver rtpReceiver, org.webrtc.MediaStream[] mediaStreams) {}

    }

}
