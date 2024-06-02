package com.mind.api.sdk;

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
 * options.setUseVp9ForSendingVideo(true);
 * MindSDK.join(conferenceURI, participantToken, options).thenAccept(session -> {
 *     ...
 * });
 * </pre>
 */
public class SessionOptions {

    // TODO: Replace `Boolean` with `boolean` in Mind Android SDK 6.0.0
    private Boolean useVp9ForSendingVideo;

    public SessionOptions() {
        this.useVp9ForSendingVideo = false;
    }

    SessionOptions(SessionOptions options) {
        this.useVp9ForSendingVideo = options.isUseVp9ForSendingVideo();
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

    Boolean isUseVp9ForSendingVideo() {
        return useVp9ForSendingVideo;
    }

}
