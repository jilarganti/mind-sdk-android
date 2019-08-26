package com.mind.api.sdk;

import android.util.Log;
import java9.util.function.Function;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.webrtc.AudioTrack;
import org.webrtc.DataChannel;
import org.webrtc.IceCandidate;
import org.webrtc.MediaConstraints;
import org.webrtc.PeerConnection;
import org.webrtc.RtpReceiver;
import org.webrtc.SdpObserver;
import org.webrtc.SessionDescription;
import org.webrtc.VideoTrack;

import java.io.IOException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

// Thread-Safety: any public method can be called on any thread
class WebRtcSubscription {

    private static final String LOGGER_TAG = "MindSDK";

    private final MediaStream mediaStream = new MediaStream() {

        @Override
        public void close() {
            super.close();
            WebRtcSubscription.this.close();
        }

    };

    private final String subscribeURI;
    private final ConferenceContext context;

    private PeerConnection pc;
    private int recoveryDelay;
    private Future<?> recoveryFuture;
    private Call httpCall;

    private volatile StreamingMode mode;

    WebRtcSubscription(String mediaURI, ConferenceContext context) {
        this.subscribeURI = mediaURI + "/subscribe";
        this.context = context;
        this.mode = new StreamingMode(false, false);
    }

    MediaStream getMediaStream() {
        return mediaStream;
    }

