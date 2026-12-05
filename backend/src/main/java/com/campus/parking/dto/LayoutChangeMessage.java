package com.campus.parking.dto;

/**
 * Broadcast on /topic/layout whenever an admin action changes the shape of
 * the data (a lot/node/spot was created, edited, or deleted) — as opposed
 * to /topic/spots, which only carries individual status changes. Clients
 * (the driver dashboard, and any other open admin/designer tabs) treat
 * this as "something structural changed, re-fetch" rather than trying to
 * patch in a diff.
 */
public class LayoutChangeMessage {
    private String event = "REFRESH";

    public LayoutChangeMessage() {
    }

    public LayoutChangeMessage(String event) {
        this.event = event;
    }

    public String getEvent() {
        return event;
    }

    public void setEvent(String event) {
        this.event = event;
    }
}
