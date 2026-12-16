package com.mind.api.sdk;

import android.util.Log;

/**
 * SessionOptions class represents a set of configuration options for a {@link Session participation session}. The
 * default constructor creates an instance of SessionOptions class with the default values for all configuration
 * options. If necessary, you can change any default value before passing the instance to the static
 * {@link MindSDK#join(String, String, SessionOptions) join} method of {@link MindSDK} class:
 *
 * <pre>
 * String conferenceURI = "https://api.mind.com/&lt;APPLICATION_ID&gt;/&lt;CONFERENCE_ID&gt;";
 * String participantToken = "&lt;PARTICIPANT_TOKEN&gt;";
 * SessionOptions options = new SessionOptions();
 * options.setStunServer("stun:stun.l.google.com:19302");
 * MindSDK.join(conferenceURI, participantToken, options).thenAccept(session -> {
 *     ...
 * });
 * </pre>
 */
public class SessionOptions {

    // TODO: Replace `Boolean` with `boolean` in Mind Android SDK 6.0.0
    private Boolean useVp9ForSendingVideo;
    private String stunServerURL;
    private String turnServerURL;
    private String turnServerUsername;
    private String turnServerPassword;
    private boolean forceTurn;

    public SessionOptions() {
        this.useVp9ForSendingVideo = false;
        this.stunServerURL = null;
        this.turnServerURL = null;
        this.turnServerUsername = null;
        this.turnServerPassword = null;
        this.forceTurn = false;
    }

    SessionOptions(SessionOptions options) {
        this.useVp9ForSendingVideo = options.isUseVp9ForSendingVideo();
        this.stunServerURL = options.getStunServerURL();
        this.turnServerURL = options.getTurnServerURL();
        this.turnServerUsername = options.getTurnServerUsername();
        this.turnServerPassword = options.getTurnServerPassword();
        this.forceTurn = options.isForceTurn();
    }

    /**
     * Sets whether VP9 codec should be used for sending video or not. If `true` then any outgoing video will be
     * encoded with VP9 in SVC mode, otherwise — with VP8 in simulcast mode. The default value is `false`.
     *
     * @param useVp9ForSendingVideo Whether VP9 codec should be used for sending video or not.
     *
     * TODO: Replace `Boolean` with `boolean` in Mind Android SDK 6.0.0
     */
    public void setUseVp9ForSendingVideo(Boolean useVp9ForSendingVideo) {
        this.useVp9ForSendingVideo = useVp9ForSendingVideo;
    }

    /**
     * Sets a STUN server which should be used for establishing a participation session. If it is set and if it is not
     * `null`, then Mind Android SDK will try to gather and use a reflexive Ice candidates for establishing the
     * participant session.
     *
     * @param stunServerURL The URL for connecting to the STUN server.
     */
    public void setStunServer(String stunServerURL) {
        this.stunServerURL = stunServerURL;
    }

    /**
     * Sets a TURN server which should be used for establishing a participation session. If it is set and if it is not
     * `null`, then Mind Android SDK will try to gather and use a relay Ice candidates for establishing the participant
     * session. If `forceTurn` is `true`, then Mind Android SDK will use relay Ice candidates only, i.e. the
     * participation session will always be established through the TURN server, and if the TURN server is not
     * reachable, the participation session won't be established at all. The `forceTurn` argument is ignored if the
     * TURN server is `null`.
     *
     * @param turnServerURL The URL for connecting to the TURN server.
     * @param turnServerUsername The username for connecting to the TURN server.
     * @param turnServerPassword The password for connecting to the TURN server.
     * @param forceTurn Whether relay Ice candidates only should be used or not.
     */
    public void setTurnServer(String turnServerURL, String turnServerUsername, String turnServerPassword, boolean forceTurn) {
        this.turnServerURL = turnServerURL;
        this.turnServerUsername = turnServerUsername;
        this.turnServerPassword = turnServerPassword;
        this.forceTurn = forceTurn;
    }

    /**
     * @deprecated Use {@link SessionOptions#setTurnServer(String, String, String, boolean)} instead.
     */
    @Deprecated
    public void setTurnServer(String turnServerURL, String turnServerUsername, String turnServerPassword) {
        Log.w("MindSDK", SessionOptions.class.getSimpleName() + ".setTurnServer(String, String, String) is deprecated and will be removed in the Mind Android SDK 6.0.0");
        setTurnServer(turnServerURL, turnServerUsername, turnServerPassword, false);
    }

    Boolean isUseVp9ForSendingVideo() {
        return useVp9ForSendingVideo;
    }

    String getStunServerURL() {
        return stunServerURL;
    }

    String getTurnServerURL() {
        return turnServerURL;
    }

    String getTurnServerUsername() {
        return turnServerUsername;
    }

    String getTurnServerPassword() {
        return turnServerPassword;
    }

    boolean isForceTurn() {
        return forceTurn;
    }

}
