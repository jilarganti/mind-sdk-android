package com.mind.api.sdk;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

import android.content.Context;
import android.util.Log;
import android.webkit.URLUtil;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnection.IceConnectionState;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.MediaStream;
import org.webrtc.MediaConstraints;
import org.webrtc.DataChannel;
import org.webrtc.RtpReceiver;
import org.webrtc.RtpTransceiver;
import org.webrtc.SdpObserver;
import org.webrtc.IceCandidate;
import org.webrtc.SoftwareVideoDecoderFactory;
import org.webrtc.SoftwareVideoEncoderFactory;
import org.webrtc.StatsReport;
import org.webrtc.SessionDescription;
import org.webrtc.SessionDescription.Type;
import org.webrtc.StatsObserver;
import org.webrtc.AudioSource;
import org.webrtc.AudioTrack;
import org.webrtc.Camera1Enumerator;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.VideoSource;
import org.webrtc.VideoTrack;
import org.webrtc.VideoCapturer;
import org.webrtc.RendererCommon;
import org.webrtc.EglBase;
import org.webrtc.RtpSender;

import javax.net.ssl.HttpsURLConnection;

import io.reactivex.Observable;

import static com.mind.api.sdk.HttpHepler.doPost;

public class Connection
{
    public enum PubSubPattern
    {
        UNDEFINED, PUBLISH, SUBSCRIBE
    }

    public enum State
    {
        IDLE, CONNECTING, CONNECTING_FAILED, RUNNING, RUNNING_FAILED
    }

    public enum Error
    {
        NONE, INIT_AUDIO_TRACK, INIT_VIDEO_TRACK, CREATE_PEERCONNECTION, NETWORK_ISNT_AVAILABLE, URI_SERVER_DOESNT_ANSWER, URI_SERVER_REJECTED_HANDSHAKE
    }

    public interface StateChangeCallback
    {
        public void stateChanged(long id, State state, Error error);
    }

    private static final String CLASS_TAG = "mind.Connection";
    private static final String VIDEO_CODEC_VP8 = "V" + "P8";
    private static final String VIDEO_CODEC_VP9 = "VP9";
    private static final String VIDEO_CODEC_H264 = "H264";
    private static final String AUDIO_CODEC_OPUS = "opus";
    private static final String AUDIO_CODEC_ISAC = "ISAC";
    private static final String VIDEO_CODEC_PARAM_START_BITRATE = "x-google-start-bitrate";
    private static final String AUDIO_CODEC_PARAM_BITRATE = "maxaveragebitrate";
    private static final String AUDIO_ECHO_CANCELLATION_CONSTRAINT = "googEchoCancellation";
    private static final String AUDIO_AUTO_GAIN_CONTROL_CONSTRAINT = "googAutoGainControl";
    private static final String AUDIO_HIGH_PASS_FILTER_CONSTRAINT = "googHighpassFilter";
    private static final String AUDIO_NOISE_SUPPRESSION_CONSTRAINT = "googNoiseSuppression";
    private static final String AUDIO_LEVEL_CONTROL_CONSTRAINT = "levelControl";
    private static final String DTLS_SRTP_KEY_AGREEMENT_CONSTRAINT = "DtlsSrtpKeyAgreement";
    private static final int RECEIVE_TIMEOUT = 30 * 1000;
    private static final int CONNECTION_TIMEOUT = 10 * 1000;

    private static final AtomicLong idCounter = new AtomicLong(0);
    private static final ScheduledExecutorService peerConnectionExecutor = Executors.newSingleThreadScheduledExecutor();
    private static final ScheduledExecutorService stateAndStatisticsCallbacksExecutor = Executors.newSingleThreadScheduledExecutor();
    private static final AtomicBoolean androidContextInitialized = new AtomicBoolean(false);

    private static EglBase rootEglBase;
    private static PeerConnectionFactory peerConnectionFactory;

    private Context context;
    private final long id = idCounter.incrementAndGet();
    private String INSTANCE_TAG = CLASS_TAG;
    private boolean audioEnabled = true, videoEnabled = true;
    private boolean audioMuted = false, videoMuted = false;
    private String serverUrl;
    private String token;
    private PubSubPattern pattern = PubSubPattern.UNDEFINED;
    private State state = State.IDLE;
    private PeerConnection.IceGatheringState iceGatheringState = null;
    private IceConnectionState iceConnectionState = null;
    private PeerConnection.SignalingState signalingState = null;
    private PeerConnection peerConnection;
    private StateChangeCallback stateChangeCallback;
    private final PCObserver pcObserver = new PCObserver();
    private final SDPObserver sdpObserver = new SDPObserver();
    private SessionDescription localSdp;
    private boolean localSdpFlag = false;
    private SessionDescription remoteSdp;
    private boolean remoteSdpFlag = false;
    private List<IceCandidate> localCandidates = new ArrayList<>();
    private List<IceCandidate> remoteCandidates = new ArrayList<>();
    private AudioSource audioSource;
    private AudioTrack localAudioTrack;
    private VideoCapturer videoCapturer;
    private VideoSource videoSource;
    private MediaStream localMediaStream;
    private VideoTrack localVideoTrack;
    private MediaStream remoteMediaStream;
    private VideoTrack remoteVideoTrack;
    private RtpSender localVideoSender;
    private MediaConstraints pcConstraints;
    private MediaConstraints audioConstraints;
    private final List<PeerConnection.IceServer> iceServers = new ArrayList<>();
    private MediaConstraints sdpMediaConstraints;
    private boolean isStopped = false;
    private ConferenceLayout layout;

