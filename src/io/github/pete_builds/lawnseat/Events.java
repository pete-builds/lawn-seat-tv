package io.github.pete_builds.lawnseat;

import java.io.BufferedReader;
import java.io.IOException;

/** Splits a server's event stream into messages. No Android here, so it can be tested. */
final class Events {
    private Events() {}

    /** The next event's data, or null at the end. A server may send notices before its answer. */
    static String next(BufferedReader in) throws IOException {
        StringBuilder data = new StringBuilder();
        for (String line = in.readLine(); line != null; line = in.readLine()) {
            if (line.startsWith("data:")) {
                if (data.length() > 0) data.append('\n');
                data.append(line.substring(line.startsWith("data: ") ? 6 : 5));
            } else if (line.isEmpty() && data.length() > 0) {
                return data.toString();
            }
        }
        return data.length() > 0 ? data.toString() : null;
    }
}
