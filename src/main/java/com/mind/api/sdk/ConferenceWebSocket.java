package com.mind.api.sdk;

import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

import javax.annotation.concurrent.ThreadSafe;
import java.util.Objects;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

@ThreadSafe
class ConferenceWebSocket {

    private final ConferenceContext context;
    private final String uri;

    private WebSocket ws;
    private Future<?> pingFuture;
    private boolean stagnated;

    ConferenceWebSocket(ConferenceContext context, String uri) {
        this.context = context;
        this.uri = uri;
    }

    void onOpened() {}

    void onMessageReceived(String message) {}

    void onStagnated() {}

    void onRecovered() {}

    void onClosed(int code) {}

    void open() {
        context.execute(() -> {
            close(false);
            ws = context.newWebSocket(new Request.Builder().url(uri).build(), new WebSocketListener() {

                @Override
                public void onOpen(WebSocket ws, Response response) {
                    context.execute(() -> {
                        if (ConferenceWebSocket.this.ws == ws) {
                            onMessage(ws, "pong");
                            ConferenceWebSocket.this.onOpened();
                        }
                    });
                }

                @Override
                public void onMessage(WebSocket ws, String text) {
                    context.execute(() -> {
                        if (ConferenceWebSocket.this.ws == ws) {
                            if (stagnated) {
                                stagnated = false;
                                ConferenceWebSocket.this.onRecovered();
                            }
                            if (pingFuture != null) {
                                pingFuture.cancel(false);
                            }
                            pingFuture = context.schedule(() -> {
                                ws.send("ping");
                                pingFuture = context.schedule(() -> {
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
                public void onClosed(WebSocket ws, int code, String reason) {
                    context.execute(() -> {
                        if (ConferenceWebSocket.this.ws == ws) {
                            close(false);
                            ConferenceWebSocket.this.onClosed(code);
                        }
                    });
                }

            });
        });
    }

    void close() {
        close(true);
    }

    private void close(boolean close) {
        context.execute(() -> {
            if (ws != null) {
                if (pingFuture != null) {
                    pingFuture.cancel(false);
                }
                if (close) {
                    ws.close(1000, null);
                }
                ws = null;
            }
        });
    }

}
