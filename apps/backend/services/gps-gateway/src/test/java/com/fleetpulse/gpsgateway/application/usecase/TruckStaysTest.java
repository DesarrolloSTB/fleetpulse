package com.fleetpulse.gpsgateway.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.gpsgateway.application.usecase.TruckStory.Part;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** The situations of FTW-352. The driver answers the truth, and the map never leaves the truck for long. */
class TruckStaysTest {
    private static final Part TRIP = new Part(15, 60);
    private static final Part JAM = new Part(1, 14).gpsDead();
    private static final Part SLOW = new Part(3, 3).gpsDead();

    static List<Arguments> situations() {
        return List.of(
                story("A trip with a healthy GPS", 0, new Part(40, 60)),
                story("The GPS fails on the road and comes back", 0, TRIP, new Part(20, 60).gpsDead(), TRIP),
                story("Parks and walks away", 0, TRIP, Part.parked(9), Part.parked(60).phoneHome(5)),
                story("Parks and takes a taxi", 1, TRIP, Part.parked(9), Part.parked(45).phoneHome(45)),
                story("Turns the phone on at home, with a silent GPS", 0,
                        TRIP.phoneOff(), Part.parked(60).gpsDead().phoneOff().phoneHome(45), Part.parked(60).gpsDead()),
                story("Turns it on at home and then off", 0,
                        TRIP.phoneOff(), Part.parked(60).gpsDead().phoneOff().phoneHome(45),
                        Part.parked(10).gpsDead(), Part.parked(60).gpsDead().phoneOff()),
                story("A GPS that was broken before the trip", 1,
                        new Part(1, 0).phoneOff(), new Part(3, 60).gpsDead().phoneOff(), new Part(50, 60).gpsDead()),
                story("A broken GPS: arrives and walks away", 0,
                        TRIP, new Part(30, 60).gpsDead(), Part.parked(10).gpsDead(),
                        Part.parked(60).gpsDead().phoneHome(5)),
                story("A broken GPS in a traffic jam", 0,
                        TRIP, new Part(15, 60).gpsDead(), JAM, SLOW, JAM, SLOW, JAM, SLOW, new Part(15, 50).gpsDead()),
                story("A broken GPS: stops for lunch and goes on", 1,
                        TRIP, new Part(15, 60).gpsDead(), Part.parked(30).gpsDead(), new Part(30, 60).gpsDead()),
                story("A healthy GPS, with the phone in another car", 0, new Part(40, 60).phoneHome(50)),
                story("The GPS is cut while the truck is parked", 1,
                        TRIP, Part.parked(20), Part.parked(10).gpsDead(), new Part(60, 60).gpsDead()),
                story("A broken GPS: leaves in another car", 1,
                        TRIP, new Part(30, 60).gpsDead(), Part.parked(15).gpsDead(),
                        Part.parked(45).gpsDead().phoneHome(45)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("situations")
    void theMapShowsTheTruckInItsPlace(String name, int questions, List<Part> parts) {
        TruckStory story = new TruckStory();
        parts.forEach(story::play);

        assertThat(story.metresAtTheEnd()).isLessThan(300);
        assertThat(story.minutesInAnotherPlace()).isLessThanOrEqualTo(4);
        assertThat(story.questions()).isEqualTo(questions);
    }

    private static Arguments story(String name, int questions, Part... parts) {
        return Arguments.of(name, questions, List.of(parts));
    }
}