    private static void initializeAndroidContext(final Context context)
    {
        Log.d(CLASS_TAG, "API initializeAndroidContext: " + context);
        if (!androidContextInitialized.getAndSet(true))
        {
            rootEglBase = EglBase.create();
            PeerConnectionFactory.InitializationOptions options = PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions();
            PeerConnectionFactory.initialize(options);
            PeerConnectionFactory.Options peerConnectionOptions = new PeerConnectionFactory.Options();
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions());
            peerConnectionFactory = PeerConnectionFactory.builder().setOptions(peerConnectionOptions).setVideoEncoderFactory(new SoftwareVideoEncoderFactory()).setVideoDecoderFactory(new SoftwareVideoDecoderFactory()).createPeerConnectionFactory();
            Log.d(CLASS_TAG, "API initializeAndroidContextInternal: PeerConnection factory created");
        }
    }

    public Connection(Context context)
    {
        INSTANCE_TAG += "." + id;
        Log.d(INSTANCE_TAG, "Constructor");
        this.context = context;
        synchronized (Connection.class)
        {
            initializeAndroidContext(context);
        }
//        iceServers.add(new PeerConnection.IceServer("stun:stun.l.google.com:19302"));
    }

    public long getId()
    {
        Log.d(INSTANCE_TAG, "API getId: returns " + id);
        return id;
    }

    VideoCapturer getVideoCapturer()
    {
        return videoCapturer;
    }

    synchronized void setVideoCapture(VideoCapturer videoCapturer)
    {
        this.videoCapturer = videoCapturer;
    }

    public synchronized void enableAudioVideo(StreamingMode mode)
    {
        Log.d(INSTANCE_TAG, "API enableAudioVideo: " + mode.isAudio() + ", " + mode.isVideo());
        boolean wasChanges = (audioEnabled != mode.isAudio() || videoEnabled != mode.isVideo());
        audioEnabled = mode.isAudio();
        videoEnabled = mode.isVideo();
        if (wasChanges && pattern != PubSubPattern.UNDEFINED)
        {
            Log.w(INSTANCE_TAG, "API enableAudioVideo: restart connection to change the enabling for media");
        }
    }

    public synchronized boolean audioEnabled()
    {
        Log.d(INSTANCE_TAG, "API audioEnabled: returns " + audioEnabled);
        return audioEnabled;
    }

    public synchronized boolean videoEnabled()
    {
        Log.d(INSTANCE_TAG, "API videoEnabled: returns " + videoEnabled);
        return videoEnabled;
    }

    public synchronized void muteAudioVideo(boolean audio, boolean video)
    {
        Log.d(INSTANCE_TAG, "API muteAudioVideo: " + audio + ", " + video);
        audioMuted = audio;
        videoMuted = video;
        if (pattern == PubSubPattern.UNDEFINED)
        {
            Log.d(INSTANCE_TAG, "API muteAudioVideo: connection is not started");
            return;
        }
        peerConnectionExecutor.execute(new Runnable()
        {
            @Override
            public void run()
            {
                muteAudioVideoInternal();
            }
        });
    }

    public synchronized boolean audioMuted()
    {
        Log.d(INSTANCE_TAG, "API audioMuted: returns " + audioMuted);
        return audioMuted;
    }

    public synchronized boolean videoMuted()
    {
        Log.d(INSTANCE_TAG, "API videoMuted: returns " + videoMuted);
        return videoMuted;
    }

    public synchronized boolean start(String serverUrl, String token, PubSubPattern pattern)
    {
        Log.d(INSTANCE_TAG, "Start " + pattern);
        if (!androidContextInitialized.get())
        {
            Log.e(INSTANCE_TAG, "Start: returns false, android context is not initialized");
            return false;
        }
        if (serverUrl == null || serverUrl.isEmpty() || !URLUtil.isValidUrl(serverUrl))
        {
            Log.e(INSTANCE_TAG, "Start: returns false, serverUrl argument is invalid");
            return false;
        }
        if (pattern == PubSubPattern.UNDEFINED)
        {
            Log.e(INSTANCE_TAG, "Start: returns false, puttern argument is UNDEFINED");
            return false;
        }
        Log.d(INSTANCE_TAG, "API start: " + serverUrl + ", " + pattern);
        this.serverUrl = serverUrl;
        this.token = token;
        this.pattern = pattern;
        if (pattern == PubSubPattern.PUBLISH)
        {
            INSTANCE_TAG += ".Publish";
        }
        else if (pattern == PubSubPattern.SUBSCRIBE)
        {
            INSTANCE_TAG += ".Subscribe";
        }
        startInternal();

        Log.d(INSTANCE_TAG, "API start: returns true");
        return true;
    }

    public synchronized String getServerUrl()
    {
        Log.d(INSTANCE_TAG, "API getServerUrl: returns " + serverUrl);
        return serverUrl;
    }

    public synchronized PubSubPattern getPattern()
    {
        Log.d(INSTANCE_TAG, "API getPattern: returns " + pattern);
        return pattern;
    }

    public synchronized void setStateChangeCallback(StateChangeCallback callback)
    {
        Log.d(INSTANCE_TAG, "Set callback: " + callback.getClass());
        stateChangeCallback = callback;
    }

    public synchronized State getState()
    {
        Log.d(INSTANCE_TAG, "API getState: returns " + state);
        return state;
    }

    public synchronized void stop()
    {
        Log.d(INSTANCE_TAG, "API stop");
        if (pattern == PubSubPattern.PUBLISH)
        {
            INSTANCE_TAG = INSTANCE_TAG.replaceAll(".Publish", "");
        }
        else if (pattern == PubSubPattern.SUBSCRIBE)
        {
            INSTANCE_TAG = INSTANCE_TAG.replaceAll(".Subscribe", "");
        }
        serverUrl = null;
        pattern = PubSubPattern.UNDEFINED;
        isStopped = true;
        stopInternal();
    }

    private synchronized String getInstanceTag()
    {
        return INSTANCE_TAG;
    }

    private synchronized void addRemoteIceCandidatesInternal()
    {
        Log.d(INSTANCE_TAG, "addRemoteIceCandidatesInternal");
        if (isStopped)
        {
            Log.d(INSTANCE_TAG, "addRemoteIceCandidatesInternal: connection is stopped");
            return;
        }
        if (peerConnection == null)
        {
            Log.d(INSTANCE_TAG, "addRemoteIceCandidatesInternal: peerConnection is equal to null");
            return;
        }
        try
        {
            if (remoteCandidates == null || remoteCandidates.size() == 0)
            {
                Log.d(INSTANCE_TAG, "addRemoteIceCandidatesInternal: there are no remote candidates in the list");
            }
            else
            {
                for (IceCandidate candidate : remoteCandidates)
                {
                    Log.d(INSTANCE_TAG, "addRemoteIceCandidatesInternal: add remote candidate\n\t" + candidate.toString());
                    peerConnection.addIceCandidate(candidate);
                }
            }
            remoteCandidates = null;
        }
        catch (Exception e)
        {
            Log.e(INSTANCE_TAG, "addRemoteIceCandidatesInternal: adding remote IceCandidate failed: " + e.getMessage());
            callStateChangeCallback(State.CONNECTING_FAILED, Error.NETWORK_ISNT_AVAILABLE);
            isStopped = true;
            stopInternal();
        }
    }

    private synchronized boolean addRemoteCandidate(IceCandidate candidate)
    {
        Log.d(INSTANCE_TAG, "addRemoteCandidate");
        if (isStopped)
        {
            Log.d(INSTANCE_TAG, "addRemoteCandidate: returns false, connection is stopped");
            return false;
        }
        if (remoteCandidates == null)
        {
            remoteCandidates = new LinkedList();
        }
        remoteCandidates.add(candidate);
        if (remoteSdpFlag)
        {
            peerConnectionExecutor.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    addRemoteIceCandidatesInternal();
                }
            });
        }
        Log.d(INSTANCE_TAG, "addRemoteCandidate: returns true");
        return true;
    }

    private synchronized void setRemoteSdpInternal()
    {
        Log.d(INSTANCE_TAG, "setRemoteSdpInternal");
        if (isStopped)
        {
            Log.d(INSTANCE_TAG, "setRemoteSdpInternal: connection is stopped");
            return;
        }
        if (peerConnection == null)
        {
            Log.d(INSTANCE_TAG, "setRemoteSdpInternal: peerConnection is equal to null");
            return;
        }
        try
        {
            String sdpDescription = remoteSdp.description;
            if (audioEnabled)
            {
                sdpDescription = preferCodec(sdpDescription, AUDIO_CODEC_OPUS, true);
            }
            if (videoEnabled)
            {
                sdpDescription = preferCodec(sdpDescription, VIDEO_CODEC_VP8, false);
            }
            remoteSdp = new SessionDescription(remoteSdp.type, sdpDescription);
            Log.d(INSTANCE_TAG, "setRemoteSdpInternal: set remote " + remoteSdp.type + "\n" + remoteSdp.description);
            peerConnection.setRemoteDescription(sdpObserver, remoteSdp);
        }
        catch (Exception e)
        {
            Log.e(INSTANCE_TAG, "setRemoteSdpInternal: create PeerConnection failed: " + e.getMessage());
            callStateChangeCallback(State.CONNECTING_FAILED, Error.NETWORK_ISNT_AVAILABLE);
            isStopped = true;
            stopInternal();
        }
    }

    private synchronized boolean setRemoteSdp(SessionDescription sdp)
    {
        Log.d(INSTANCE_TAG, "setRemoteSdp");
        if (isStopped)
        {
            Log.d(INSTANCE_TAG, "setRemoteSdp: returns false, connection is stopped");
            return false;
        }
        if (remoteSdp != null)
        {
            throw new RuntimeException("Double SDP field in serverUrl answer");
        }
        remoteSdp = sdp;
        peerConnectionExecutor.execute(new Runnable()
        {
            @Override
            public void run()
            {
                setRemoteSdpInternal();
            }
        });
        Log.d(INSTANCE_TAG, "setRemoteSdp: returns true");
        return true;
    }

    public void handleRemoteSdp(JSONObject sdp)
    {
        try
        {
            if (remoteSdpFlag)
            {
                throw new RuntimeException("Double SDP field in serverUrl answer");
            }
            SessionDescription remoteSdp = new SessionDescription(Type.ANSWER, sdp.getString("sdp"));
            Log.d(INSTANCE_TAG, "handleRemoteSdp: receives remote " + remoteSdp.type + "\n" + remoteSdp.description);
            if (!setRemoteSdp(remoteSdp))
            {
                Log.d(INSTANCE_TAG, "handleRemoteSdp: connection is stopped, don't wait remote candidates from serverUrl");
                return;
            }
            remoteSdpFlag = true;

            JSONArray candidatesArray = sdp.getJSONArray("candidates");
            if (candidatesArray != null && candidatesArray.length() > 0)
            {
                for (int i = 0; i < candidatesArray.length(); i++)
                {
                    JSONObject candidate = candidatesArray.getJSONObject(i);
                    IceCandidate iceCandidate = new IceCandidate(candidate.getString("sdpMid"), candidate.getInt("sdpMLineIndex"), candidate.getString("candidate"));
                    Log.d(INSTANCE_TAG, "onIceGatheringChangeToCompleteInternal: receives remote candidate " + iceCandidate.toString());
                    if (!addRemoteCandidate(iceCandidate))
                    {
                        Log.d(INSTANCE_TAG, "handleRemoteSdp: connection is stopped, don't wait next remote candidates from serverUrl");
                    }
                }
            }
            else
            {
                Log.w(INSTANCE_TAG, "handleRemoteSdp: there are no candidates in serverUrl answer");
            }
        }
        catch (JSONException e)
        {
            e.printStackTrace();
        }
    }

    private synchronized void startInternal()
    {
        Log.d(INSTANCE_TAG, "startInternal");
        callStateChangeCallback(State.CONNECTING, Error.NONE);
        if (isStopped)
        {
            Log.d(INSTANCE_TAG, "startInternal: connection is stopped");
            return;
        }
        try
        {
            PeerConnection.RTCConfiguration rtcConfig = new PeerConnection.RTCConfiguration(iceServers);
            // TCP candidates are only useful when connecting to a serverUrl that supports ICE-TCP.
            rtcConfig.tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED;
            // rtcConfig.bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE;
            // rtcConfig.rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE;
            rtcConfig.continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_ONCE;
            rtcConfig.keyType = PeerConnection.KeyType.ECDSA;
            pcConstraints = new MediaConstraints();
//            peerConnection = peerConnectionFactory.createPeerConnection(rtcConfig, pcConstraints, pcObserver);
            peerConnection = peerConnectionFactory.createPeerConnection(iceServers, pcObserver);

            if (peerConnection == null)
            {
                throw new RuntimeException("Create Peerconnection failed.");
            }
            localMediaStream = peerConnectionFactory.createLocalMediaStream("MindRTC.Android");
            if (localMediaStream == null)
            {
                throw new RuntimeException("Create Peerconnection Media Stream failed.");
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            Log.e(INSTANCE_TAG, "startInternal: " + e.getMessage());
            callStateChangeCallback(State.CONNECTING_FAILED, Error.CREATE_PEERCONNECTION);
            isStopped = true;
            stopInternal();
            return;
        }

        if (pattern == PubSubPattern.PUBLISH)
        {
            if (audioEnabled)
            {

                try
                {
                    // This is for example ...
                    audioConstraints = new MediaConstraints();
                    //audioConstraints.mandatory.add(new MediaConstraints.KeyValuePair(AUDIO_ECHO_CANCELLATION_CONSTRAINT, "false"));
                    //audioConstraints.mandatory.add(new MediaConstraints.KeyValuePair(AUDIO_AUTO_GAIN_CONTROL_CONSTRAINT, "false"));
                    //audioConstraints.mandatory.add(new MediaConstraints.KeyValuePair(AUDIO_HIGH_PASS_FILTER_CONSTRAINT, "false"));
                    //audioConstraints.mandatory.add(new MediaConstraints.KeyValuePair(AUDIO_NOISE_SUPPRESSION_CONSTRAINT, "false"));
                    //audioConstraints.mandatory.add(new MediaConstraints.KeyValuePair(AUDIO_LEVEL_CONTROL_CONSTRAINT, "true"));
                    audioSource = peerConnectionFactory.createAudioSource(audioConstraints);
                    if (audioSource == null)
                    {
                        throw new RuntimeException("Create Audio Source failed.");
                    }
                    localAudioTrack = peerConnectionFactory.createAudioTrack("MindRTC.Android.Audio0", audioSource);
                    if (localAudioTrack == null)
                    {
                        throw new RuntimeException("Create Local Audio Track failed.");
                    }
                    localAudioTrack.setEnabled(audioEnabled);
                    localMediaStream.addTrack(localAudioTrack);
                }
                catch (Exception e)
                {
                    Log.e(INSTANCE_TAG, "startInternal: " + e.getMessage());
                    callStateChangeCallback(State.CONNECTING_FAILED, Error.INIT_AUDIO_TRACK);
                    isStopped = true;
                    stopInternal();
                    return;
                }
            }

            if (videoEnabled)
            {
                try
                {
                    if (videoCapturer == null)
                    {
                        Log.e(INSTANCE_TAG, "startInternal: video is enabled but video capturer are not set, video will be disabled");
                    }
                    else
                    {
                        SurfaceTextureHelper surfaceTextureHelper = SurfaceTextureHelper.create("CaptureThread", rootEglBase.getEglBaseContext());
                        videoSource = peerConnectionFactory.createVideoSource(false);
                        videoCapturer.initialize(surfaceTextureHelper, context, videoSource.getCapturerObserver());

                        if (videoSource == null)
                        {
                            throw new RuntimeException("Create Video Source failed.");
                        }


                        videoSource.adaptOutputFormat(640, 480, 24);
                        //                        videoSource.adaptOutputFormat((int) videoCaptureSettings.width, (int) videoCaptureSettings.height, videoCaptureSettings.max_fps);
                        //                        videoCapturer.startCapture((int) videoCaptureSettings.width, (int) videoCaptureSettings.height, videoCaptureSettings.max_fps);
                        //                        videoSource.adaptOutputFormat((int) videoCaptureSettings.width, (int) videoCaptureSettings.height, videoCaptureSettings.max_fps);
                        videoCapturer.startCapture(640, 480, 30);
                        localVideoTrack = peerConnectionFactory.createVideoTrack("MindRTC.Android.Video0", videoSource);
                        if (localVideoTrack == null)
                        {
                            throw new RuntimeException("Create Local Video Track failed.");
                        }
                        localMediaStream.addTrack(localVideoTrack);
                        for (RtpSender sender : peerConnection.getSenders())
                        {
                            if (sender.track() != null)
                            {
                                String trackType = sender.track().kind();
                                if (trackType.equals("video"))
                                {
                                    Log.d(INSTANCE_TAG, "Found video sender.");
                                    localVideoSender = sender;
                                    break;
                                }
                            }
                        }
                        if (localVideoSender == null)
                        {
                            // TODO ?					throw new RuntimeException("Local Video RTP Sender isn't found.");
                        }
                    }
                }
                catch (Exception e)
                {
                    Log.e(INSTANCE_TAG, "startInternal: " + e.getMessage());
                    callStateChangeCallback(State.CONNECTING_FAILED, Error.INIT_VIDEO_TRACK);
                    isStopped = true;
                    stopInternal();
                    return;
                }
            }

        }

        try
        {
            if (!peerConnection.addStream(localMediaStream))
            {
                throw new RuntimeException("Local stream isn't added.");
            }
            sdpMediaConstraints = new MediaConstraints();
            if (pattern == PubSubPattern.PUBLISH)
            {
                sdpMediaConstraints.mandatory.add(new MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"));
                sdpMediaConstraints.mandatory.add(new MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"));
            }
            else if (pattern == PubSubPattern.SUBSCRIBE)
            {
                sdpMediaConstraints.mandatory.add(new MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"));
                sdpMediaConstraints.mandatory.add(new MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"));
            }
            peerConnection.createOffer(sdpObserver, sdpMediaConstraints);
        }
        catch (Exception e)
        {
            Log.e(INSTANCE_TAG, "startInternal: " + e.getMessage());
            callStateChangeCallback(State.CONNECTING_FAILED, Error.CREATE_PEERCONNECTION);
            isStopped = true;
            stopInternal();
            return;
        }
        Log.d(INSTANCE_TAG, "startInternal: Peerconnection is created");
    }

    VideoTrack getLocalVideoTrack()
    {
        return localVideoTrack;
    }

    VideoTrack getRemoteVideoTrack()
    {
        return remoteVideoTrack;
    }

    private synchronized void stopInternal()
    {
        Log.d(INSTANCE_TAG, "stopInternal");
        iceGatheringState = null;
        iceConnectionState = null;
        signalingState = null;
        if (peerConnection != null)
        {
            peerConnection.dispose();
            peerConnection = null;
        }
        localSdp = null;
        localSdpFlag = false;
        remoteSdp = null;
        remoteSdpFlag = false;
        localCandidates = new ArrayList<>();
        remoteCandidates = new ArrayList<>();
        if (audioSource != null)
        {
            audioSource.dispose();
            audioSource = null;
        }
        localAudioTrack = null;
        if (videoCapturer != null)
        {
            try
            {
                Log.d(INSTANCE_TAG, "stopInternal: stopping capture");
                videoCapturer.stopCapture();
                videoCapturer.dispose();
            }
            catch (InterruptedException e)
            {
                Log.w(INSTANCE_TAG, "stopInternal: the stop of video capturer failure: " + e.getMessage());
            }
            videoCapturer = null;
        }
        if (videoSource != null)
        {
            videoSource.dispose();
            videoSource = null;
        }
        localMediaStream = null;
        localVideoTrack = null;
        remoteMediaStream = null;
        remoteVideoTrack = null;
        localVideoSender = null;
        pcConstraints = null;
        audioConstraints = null;
        sdpMediaConstraints = null;
        callStateChangeCallback(State.IDLE, Error.NONE);
        isStopped = false;
    }

    private synchronized List<IceCandidate> getLocalCandidates()
    {
        Log.d(INSTANCE_TAG, "getLocalCandidates");
        if (isStopped)
        {
            Log.d(INSTANCE_TAG, "getLocalCandidates: returns null, connection is stopped");
            return null;
        }
        Log.d(INSTANCE_TAG, "getLocalCandidates: returns " + localCandidates.size());
        return localCandidates;
    }

    private void prepareAndSendSdpOffer()
    {
        String TAG = getInstanceTag();
        Log.d(TAG, "prepareAndSendSdpOffer");
        try
        {
            List<IceCandidate> candidates = getLocalCandidates();
            if (candidates == null)
            {
                Log.d(TAG, "prepareAndSendSdpOffer: connection is stopped");
                return;
            }
            if (candidates.isEmpty())
            {
                Log.e(TAG, "No local Ice candidates have been discovered!");
                return;
            }

            JSONObject jsonOffer = new JSONObject();
            JSONArray jsonArray = new JSONArray();
            jsonOffer.put("candidates", jsonArray);
            jsonOffer.put("sdp", getLocalSdpDescription());
            jsonOffer.put("type", "offer");
            for (IceCandidate iceCandidate : candidates)
            {
                JSONObject jsonCandidate = new JSONObject();
                jsonArray.put(jsonCandidate);
                jsonCandidate.put("candidate", iceCandidate.sdp);
                jsonCandidate.put("sdpMid", iceCandidate.sdpMid);
                jsonCandidate.put("sdpMLineIndex", iceCandidate.sdpMLineIndex);
            }
            if (layout != null)
            {
                jsonOffer.put("layout", getLayout().toString().toLowerCase());
            }

            peerConnectionExecutor.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    try
                    {
                        handleRemoteSdp(doPost(serverUrl, token, jsonOffer));
                    }
                    catch (Exception e)
                    {
                        callStateChangeCallback(State.RUNNING_FAILED, Error.NONE);
                    }
                }
            });
        }
        catch (Exception e)
        {
            synchronized (this)
            {
                if (!isStopped)
                {
                    Log.e(TAG, "prepareAndSendSdpOffer: " + e.getMessage());
                    callStateChangeCallback(State.CONNECTING_FAILED, Error.CREATE_PEERCONNECTION);
                }
            }
        }
    }

    private synchronized void onSignalingChangeInternal(final PeerConnection.SignalingState newState)
    {
        Log.d(INSTANCE_TAG, "onSignalingChangeInternal: " + signalingState + " -> " + newState);
        signalingState = newState;
    }

    private synchronized void onIceConnectionChangeInternal(final IceConnectionState newState)
    {
        Log.d(INSTANCE_TAG, "onIceConnectionChangeInternal: " + iceConnectionState + " -> " + newState);
        if (isStopped)
        {
            Log.d(INSTANCE_TAG, "onIceConnectionChangeInternal: connection is stopped");
            return;
        }
        if (newState == IceConnectionState.CONNECTED)
        {
            callStateChangeCallback(State.RUNNING, Error.NONE);
        }
        else if (newState == IceConnectionState.FAILED)
        {
            isStopped = true;
            callStateChangeCallback(State.RUNNING_FAILED, Error.NONE);
        }
        else if (newState == IceConnectionState.DISCONNECTED)
        {
            isStopped = true;
            callStateChangeCallback(State.IDLE, Error.NONE);
        }
        iceConnectionState = newState;
        if (isStopped)
        {
            stopInternal();
        }
    }

    private synchronized void onIceGatheringChangeInternal(final PeerConnection.IceGatheringState newState)
    {
        Log.d(INSTANCE_TAG, "onIceGatheringChangeInternal: " + iceGatheringState + " -> " + newState);
        iceGatheringState = newState;
        if (PeerConnection.IceGatheringState.COMPLETE == newState)
        {
            prepareAndSendSdpOffer();
        }
    }

    private synchronized void onAddStreamInternal(final MediaStream stream)
    {
        Log.d(INSTANCE_TAG, "onAddStreamInternal: " + stream);
        if (isStopped)
        {
            Log.d(INSTANCE_TAG, "onAddStreamInternal: connection is stopped");
            return;
        }
        if (pattern == PubSubPattern.SUBSCRIBE && stream.videoTracks.size() > 0)
        {
            remoteMediaStream = stream;
            remoteVideoTrack = stream.videoTracks.get(0);
        }
    }

    private synchronized void muteAudioVideoInternal()
    {
        Log.d(INSTANCE_TAG, "muteAudioVideoInternal");
        if (isStopped)
        {
            Log.d(INSTANCE_TAG, "muteAudioVideoInternal: connection is stopped");
            return;
        }
        if (localMediaStream != null)
        {
            List<AudioTrack> audioTracks = localMediaStream.audioTracks;
            if (audioTracks != null)
            {
                for (AudioTrack audioTrack : audioTracks)
                {
                    audioTrack.setEnabled(!audioMuted);
                }
            }
            List<VideoTrack> videoTracks = localMediaStream.videoTracks;
            if (videoTracks != null)
            {
                for (VideoTrack videoTrack : videoTracks)
                {
                    videoTrack.setEnabled(!videoMuted);
                }
            }
        }
        if (remoteMediaStream != null)
        {
            List<AudioTrack> audioTracks = remoteMediaStream.audioTracks;
            if (audioTracks != null)
            {
                for (AudioTrack audioTrack : audioTracks)
                {
                    audioTrack.setEnabled(!audioMuted);
                }
            }
            List<VideoTrack> videoTracks = remoteMediaStream.videoTracks;
            if (videoTracks != null)
            {
                for (VideoTrack videoTrack : videoTracks)
                {
                    videoTrack.setEnabled(!videoMuted);
                }
            }
        }
    }

    private synchronized void onRemoveStreamInternal(final MediaStream stream)
    {
        Log.d(INSTANCE_TAG, "onRemoveStreamInternal: " + stream.toString());
        remoteMediaStream = null;
        remoteVideoTrack = null;
    }

    private synchronized void onCreateSuccessInternal(final SessionDescription origSdp)
    {
        Log.d(INSTANCE_TAG, "onCreateSuccessInternal: " + origSdp);
        if (isStopped)
        {
            Log.d(INSTANCE_TAG, "onCreateSuccessInternal: connection is stopped");
            return;
        }
        if (peerConnection == null)
        {
            Log.d(INSTANCE_TAG, "onCreateSuccessInternal: peerConnection is equal to null");
            return;
        }
        try
        {
            if (localSdp != null)
            {
                throw new RuntimeException("Double local SDP");
            }
            String sdpDescription = origSdp.description;
            if (audioEnabled)
            {
                sdpDescription = preferCodec(sdpDescription, AUDIO_CODEC_OPUS, true);
            }
            if (videoEnabled)
            {
                sdpDescription = preferCodec(sdpDescription, VIDEO_CODEC_VP8, false);
            }
            localSdp = new SessionDescription(origSdp.type, sdpDescription);
            Log.d(INSTANCE_TAG, "onCreateSuccessInternal: set local " + localSdp.type + "\n" + localSdp.description);
            peerConnection.setLocalDescription(sdpObserver, localSdp);
        }
        catch (Exception e)
        {
            Log.e(INSTANCE_TAG, "onCreateSuccessInternal: " + e.getMessage());
            callStateChangeCallback(State.CONNECTING_FAILED, Error.CREATE_PEERCONNECTION);
            isStopped = true;
            stopInternal();
        }
    }

    private synchronized String getLocalSdpDescription()
    {
        Log.d(INSTANCE_TAG, "getLocalSdpDescription");
        if (isStopped)
        {
            Log.d(INSTANCE_TAG, "getLocalSdpDescription: returns null, connection is stopped");
            return null;
        }
        if (localSdp == null)
        {
            throw new RuntimeException("Connection isn't stopped but localSdp is null");
        }
        Log.d(INSTANCE_TAG, "getLocalSdpDescription: returns offer SDP description");
        return localSdp.description;
    }

    private synchronized void onSetSuccessInternal()
    {
        Log.d(INSTANCE_TAG, "onSetSuccessInternal");
        if (isStopped)
        {
            Log.d(INSTANCE_TAG, "onSetSuccessInternal: connection is stopped");
            return;
        }
        if (peerConnection == null)
        {
            Log.d(INSTANCE_TAG, "onSetSuccessInternal: peerConnection is equal to null");
            return;
        }
        if (peerConnection.getRemoteDescription() == null)
        {
            if (localSdpFlag)
            {
                Log.w(INSTANCE_TAG, "onSetSuccessInternal: repeated call for local SDP, ignore");
            }
            else
            {
                localSdpFlag = true;
                Log.d(INSTANCE_TAG, "onSetSuccessInternal: local SDP set succesfully");
            }
        }
        else
        {
            if (remoteSdpFlag)
            {
                Log.w(INSTANCE_TAG, "onSetSuccessInternal: repeated call for remote SDP, ignore");
            }
            else
            {
                remoteSdpFlag = true;
                Log.d(INSTANCE_TAG, "onSetSuccessInternal: remote SDP set succesfully");
                addRemoteIceCandidatesInternal();
            }
        }
    }

    private synchronized void onCreateFailureInternal()
    {
        Log.d(INSTANCE_TAG, "onCreateFailureInternal");
        if (!isStopped && peerConnection != null)
        {
            callStateChangeCallback(State.CONNECTING_FAILED, Error.NETWORK_ISNT_AVAILABLE);
            isStopped = true;
            stopInternal();
        }
    }

    private synchronized void onSetFailureInternal()
    {
        Log.d(INSTANCE_TAG, "onSetFailureInternal");
        if (!isStopped && peerConnection != null)
        {
            callStateChangeCallback(State.CONNECTING_FAILED, Error.NETWORK_ISNT_AVAILABLE);
            isStopped = true;
            stopInternal();
        }
    }

    private synchronized void callStateChangeCallback(final State state, final Error error)
    {
        Log.d(INSTANCE_TAG, "callStateChangeCallback: " + state + ", " + error);
        final boolean stateChanged = (this.state != state);
        this.state = state;
        stateAndStatisticsCallbacksExecutor.execute(new Runnable()
        {
            @Override
            public void run()
            {
                if (stateChangeCallback != null)
                {
                    stateChangeCallback.stateChanged(id, state, error);
                }
            }
        });
    }

    private class PCObserver implements PeerConnection.Observer
    {
        @Override
        public void onIceCandidate(final IceCandidate candidate)
        {
            Log.d(INSTANCE_TAG, "onLocalIceCandidate: " + candidate.toString());
            localCandidates.add(candidate);
        }

        @Override
        public void onIceCandidatesRemoved(final IceCandidate[] candidates)
        {
            Log.d(INSTANCE_TAG, "onIceCandidatesRemoved: we don't support it");
        }

        @Override
        public void onSignalingChange(final PeerConnection.SignalingState newState)
        {
            Log.d(INSTANCE_TAG, "onSignalingChange: " + newState);
            peerConnectionExecutor.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    onSignalingChangeInternal(newState);
                }
            });
        }

        @Override
        public void onIceConnectionChange(final IceConnectionState newState)
        {
            Log.d(INSTANCE_TAG, "onIceConnectionChange: " + newState);
            peerConnectionExecutor.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    onIceConnectionChangeInternal(newState);
                }
            });
        }

        @Override
        public void onIceGatheringChange(final PeerConnection.IceGatheringState newState)
        {
            Log.d(INSTANCE_TAG, "onIceGatheringChange: " + newState);
            peerConnectionExecutor.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    onIceGatheringChangeInternal(newState);
                }
            });
        }

        @Override
        public void onIceConnectionReceivingChange(boolean receiving)
        {
            Log.d(INSTANCE_TAG, "onIceConnectionReceivingChange: " + receiving);
        }

        @Override
        public void onAddStream(final MediaStream stream)
        {
            Log.d(INSTANCE_TAG, "onAddStream: " + stream.toString());
            peerConnectionExecutor.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    onAddStreamInternal(stream);
                }
            });
        }

        @Override
        public void onRemoveStream(final MediaStream stream)
        {
            Log.d(INSTANCE_TAG, "onRemoveStream: " + stream.toString());
            peerConnectionExecutor.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    onRemoveStreamInternal(stream);
                }
            });
        }

        @Override
        public void onDataChannel(final DataChannel dc)
        {
            Log.d(INSTANCE_TAG, "onDataChannel: " + dc.label());
        }

        @Override
        public void onRenegotiationNeeded()
        {
            Log.d(INSTANCE_TAG, "onRenegotiationNeeded");
        }

        @Override
        public void onAddTrack(RtpReceiver rtpReceiver, MediaStream[] mediaStreams)
        {
            Log.d(INSTANCE_TAG, "onAddTrack");
        }

        @Override
        public void onTrack(RtpTransceiver transceiver)
        {
            Log.d(INSTANCE_TAG, "onAddTrack");
        }
    }

    private class SDPObserver implements SdpObserver
    {
        @Override
        public void onCreateSuccess(final SessionDescription origSdp)
        {
            Log.d(INSTANCE_TAG, "onCreateSuccess: " + origSdp.type + "\n" + origSdp.description);
            peerConnectionExecutor.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    onCreateSuccessInternal(origSdp);
                }
            });
        }

        @Override
        public void onSetSuccess()
        {
            Log.d(INSTANCE_TAG, "onSetSuccess");
            peerConnectionExecutor.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    onSetSuccessInternal();
                }
            });
        }

        @Override
        public void onCreateFailure(final String error)
        {
            Log.d(INSTANCE_TAG, "onCreateFailure: " + error);
            peerConnectionExecutor.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    onCreateFailureInternal();
                }
            });
        }

        @Override
        public void onSetFailure(final String error)
        {
            Log.d(INSTANCE_TAG, "onSetFailure: " + error);
            peerConnectionExecutor.execute(new Runnable()
            {
                @Override
                public void run()
                {
                    onSetFailureInternal();
                }
            });
        }
    }

    private static String preferCodec(String sdpDescription, String codec, boolean isAudio)
    {
        String[] lines = sdpDescription.split("\r\n");
        int mLineIndex = -1;
        String codecRtpMap = null;
        // a=rtpmap:<payload type> <encoding name>/<clock rate> [/<encoding parameters>]
        String regex = "^a=rtpmap:(\\d+) " + codec + "(/\\d+)+[\r]?$";
        Pattern codecPattern = Pattern.compile(regex);
        String mediaDescription = "m=video ";
        if (isAudio)
        {
            mediaDescription = "m=audio ";
        }
        for (int i = 0; (i < lines.length) && (mLineIndex == -1 || codecRtpMap == null); i++)
        {
            if (lines[i].startsWith(mediaDescription))
            {
                mLineIndex = i;
                continue;
            }
            Matcher codecMatcher = codecPattern.matcher(lines[i]);
            if (codecMatcher.matches())
            {
                codecRtpMap = codecMatcher.group(1);
            }
        }
        if (mLineIndex == -1)
        {
            return sdpDescription;
        }
        if (codecRtpMap == null)
        {
            return sdpDescription;
        }
        String[] origMLineParts = lines[mLineIndex].split(" ");
        if (origMLineParts.length > 3)
        {
            StringBuilder newMLine = new StringBuilder();
            int origPartIndex = 0;
            // Format is: m=<media> <port> <proto> <fmt> ...
            newMLine.append(origMLineParts[origPartIndex++]).append(" ");
            newMLine.append(origMLineParts[origPartIndex++]).append(" ");
            newMLine.append(origMLineParts[origPartIndex++]).append(" ");
            newMLine.append(codecRtpMap);
            for (; origPartIndex < origMLineParts.length; origPartIndex++)
            {
                if (!origMLineParts[origPartIndex].equals(codecRtpMap))
                {
                    newMLine.append(" ").append(origMLineParts[origPartIndex]);
                }
            }
            lines[mLineIndex] = newMLine.toString();
        }
        StringBuilder newSdpDescription = new StringBuilder();
        for (String line : lines)
        {
            newSdpDescription.append(line).append("\r\n");
        }
        return newSdpDescription.toString();
    }

    public ConferenceLayout getLayout()
    {
        return layout;
    }

    public void setLayout(ConferenceLayout layout)
    {
        this.layout = layout;
    }
}
