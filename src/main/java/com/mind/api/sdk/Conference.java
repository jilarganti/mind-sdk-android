package com.mind.api.sdk;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import com.google.gson.Gson;

import okhttp3.CipherSuite;
import okhttp3.ConnectionSpec;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

import io.reactivex.Observable;
import io.reactivex.ObservableEmitter;
import io.reactivex.ObservableOnSubscribe;
import io.reactivex.Observer;
import io.reactivex.disposables.Disposable;
import io.reactivex.schedulers.Schedulers;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okhttp3.logging.HttpLoggingInterceptor;
import okio.ByteString;
import io.reactivex.android.schedulers.AndroidSchedulers;

import org.webrtc.VideoTrack;


import static com.mind.api.sdk.HttpHepler.doPatch;

/**
 * Conference class is a database which {@link Participant local participant} can use to get up to date information
 * about the conference and remote participants, and to send messages to other participants. If local participant plays
 * a role of {@link ParticipantRole#MODERATOR MODERATOR}, he also might rename the conference, start and close recording, create
 * new and expelling existent participants, etc.
 * <br>
 * Conference object is always tied to the local participant, and can't be used before he {@link
 * Conference#join joined} and after he {@link Conference#exit left} the conference, or if any of the participants who plays
 * a role of {@link ParticipantRole#MODERATOR MODERATOR} decided to {@link Conference#end end} the conference:
 * <p>
 * <pre>{@code
 * String applicationId = "xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx";
 * String conferenceId = "yyyyyyyy-yyyy-yyyy-yyyy-yyyyyyyyyyyy";
 * String participantToken = "zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz";
 * String participantId = "pppppppp-pppp-pppp-pppp-pppppppppppp";
 * String conference = new Conference("https://api.mind.com/" + applicationId + "/" + conferenceId);
 * // Joining the conference is the only legitimate operation after 'conference' creation
 * conference = new Conference("https://api.mind.com/" + applicationId + "/" + conferenceId, listener);
 * conference.join(participantId, participantToken).subscribe(participant ->
 * {
 * // The 'conference' is fully initialized, so for example we can changes its name if we are MODERATOR
 * conference.setName("My conference");
 * ...
 * conference.exit();
 * });
 * }</pre>
 */


public class Conference
{
    private static final String TAG = "mind.Conference";
    private static final String VERSION = "v1.3";

    private String id;
    private String url;
    private ConferenceListener listener;
    private ConferenceProfile profile;
    private String name;
    private List<Participant> participants;
    private List<Message> messages;
    private Recording recording;
    private Participant me;
    private String participantId;
    private String participantToken;

    private transient OkHttpClient httpClient;
    private transient ObservableEmitter<Participant> joinEmitter;
    private transient Disposable pingSubscription;
    private transient WebRtcSubscription subscription;
    private transient WebSocket ws;
    private volatile transient boolean ended = false;

    /**
     * Creates and returns Conference object that represents the conference with a given URL. The second
     * argument used for registering a conference listener which will notify local participant about all the
     * actions of the remote participants. The created object isn't operational till local participant {@link
     * Conference#join joined} conference.
     *
     * @param serverUrl     The URL of the Mind API server
     * @param applicationId The ID of the application
     * @param conferenceId  The ID of the conference
     * @param listener      The conference listener to get notifications about the actions of remote participants
     */

    public Conference(String serverUrl, String applicationId, String conferenceId, ConferenceListener listener)
    {
        this((serverUrl.endsWith("/") ? serverUrl : serverUrl + "/") + applicationId + "/" + conferenceId + "/", listener);
    }

    /**
     * Creates and returns Conference object that represents the conference with a given URL. The second
     * argument used for registering a conference listener which will notify local participant about all the
     * actions of the remote participants. The created object isn't operational till local participant {@link
     * Conference#join joined} conference.
     *
     * @param url      The URL of the conference
     * @param listener The conference listener to get notifications about the actions of remote participants
     */

