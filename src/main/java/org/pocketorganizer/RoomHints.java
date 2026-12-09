package org.pocketorganizer;

import android.content.Context;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class RoomHints {
    record Room(String title, String clue, String[] commands) {}
    private final Map<Integer, Room> rooms = new HashMap<>();
    private final Map<Integer, String> jokes = new HashMap<>();

    RoomHints(Context context) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                context.getAssets().open("room-hints.tsv"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] fields = line.split("\t", -1);
                if (fields.length != 4) throw new IOException("Invalid room hint row: " + line);
                int number = Integer.parseInt(fields[0]);
                String[] commands = fields[3].isEmpty() ? new String[0] : fields[3].split("\\|");
                rooms.put(number, new Room(fields[1], fields[2], commands));
            }
        } catch (IOException | NumberFormatException error) {
            android.util.Log.e("PocketOrganizer", "Could not read room hints", error);
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                context.getAssets().open("room-jokes.tsv"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] fields = line.split("\t", 2);
                if (fields.length != 2) throw new IOException("Invalid room joke");
                jokes.put(Integer.parseInt(fields[0]), fields[1]);
            }
        } catch (IOException | NumberFormatException error) {
            android.util.Log.e("PocketOrganizer", "Could not read room jokes", error);
        }
    }

    Room get(int number) { return rooms.get(number); }
    List<String> hintStages(int number, String objective) {
        List<String> lines = new ArrayList<>(3);
        String joke = jokes.get(number);
        Room room = rooms.get(number);
        if (joke != null) lines.add(joke);
        if (room != null) lines.add(room.clue());
        lines.add(number < 0 ? objective : "Next step. " + objective);
        return lines;
    }
}

