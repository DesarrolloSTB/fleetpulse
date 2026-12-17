package com.fleetpulse.gpsgateway.adapters.in.tcp;

import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import java.net.ProtocolException;
import java.nio.ByteBuffer;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/** The first 18 bytes of a location packet and of an alarm packet. */
record Gt06Location(Instant recordedAt, double lat, double lon, double speedKmh, double course) {
    private static final int SIZE = 18;
    private static final double UNITS_PER_DEGREE = 1_800_000;
    private static final int COURSE = 0x03FF;
    private static final int NORTH = 0x0400;
    private static final int WEST = 0x0800;
    private static final int GPS_FIX = 0x1000;

    static Gt06Location of(ByteBuffer content) throws ProtocolException {
        if (content.capacity() < SIZE) {
            throw new ProtocolException("GT06 location too short");
        }
        int flags = content.getShort(16);
        if ((flags & GPS_FIX) == 0) {
            throw new InvalidPositionException("The tracker has no GPS fix");
        }
        double lat = content.getInt(7) / UNITS_PER_DEGREE;
        double lon = content.getInt(11) / UNITS_PER_DEGREE;
        return new Gt06Location(date(content),
                (flags & NORTH) == 0 ? -lat : lat,
                (flags & WEST) == 0 ? lon : -lon,
                Byte.toUnsignedInt(content.get(15)),
                flags & COURSE);
    }

    /** Year (from 2000), month, day, hour, minute and second, in UTC. */
    private static Instant date(ByteBuffer content) {
        try {
            return LocalDateTime.of(2000 + content.get(0), content.get(1), content.get(2),
                    content.get(3), content.get(4), content.get(5)).toInstant(ZoneOffset.UTC);
        } catch (DateTimeException e) {
            throw new InvalidPositionException("The tracker sent an impossible date");
        }
    }
}
