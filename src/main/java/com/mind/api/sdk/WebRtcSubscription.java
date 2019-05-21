package com.mind.api.sdk;

import android.content.Context;
import android.util.Log;

import org.webrtc.VideoTrack;

import java.util.concurrent.TimeUnit;

import io.reactivex.Observable;
import io.reactivex.Observer;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;

class WebRtcSubscription
{
    private static final String TAG = "mind.WebRtcSubscription";

    private Connection connection;

    private String url;
    private String token;

    private Observer<? super VideoTrack> videoTrackObserver;

    WebRtcSubscription(String url, String token)
    {
        this.url = url;
        this.token = token;
    }

    //    Observable<VideoTrack> open(Context context, String token, StreamingMode mode)
    //    {
    //        this.token = token;
    //        return this.open(context, token, mode, null);
    //    }

    Observable<VideoTrack> open(Context context, StreamingMode mode)
    {
        return this.open(context, token, mode, null);
    }

    Observable<VideoTrack> open(Context context, String token, StreamingMode mode, ConferenceLayout layout)
    {
        Log.d(TAG, "Subscribe to: " + url);
        return new Observable<VideoTrack>()
        {
            @Override
            protected void subscribeActual(Observer<? super VideoTrack> observer)
            {
                videoTrackObserver = observer;
                openInternal(0, context, token, mode, layout).subscribe(videoTrack -> videoTrackObserver.onNext(videoTrack));
            }
        }.subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread());
    }

    private Observable<VideoTrack> openInternal(int initialRecoverDelay, Context context, String token, StreamingMode mode, ConferenceLayout layout)
    {
        Log.d(TAG, "Subscribe internal to: " + url);
        return new Observable<VideoTrack>()
        {
            private transient int recoverDelay = initialRecoverDelay;

            @Override
            protected void subscribeActual(Observer<? super VideoTrack> observer)
            {
                connection = new Connection(context);
                connection.setStateChangeCallback((id, state, error) ->
                {
                    Log.d(TAG, "State: " + state);
                    switch (state)
                    {
                        case RUNNING:
                            observer.onNext(connection.getRemoteVideoTrack());
                            recoverDelay = 0;
                            break;
                        case CONNECTING_FAILED:
                        case RUNNING_FAILED:
                            recoverDelay = Math.min(recoverDelay + 1, 10);
                            Log.w(TAG, "WebRTC subscription to `" + url + "` failed, but it will be recovered in " + recoverDelay + " seconds");
                            close();
                            openInternal(recoverDelay, context, token, mode, layout).delaySubscription(recoverDelay, TimeUnit.SECONDS).subscribe(videoTrack -> videoTrackObserver.onNext(videoTrack));
                            break;
                    }
                });
                connection.enableAudioVideo(mode);
                connection.setLayout(layout);
                connection.start(url + "/subscribe", token, Connection.PubSubPattern.SUBSCRIBE);
            }
        }.subscribeOn(Schedulers.newThread()).observeOn(AndroidSchedulers.mainThread());
    }

    boolean isClosed()
    {
        return connection.getState() == Connection.State.CONNECTING_FAILED || connection.getState() == Connection.State.CONNECTING_FAILED || connection.getState() == Connection.State.IDLE;
    }

    StreamingMode getMode()
    {
        return new StreamingMode(connection.videoEnabled(), connection.audioEnabled());
    }

    VideoTrack getVideoTrack()
    {
        return connection.getRemoteVideoTrack();
    }

    void close()
    {
        Log.d(TAG, "Close subscription");
        if (connection != null && connection.getState() != Connection.State.IDLE)
        {
            Log.d(TAG, "Close subscription for connection: " + connection.getId());
            connection.stop();
        }
    }
}
