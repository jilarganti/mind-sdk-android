package com.mind.api.sdk;

import android.content.Context;
import android.util.Log;

import org.webrtc.VideoTrack;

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
        return new Observable<VideoTrack>()
        {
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
                            break;
                        case CONNECTING_FAILED:
                        case RUNNING_FAILED:
                            observer.onError(new Exception("Connecting failed: " + error));
                            break;
                    }
                });
                connection.enableAudioVideo(mode);
                connection.setLayout(layout);
                connection.start(url, token, Connection.PubSubPattern.SUBSCRIBE);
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

    void stop()
    {
        if(connection != null && connection.getState() != Connection.State.IDLE)
        {
            connection.stop();
        }
    }
}
