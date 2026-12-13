package dev.smp.crowdsim.scene;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class Script {
    private Script() { }

    public record Step(int tick, String command) { }
    public static final List<String> SHIPPED = List.of("entrance", "army", "duel");
    public static String fill(String command, String director) { return command.replace("@me", director); }
    public static String commandLine(String step, String director) {        String command = fill(step, director);
        return command.startsWith("!") ? command.substring(1).replaceFirst("^/", "") : "npctest " + command;
    }

    private static final double LONGEST_SECONDS = 600.0;

    public static List<Step> parse(List<String> lines) {        List<Step> steps = new ArrayList<>(lines.size());
        for (int i = 0; i < lines.size(); i++) {
            String[] part = lines.get(i).strip().split("\\s+", 2);
            try {
                double seconds = Double.parseDouble(part[0]);
                String command = part.length < 2 ? "" : part[1].replaceFirst("^/?(npctest\\s+)?", "");

                if (!(seconds >= 0.0 && seconds <= LONGEST_SECONDS) || command.isBlank() || command.startsWith("script")
                        || command.contains("npctest script"))
                    throw new IllegalArgumentException();
                steps.add(new Step((int) Math.round(seconds * 20.0), command));
            } catch (IllegalArgumentException failure) {
                throw new IllegalArgumentException("line " + (i + 1) + " is not \"seconds command\": " + lines.get(i));
            }
        }
        steps.sort(Comparator.comparingInt(Step::tick));
        return steps;
    }
}
