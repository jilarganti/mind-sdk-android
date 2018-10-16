package com.mind.api.sdk;


import com.google.gson.annotations.SerializedName;

/**
 * ParticipantRole enumerates all available roles that can be assigned to {@link Participant}. The role defines a set
 * of permissions that assignee is granted. Currently there are only three roles: {@link ParticipantRole#MODERATOR}, {@link ParticipantRole#SPEAKER} and {@link ParticipantRole#ATTENDEE}.
 * Any of them can be assigned to any participant at any time with a help of {@link Participant#setRole} method but only
 * if it is called by the participant who is already playing the role of `MODERATOR` or by the application.
 */

public enum ParticipantRole
{
    /**
     * The `ATTENDEE` can read everything but can write almost nothing: he can join and leave the conference, can
     * change his own name, and finally can subscribe to and unsubscribe from media streams.
     */
    @SerializedName("attendee")
    ATTENDEE("attendee"),

    /**
     * The `SPEAKER` has all the permissions of `ATTENDEE`. The only difference is that `SPEAKER` not only able to
     * subscribe to and unsubscribe from media streams, he also allowed to publish and unpublish his own media streams.
     */
    @SerializedName("speaker")
    SPEAKER("speaker"),

    /**
     * The `MODERATOR` is allowed to do whatever he likes: he can invite and expel participants, can change a name and
     * a role of any body, can control conference recording, can end the conference at any time, etc.
     */
    @SerializedName("moderator")
    MODERATOR("moderator");

    private final String name;

    private ParticipantRole(String name)
    {
        this.name = name;
    }

    public String toString()
    {
        return this.name;
    }
}