    public Conference(String url, ConferenceListener listener)
    {
        Log.d(TAG, "Initialize Mind API " + VERSION);
        Log.d(TAG, "New conference with url:  `" + url + "`");

        this.url = url.endsWith("/") ? url : url + "/";
        this.listener = listener;
        this.profile = null;
        this.name = null;
        this.participants = new ArrayList<>();
        this.messages = new ArrayList<>();
        HttpLoggingInterceptor logging = new HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.BODY);
        OkHttpClient.Builder httpClientBuilder = new OkHttpClient.Builder().addInterceptor(chain -> chain.proceed(chain.request().newBuilder().addHeader("Authorization", "Bearer " + participantToken).build())).addInterceptor(logging);
        // Android 7.0 Nougat (API level 23) supports only `secp256r1` curve for TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384
        // key exchange algorithm (https://stackoverflow.com/q/39133437 for details). The curve is insecure and HTTP
        // gate of Mind API doesn't support it, that's why for Android Nougat we use TLS_DHE_RSA_WITH_AES_256_GCM_SHA384
        // key exchange algorithm which is slower but not less secure. Otherwise any HTTP connection would end up with
        // `SSLHandshakeException: Handshake failed`.
        if (Build.VERSION.SDK_INT == 24)
        {
            httpClientBuilder.connectionSpecs(Arrays.asList(new ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS).cipherSuites(CipherSuite.TLS_DHE_RSA_WITH_AES_256_GCM_SHA384).build(), ConnectionSpec.CLEARTEXT));
        }
        httpClient = httpClientBuilder.build();
    }

    /**
     * Joins conference on behalf of a local participant with a given ID and token. The joining is asynchronous operation
     * which assumes establishing a connection with the server and loading the current conference state. The method
     * returns a Observable<{@link Participant}> that resolves to a {@link Participant} object which represents the local participant.
     *
     * @param participantId    The ID of the participant who is joining the conference
     * @param participantToken The token of the participant who is joining the conference
     * @return The Observable of a {@link Participant} for the local participant
     */

    public Observable<Participant> join(String participantId, String participantToken)
    {
        Log.d(TAG, "Join conference participantId:  `" + participantId + "`");
        this.participantId = participantId;
        this.participantToken = participantToken;
        this.subscription = new WebRtcSubscription(url + "media", participantToken);
        return joinInternal(0, participantId, participantToken);
    }

    private Observable<Participant> joinInternal(final int initialRecoverDelay, String participantId, String participantToken)
    {
        Log.d(TAG, "Join conference internal participantId:  `" + participantId + "`");

        return Observable.create((ObservableOnSubscribe<Participant>) e ->
        {
            joinEmitter = e;
            if (ended)
            {
                joinEmitter.onError(new Exception("Conference ended"));
            }
            Request request = new Request.Builder().url(url.replace("http", "ws")).build();
            ws = httpClient.newWebSocket(request, new WebSocketListener()
            {
                private transient int recoverDelay = initialRecoverDelay;
                private transient Date lastPongTime;
                private transient boolean closed = false;

                @Override
                public void onOpen(WebSocket webSocket, Response response)
                {
                    Log.d(TAG, "WebSocket connection opened");
                    getConference(true).subscribe(conference ->
                    {
                        updateEntireModel(conference);
                        joinEmitter.onNext(me);
                    }, e ->
                    {
                        Log.e(TAG, "Getting conference error", e);
                        close();
                        if(!joinEmitter.isDisposed())
                        {
                            joinEmitter.onError(e);
                        }
                    });

                    pingSubscription = Observable.interval(1000, TimeUnit.MILLISECONDS, Schedulers.io()).subscribe(iteration ->
                    {
                        lastPongTime = lastPongTime == null ? new Date() : lastPongTime;
                        int missedPongCount = (int) ((new Date().getTime() - lastPongTime.getTime()) / 1000);
                        if (missedPongCount <= 3)
                        {
                            webSocket.send("ping");
                        }
                        else
                        {
                            Log.e(TAG, "WebSocket failed: missed pong");
                            onFailure(webSocket, null, null);
                        }
                    });
                    recoverDelay = 0;
                }

                @Override
                public void onMessage(WebSocket webSocket, String text)
                {
                    if ("pong".equals(text))
                    {
                        lastPongTime = new Date();
                    }
                    else
                    {
                        Log.d(TAG, "onMessage: " + text);
                        try
                        {
                            JSONObject notification = new JSONObject(text);
                            switch (notification.getString("type"))
                            {
                                case "created":
                                    Conference.this.createModelItem(notification.getString("location"), notification.getJSONObject("resource").toString(), true);
                                    break;
                                case "updated":
                                    Conference.this.updateModelItem(notification.getString("location"), notification.getJSONObject("resource").toString(), true);
                                    break;
                                case "deleted":
                                    Conference.this.deleteModelItem(notification.getString("location"), true);
                                    break;
                            }
                        }
                        catch (JSONException e)
                        {
                            Log.e(TAG, "Corrupted message from server: " + text);
                        }
                    }
                }

                @Override
                public void onMessage(WebSocket webSocket, ByteString bytes)
                {
                    throw new RuntimeException("This method not implemented!");
                }

                @Override
                public void onClosing(WebSocket webSocket, int code, String reason)
                {
                    if (closed)
                    {
                        return;
                    }

                    Log.d(TAG, "WebSocket connection close with code: " + code + " reason: " + reason);
                    switch (code)
                    {
                        case 4000:
                            Conference.this.listener.onConferenceEnded();
                            exit();
                            close();
                            break;
                        case 4001:
                            Conference.this.listener.onParticipantExpelled(Conference.this.me);
                            exit();
                            close();
                            break;
                        case 1000:
                            //Expected stop. Nothing to do
                            close();
                            break;
                        default:
                            onFailure(webSocket, null, null);
                    }
                }

                @Override
                public void onFailure(WebSocket webSocket, Throwable t, Response response)
                {
                    if (closed)
                    {
                        return;
                    }
                    recoverDelay = Math.min(recoverDelay + 1, 10);
                    Log.w(TAG, "WebSocket connection failed, but it will be recovered in " + recoverDelay + " seconds");
                    close();
                    joinInternal(recoverDelay, participantId, participantToken).delaySubscription(recoverDelay, TimeUnit.SECONDS).subscribe(participant ->
                    {
                        Log.d(TAG, "WebSocket retry success");
                    }, throwable ->
                    {
                        Log.d(TAG, "WebSocket retry failed:" + throwable.getMessage());
                    });
                }

                private void close()
                {
                    closed = true;
                    if (pingSubscription != null)
                    {
                        pingSubscription.dispose();
                        pingSubscription = null;
                    }
                }
            });
        }).subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread());
    }


    /**
     * Return the ID of the conference. The ID is unique  and it never changes.
     *
     * @returns The ID of the conference.
     */

    public String getId()
    {
        return id;
    }

    String getUrl()
    {
        return url;
    }

    String getToken()
    {
        return participantToken;
    }

    /**
     * Returns the current name of the conference.
     *
     * @retur The current name of the conference
     */

    public String getName()
    {
        return name;
    }

    /**
     * Changes the name of the conference. Only a {@link ParticipantRole#MODERATOR MODERATOR} can change the name of the
     * conference. This is an asynchronous operation, that's why this method returns a Observable<Void> that resolves when the
     * name changing is completed.
     *
     * @param name The new name for the conference
     * @return The Observable that resolves when the renaming is completed
     */

    public Observable<Void> setName(String name)
    {
        this.name = name;
        return new Observable<Void>()
        {
            @Override
            protected void subscribeActual(Observer<? super Void> observer)
            {
                try
                {
                    JSONObject request = new JSONObject();
                    request.put("name", name);
                    JSONObject conferenceJson = doPatch(url, getToken(), request);
                    Conference conference = new Gson().fromJson(conferenceJson.toString(), Conference.class);
                    updateEntireModel(conference);
                    observer.onNext(Void.TYPE.newInstance());
                }
                catch (Exception e)
                {
                    observer.onError(e);
                }

            }
        }.subscribeOn(Schedulers.io());
    }

    /**
     * Returns the local participant who the conference is tied to.
     *
     * @return The local participant who the conference is tied to
     */

    public Participant getMe()
    {
        return me;
    }

    /**
     * Returns the list of all remote participants.
     *
     * @return The list of remote participants
     */

    public List<Participant> getParticipants()
    {
        return participants;
    }


    /**
     * This method returns Observable<VideoTrack> of the conference. The returned stream is a mix of all audios and videos
     * (excluding an audio of the local participant) that participants are at the moment streaming to the conference.
     * The videos in the VideoTrack are arranged using {@link StreamingMode} specified as the second
     * argument. The returned stream could include one video track and one audio track. The track set depends on the
     * {@link StreamingMode streaming mode} given as the first argument.
     *
     * @param context The Android context
     * @param mode    The streaming mode which determines whether the returned VideoTrack should
     *                include audio and video tracks.
     * @param layout  The new layout for arranging videos in the conference media stream for the
     *                participant
     * @return The Observable<VideoTrack> of the conference.
     */
    public Observable<VideoTrack> getMediaStream(Context context, StreamingMode mode, ConferenceLayout layout)
    {
        return subscription.open(context, getToken(), mode, layout);
    }

    private Observable<Conference> getConference(boolean detailed)
    {
        return new Observable<Conference>()
        {
            @Override
            protected void subscribeActual(Observer<? super Conference> observer)
            {
                try
                {
                    JSONObject conferenceJson = HttpHepler.doGet(url + "?detailed=" + detailed, getToken());
                    Conference conference = new Gson().fromJson(conferenceJson.toString(), Conference.class);
                    observer.onNext(conference);
                }
                catch (Exception e)
                {
                    observer.onError(e);
                }
            }
        }.subscribeOn(Schedulers.io());
    }

    private void updateEntireModel(Conference conference)
    {
        updateConferenceModelItem(conference, false);

        for (Participant participant : conference.getParticipants())
        {
            updateParticipantModelItem(participant, false);
            if (participant.getId().equals(participantId))
            {
                me = getParticipantById(participantId);
            }
        }
    }

    private void createModelItem(String id, String dto, boolean fire)
    {
        if (id.startsWith("/participants/"))
        {
            Participant participant = new Gson().fromJson(dto, Participant.class);
            createParticipantModelItem(participant, fire);
        }
        else if (id.startsWith("/messages/"))
        {
            Message message = new Gson().fromJson(dto, Message.class);
            if (message.isPersistent())
            {
                this.messages.add(message);
                //                this.index.set(id, message); // FIXME: Do we really need to index messages, since they are never deleted?
            }
            if (fire)
            {
                this.listener.onConferenceMessageReceived(message);
            }
        }
    }

    private void createParticipantModelItem(Participant participant, boolean fire)
    {
        if (participant.isOnline())
        {
            Participant newParticipant = new Participant(this, participant.getId(), participant.getName(), participant.getRole(), participant.getMedia(), participant.getSecondaryMedia());
            this.participants.add(newParticipant);
            if (fire)
            {
                this.listener.onParticipantJoined(participant);
            }
        }
    }

    private void updateModelItem(String location, String dto, boolean fire)
    {
        if ("/".equals(location))
        {
            Conference conference = new Gson().fromJson(dto, Conference.class);
            updateConferenceModelItem(conference, fire);
        }
        else if (location.startsWith("/participants/"))
        {
            Participant participant = new Gson().fromJson(dto, Participant.class);
            updateParticipantModelItem(participant, fire);
        }
    }

    private void updateConferenceModelItem(Conference conference, boolean fire)
    {
        this.id = conference.getId();
        this.profile = conference.getProfile();
        if (!Objects.equals(this.name, conference.getName()))
        {
            this.name = conference.getName();
            if (fire)
            {
                this.listener.onConferenceNameChanged(this.name);
            }
        }
        if (!Objects.equals(this.recording, conference.recording))
        {
            this.recording = conference.recording;
            if (fire)
            {
                if (this.recording.isStarted())
                {
                    this.listener.onConferenceRecordingStarted();
                }
                else
                {
                    this.listener.onConferenceRecordingStopped();
                }
            }
        }
    }

    private void updateParticipantModelItem(Participant participant, boolean fire)
    {
        if (participant.isOnline())
        {
            Participant savedParticipant = getParticipantById(participant.getId());
            if (savedParticipant != null)
            {
                savedParticipant.updateEntireModel(participant, listener);
            }
            else
            {
                this.createParticipantModelItem(participant, fire);
            }
        }
        else
        {
            this.deleteParticipantModelItem(participant.getId(), fire);
        }

    }


    private void deleteModelItem(String location, boolean fire)
    {
        if (location.startsWith("/participants/"))
        {
            String id = location.replace("/participants/", "");
            Participant participant = getParticipantById(id);
            if (participant != null)
            {
                participants.remove(participant);
                if (fire)
                {
                    this.listener.onParticipantExited(participant);
                }
            }
        }
    }

    private void deleteParticipantModelItem(String participantId, boolean fire)
    {
        Participant participant = getParticipantById(id);
        if (participant != null)
        {
            participants.remove(participant);
            if (fire)
            {
                this.listener.onParticipantExited(participant);
            }
        }
    }

    /**
     * Returns remote participant with the given ID or null, if remote participant with the given ID wasn't found.
     *
     * @return The remote participant or null if it wasn't found
     */
    public Participant getParticipantById(String participantId)
    {
        for (Participant participant : getParticipants())
        {
            if (participant.getId().equals(participantId))
            {
                return participant;
            }
        }
        return null;
    }

    /**
     * Returns the conference profile which defines the quality of the conference media stream and the quality of the
     * conference recording.
     *
     * @return The conference profile
     */
    public ConferenceProfile getProfile()
    {
        return profile;
    }

    /**
     * Returns personalized URL for downloading recording file. Any participant can get the URL, but only the one who
     * plays a role of {@link ParticipantRole#MODERATOR MODERATOR} or an application who has created the conference can actually used it for downloading
     * the recording file.
     * <p>
     * returns The personal URL of recording
     */
    public String getRecordingURL()
    {
        return this.url + "recording?access_token=" + this.participantToken;
    }

    /**
     * Checks whether the conference is at the moment being recorded or not.
     *
     * @returns The boolean value which indicates if the conference is at the moment being recorded or not
     */
    public boolean isRecording()
    {
        return recording.isStarted();
    }

    /**
     * Starts recording of the conference into a media file on the server. Only a participant who plays a role of
     * {@link ParticipantRole#MODERATOR MODERATOR} or an application who has created the conference can start the recording. The method is asynchronous
     * and returns a Observable<Void> that resolves when operation is completed.
     *
     * @return The Observable<Void> that resolves when the operation is completed
     */
    public Observable<Void> startRecording()
    {
        //TODO
        throw new IllegalArgumentException("Not implemented yet");
    }

    /**
     * Stops recording of the conference into a media file on the server. Only a participant who plays a role of
     * {@link ParticipantRole#MODERATOR MODERATOR} or an application who has created the conference can close the recording. The method is asynchronous
     * and returns a Observable<Void> that resolves when operation is completed.
     *
     * @return The Observable<Void> that resolves when the operation is completed
     */
    public Observable<Void> stopRecording()
    {
        //TODO
        throw new IllegalArgumentException("Not implemented yet");
    }

    /**
     * Exits conference on behalf of the local participant. The exiting is quite synchronous operation which
     * assumes closing the connection with the server, stopping publications and subscriptions.
     */
    public void exit()
    {
        Log.d(TAG, "Exit conference:  " + id);

        if (ended)
        {
            Log.w(TAG, "Exit conference. Already ended.");
            return;
        }

        if (this.ws != null)
        {
            this.ended = true;
            for(Participant participant : participants)
            {
                participant.stop();
            }
            subscription.close();
            me.stop();

            Log.d(TAG, "Close websocket with code 1000");
            ws.close(1000, null);
            ws = null;
        }
    }
}
