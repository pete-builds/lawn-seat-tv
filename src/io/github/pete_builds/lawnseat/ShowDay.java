package io.github.pete_builds.lawnseat;

import java.time.ZoneId;
import java.time.ZonedDateTime;

/** The show date in New York. Until 6am by the clock it is still last night's show. */
final class ShowDay {
    private ShowDay() {}

    static String at(ZonedDateTime when) {
        ZonedDateTime there = when.withZoneSameInstant(ZoneId.of("America/New_York"));
        return there.toLocalDate().minusDays(there.getHour() < 6 ? 1 : 0).toString();
    }
}
