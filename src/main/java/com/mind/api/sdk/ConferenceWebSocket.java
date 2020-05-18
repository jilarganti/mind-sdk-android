package com.mind.api.sdk;

import androidx.annotation.MainThread;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

import java.util.Objects;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

@MainThread
class ConferenceWebSocket {

    // Thread-Safety: all methods of `context` except `executeOnMainThread` are accessed on the main thread only
    private final ConferenceContext context;

    // Thread-Safety: accessed on the main thread only
    private WebSocket ws;
    private Future<?> pingFuture;
    private boolean stagnated;

    ConferenceWebSocket(ConferenceContext context) {
        this.context = context;
    }

    void onOpened() {}

    void onMessageReceived(String message) {}

    void onStagnated() {}

    void onRecovered() {}

    void onClosed(int code) {}

    void open() {
        close(false);
        ws = context.newWebSocket(new WebSocketListener() {

            @Override
            public void onOpen(WebSocket ws, Response response) {
                context.executeOnMainThread(() -> {
                    if (ConferenceWebSocket.this.ws == ws) {
                        onMessage(ws, "pong");
                        ConferenceWebSocket.this.onOpened();
                    }
                });
            }

            @Override
            public void onMessage(WebSocket ws, String text) {
                context.executeOnMainThread(() -> {
                    if (ConferenceWebSocket.this.ws == ws) {
                        if (stagnated) {
                            stagnated = false;
                            ConferenceWebSocket.this.onRecovered();
                        }
                        if (pingFuture != null) {
                            pingFuture.cancel(false);
                        }
                        pingFuture = context.scheduleOnMainThread(() -> {
                            ws.send("ping");
                            pingFuture = context.scheduleOnMainThread(() -> {
                                stagnated = true;
                                ConferenceWebSocket.this.onStagnated();
                            }, 5, TimeUnit.SECONDS);
                        }, 5, TimeUnit.SECONDS);
                        if (!Objects.equals(text, "pong")) {
                            ConferenceWebSocket.this.onMessageReceived(text);
                        }
                    }
                });
            }

            @Override
            public void onClosing(WebSocket ws, int code, String reason) {
                context.executeOnMainThread(() -> {
                    if (ConferenceWebSocket.this.ws == ws) {
                        close(false);
                        ConferenceWebSocket.this.onClosed(code);
                    }
                });
            }

            @Override
            public void onFailure(WebSocket ws, Throwable exception, Response response) {
                context.executeOnMainThread(() -> {
                    if (ConferenceWebSocket.this.ws == ws) {
                        close(false);
                        ConferenceWebSocket.this.onClosed(1006);
                    }
                });
            }

        });
    }

    void close() {
        close(true);
    }

    private void close(boolean close) {
        if (ws != null) {
            if (pingFuture != null) {
                pingFuture.cancel(false);
                pingFuture = null;
            }
            if (close) {
                ws.close(1000, null);
            }
            ws = null;
        }
    }

}
