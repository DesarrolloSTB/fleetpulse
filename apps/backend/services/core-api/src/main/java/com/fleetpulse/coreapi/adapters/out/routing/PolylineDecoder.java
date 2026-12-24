package com.fleetpulse.coreapi.adapters.out.routing;

import java.util.ArrayList;
import java.util.List;

/** Decodes Google-style encoded polylines; Valhalla uses precision 6. */
final class PolylineDecoder {
    private PolylineDecoder() {
    }

    /** Returns [lon, lat] coordinate pairs in GeoJSON order. */
    static List<List<Double>> decode(String encoded, int precision) {
        double factor = Math.pow(10, precision);
        List<List<Double>> coordinates = new ArrayList<>();
        int index = 0;
        int lat = 0;
        int lon = 0;
        while (index < encoded.length()) {
            int[] latResult = next(encoded, index);
            index = latResult[1];
            lat += (latResult[0] & 1) != 0 ? ~(latResult[0] >> 1) : latResult[0] >> 1;
            int[] lonResult = next(encoded, index);
            index = lonResult[1];
            lon += (lonResult[0] & 1) != 0 ? ~(lonResult[0] >> 1) : lonResult[0] >> 1;
            coordinates.add(List.of(lon / factor, lat / factor));
        }
        return coordinates;
    }

    private static int[] next(String encoded, int start) {
        int index = start;
        int shift = 0;
        int result = 0;
        int value;
        do {
            value = encoded.charAt(index++) - 63;
            result |= (value & 0x1f) << shift;
            shift += 5;
        } while (value >= 0x20);
        return new int[] {result, index};
    }
}
