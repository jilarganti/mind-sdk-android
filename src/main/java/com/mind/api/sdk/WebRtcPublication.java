package com.mind.api.sdk;

import android.content.Context;
import android.util.Log;

import org.webrtc.VideoCapturer;

import io.reactivex.Observable;
import io.reactivex.Observer;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;

class WebRtcPublication
{
    private static final String TAG = "mind.WebRtcPublication";

    private Connection connection;
    private String url;
    private String token;
    private VideoCapturer videoCapturer;

    WebRtcPublication(String url, String token)
    {
        this.url = url;
        this.token = token;
    }

    Observable<Void> open(Context context, StreamingMode mode, VideoCapturer videoCapturer)
    {
        return new Observable<Void>()
        {
            @Override
            protected void subscribeActual(Observer<? super Void> observer)
            {
                if (connection == null)
                {
                    connection = new Connection(context);
                }
                else
                {
                    connection.stop();
                }
                connection.setStateChangeCallback((id, state, error) ->
                {
                    Log.d(TAG, "State: " + state);
                    switch (state)
                    {
                        case RUNNING:
                            observer.onNext(null);
                            break;
                        case CONNECTING_FAILED:
                        case RUNNING_FAILED:
                            observer.onError(new Exception("Connecting failed: " + error));
                            break;
                    }
                });
                connection.enableAudioVideo(mode);
                connection.setVideoCapture(videoCapturer);
                connection.start(url, token, Connection.PubSubPattern.PUBLISH);
            }
        }.subscribeOn(Schedulers.newThread()).observeOn(AndroidSchedulers.mainThread());
    }

    void stop()
    {
        if (connection != null && connection.getState() != Connection.State.IDLE)
        {
            connection.stop();
        }
    }
}
