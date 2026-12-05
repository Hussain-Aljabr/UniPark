package com.campus.parking.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Broadcast on /topic/spots/deleted or /topic/lots/deleted whenever an
 * admin removes a spot or lot — just the id, so clients can drop it from
 * local state without a full re-fetch.
 *
 * lotId is only set for a spot deletion (null for a lot deletion, where
 * `id` already IS the lotId) — spotNum is only unique WITHIN a lot, so a
 * client watching more than one lot's worth of spot ids needs it to
 * avoid deleting the wrong lot's identically-numbered spot.
 *
 * spotId is the deleted spot's stable id; sent only on /topic/spots/deleted.
 */
public class DeletedMessage {

    private String id;
    private String lotId;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private Long spotId;

    public DeletedMessage() {
    }

    public DeletedMessage(String id) {
        this.id = id;
    }

    public DeletedMessage(String id, String lotId) {
        this.id = id;
        this.lotId = lotId;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Long getSpotId() {
        return spotId;
    }

    public void setSpotId(Long spotId) {
        this.spotId = spotId;
    }

    public String getLotId() {
        return lotId;
    }

    public void setLotId(String lotId) {
        this.lotId = lotId;
    }
}