    void open(StreamingMode mode, JSONObject data) {
        this.mode = mode;
        context.execute(() -> {
            Function<Exception, Void> recover = (exception) -> {
                Log.w(LOGGER_TAG, "WebRTC subscription to `" + subscribeURI + "` will be recovered in " + recoveryDelay + " seconds after a failure", exception);
                if (pc != null) {
                    pc.dispose();
                    pc = null;
                }
                mediaStream.setAudioTrack(null); // It seems that `pc.dispose()` is also disposing all the
                mediaStream.setVideoTrack(null); // tracks, so there is no need to dispose them explicitly.
                if (httpCall != null) {
                    httpCall.cancel();
                    httpCall = null;
                }
                if (recoveryFuture != null) {
                    recoveryFuture.cancel(false);
                    recoveryFuture = null;
                }
                recoveryFuture = context.schedule(() -> open(mode, data), this.recoveryDelay, TimeUnit.SECONDS);
                this.recoveryDelay = Math.min(this.recoveryDelay + 1, 10);
                return null;
            };
            try {
                pc = MindSDK.createPeerConnection(new PeerConnection.Observer() {

                    @Override
                    public void onIceGatheringChange(PeerConnection.IceGatheringState iceGatheringState) {
                        if (iceGatheringState == PeerConnection.IceGatheringState.COMPLETE) {
                            context.execute(() -> {
                                try {
                                    data.put("type", "offer");
                                    data.put("sdp", pc.getLocalDescription().description);
                                    data.put("candidates", new JSONArray());
                                    httpCall = context.newPostCall(subscribeURI, data);
                                    httpCall.enqueue(new Callback() {

                                        @Override
                                        public void onResponse(Call call, Response response) {
                                            context.execute(() -> {
                                                try (ResponseBody body = response.body()) {
                                                    if (response.isSuccessful()) {
                                                        final JSONObject json = new JSONObject(body.string());
                                                        SessionDescription description = new SessionDescription(SessionDescription.Type.ANSWER, json.getString("sdp"));
                                                        pc.setRemoteDescription(new SdpObserver() {

                                                            @Override
                                                            public void onCreateSuccess(SessionDescription description) {}

                                                            @Override
                                                            public void onSetSuccess() {
                                                                context.execute(() -> {
                                                                    try {
                                                                        JSONArray candidates = json.getJSONArray("candidates");
                                                                        for (int i = 0; i < candidates.length(); i++) {
                                                                            JSONObject candidate = candidates.getJSONObject(i);
                                                                            pc.addIceCandidate(new IceCandidate(candidate.getString("sdpMid"), candidate.getInt("sdpMLineIndex"), candidate.getString("candidate")));
                                                                        }
                                                                    } catch (Exception exception) {
                                                                        recover.apply(exception);
                                                                    }
                                                                });
                                                            }

                                                            @Override
                                                            public void onCreateFailure(String error) {
                                                                context.execute(() -> {
                                                                    recover.apply(new RuntimeException("Can't create remote session description: " + error));
                                                                });
                                                            }

                                                            @Override
                                                            public void onSetFailure(String error) {
                                                                context.execute(() -> {
                                                                    recover.apply(new RuntimeException("Can't set remote session description: " + error));
                                                                });
                                                            }

                                                        }, description);
                                                    } else {
                                                        throw new IOException("Can't GET conference: " + response.code());
                                                    }
                                                }
                                                catch (Exception exception) {
                                                    recover.apply(exception);
                                                }
                                            });
                                        }

                                        @Override
                                        public void onFailure(Call call, IOException exception) {
                                            context.execute(() -> {
                                                if (!call.isCanceled()) {
                                                    recover.apply(exception);
                                                }
                                            });
                                        }

                                    });
                                } catch (JSONException exception) {
                                    recover.apply(exception);
                                }
                            });
                        }
                    }

                    @Override
                    public void onConnectionChange(PeerConnection.PeerConnectionState connectionState) {
                        context.execute(() -> {
                            switch (connectionState) {
                                case CONNECTED:
                                    recoveryDelay = 0;
                                    break;
                                case FAILED:
                                    recover.apply(new RuntimeException("Connection failed"));
                                    break;
                            }
                        });
                    }

                    @Override
                    public void onAddTrack(RtpReceiver rtpReceiver, org.webrtc.MediaStream[] mediaStreams) {
                        if (rtpReceiver.track() instanceof AudioTrack) {
                            rtpReceiver.track().setEnabled(false);
                        }
                        context.execute(() -> {
                            if (rtpReceiver.track() instanceof AudioTrack) {
                                mediaStream.setAudioTrack((AudioTrack) rtpReceiver.track());
                            }
                            if (rtpReceiver.track() instanceof VideoTrack) {
                                mediaStream.setVideoTrack((VideoTrack) rtpReceiver.track());
                            }
                        });
                    }

                    @Override
                    public void onSignalingChange(PeerConnection.SignalingState signalingState) {}

                    @Override
                    public void onIceConnectionChange(PeerConnection.IceConnectionState iceConnectionState) {}

                    @Override
                    public void onIceConnectionReceivingChange(boolean b) {}

                    @Override
                    public void onIceCandidate(IceCandidate candidate) {}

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

                });
                MediaConstraints constraints = new MediaConstraints();
                constraints.mandatory.add(new MediaConstraints.KeyValuePair("OfferToReceiveAudio", String.valueOf(mode.isAudio())));
                constraints.mandatory.add(new MediaConstraints.KeyValuePair("OfferToReceiveVideo", String.valueOf(mode.isVideo())));
                pc.createOffer(new SdpObserver() {

                    @Override
                    public void onCreateSuccess(SessionDescription description) {
                        context.execute(() -> {
                            pc.setLocalDescription(this, description);
                        });
                    }

                    @Override
                    public void onSetSuccess() {}

                    @Override
                    public void onCreateFailure(String error) {
                        context.execute(() -> {
                            recover.apply(new RuntimeException("Can't create local session description: " + error));
                        });
                    }

                    @Override
                    public void onSetFailure(String error) {
                        context.execute(() -> {
                            recover.apply(new RuntimeException("Can't set local session description: " + error));
                        });
                    }

                }, constraints);
            } catch (Exception exception) {
                recover.apply(exception);
            }
        });
    }

    void close() {
        mode = new StreamingMode(false, false);
        context.execute(() -> {
            if (pc != null) {
                pc.dispose();
                pc = null;
            }
            if (httpCall != null) {
                httpCall.cancel();
                httpCall = null;
            }
            mediaStream.setAudioTrack(null); // It seems that `pc.dispose()` is also disposing all the
            mediaStream.setVideoTrack(null); // tracks, so there is no need to dispose them explicitly.
            if (recoveryFuture != null) {
                recoveryFuture.cancel(false);
                recoveryFuture = null;
            }
            this.recoveryDelay = 0;
        });
    }

    boolean isClosed() {
        return pc == null;
    }

    StreamingMode getMode() {
        return mode;
    }

}
