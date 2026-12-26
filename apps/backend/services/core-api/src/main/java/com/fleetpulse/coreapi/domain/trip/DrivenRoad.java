package com.fleetpulse.coreapi.domain.trip;

import java.util.ArrayList;
import java.util.List;

/** The road that a vehicle really drove, and if a long part of it was far from the roads that are known (FTW-335). */
public final class DrivenRoad {

    /** The same distance as the off route alert. */
    private static final int FAR_METRES = 500;
    /** Less than this is a stop for fuel or food, not another way. */
    private static final int OTHER_WAY_METRES = 5_000;
    /** One point each 200 metres draws the road well, and a parked vehicle adds nothing. */
    private static final int STEP_METRES = 200;
    /** A part without signal, or one wrong position, does not count as a long part. */
    private static final int MAX_STEP_METRES = 1_000;

    private final List<LineString> known;
    private final List<List<Double>> points = new ArrayList<>();
    private double farMetres;
    private boolean otherWay;

    public DrivenRoad(List<LineString> known) {
        this.known = known.stream().filter(LineString::isRoad).toList();
    }

    public void accept(double lat, double lon) {
        double step = points.isEmpty() ? 0 : GeoDistance.metres(points.getLast().get(1), points.getLast().get(0), lat, lon);
        if (!points.isEmpty() && step < STEP_METRES) return;
        boolean far = GeoDistance.metresToNearest(lat, lon, known) > FAR_METRES;
        // The drive to the first place is not part of the route.
        if (points.isEmpty() && far) return;
        points.add(List.of(lon, lat));
        farMetres = far ? farMetres + Math.min(step, MAX_STEP_METRES) : 0;
        otherWay |= farMetres >= OTHER_WAY_METRES;
    }

    public boolean isOtherWay() {
        return otherWay;
    }

    /** From A to B, also when the trip went from B to A. */
    public LineString line(boolean reversed) {
        return new LineString(reversed ? points.reversed() : points);
    }
}
