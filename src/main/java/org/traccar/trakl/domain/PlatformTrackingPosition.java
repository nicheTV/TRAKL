package org.traccar.trakl.domain;

import java.util.Date;

public record PlatformTrackingPosition(
        long id,
        Date fixTime,
        boolean valid,
        double latitude,
        double longitude,
        double speed,
        double course,
        double accuracy) {
}
