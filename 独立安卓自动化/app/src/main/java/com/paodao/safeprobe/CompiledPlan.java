package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Validated in-memory representation; no I/O, timing or device execution. */
public final class CompiledPlan {
    public enum Kind { TAP, SWIPE, WAIT }
    public static final class Action {
        public final Kind kind;
        public final int sourceLine;
        public final String source;
        private final int[] arguments;
        private Action(Kind kind, int sourceLine, String source, int[] arguments) {
            this.kind = kind; this.sourceLine = sourceLine; this.source = source;
            this.arguments = arguments.clone();
        }
        public int argument(int index) { return arguments[index]; }
        public int argumentCount() { return arguments.length; }
    }
    private final List<Action> actions;
    private CompiledPlan(List<Action> actions) {
        this.actions = Collections.unmodifiableList(new ArrayList<>(actions));
    }
    public static CompiledPlan compile(String draft) {
        String error = ActionPlan.validate(draft);
        if (error != null) throw new IllegalArgumentException(error);
        List<Action> result = new ArrayList<>();
        String[] lines = draft.split("\\R", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            String[] tokens = line.split("\\s+");
            Kind kind = Kind.valueOf(tokens[0].toUpperCase(Locale.ROOT));
            int[] args = new int[tokens.length - 1];
            for (int j = 1; j < tokens.length; j++) args[j - 1] = Integer.parseInt(tokens[j]);
            result.add(new Action(kind, i + 1, line, args));
        }
        return new CompiledPlan(result);
    }
    public int size() { return actions.size(); }
    public Action action(int index) { return actions.get(index); }

    /** Maps 0–100 to an explicit inclusive pixel interval; caller must verify bounds. */
    public static int coordinate(int percent, int start, int length) {
        if (percent < 0 || percent > 100 || start < 0 || length < 1 ||
                (long) start + length - 1 > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid coordinate or bounds");
        }
        return (int) (start + ((long) (length - 1) * percent + 50) / 100);
    }
}
