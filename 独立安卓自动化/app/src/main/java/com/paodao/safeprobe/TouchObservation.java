package com.paodao.safeprobe;

/** Compares View event counters only; never authenticates the source or proves system release. */
public final class TouchObservation {
    public enum Result { OBSERVED_PAIR, CANCELLED_OR_AMBIGUOUS, INCOMPLETE }
    private final int active, down, up, cancel, unknown;
    private TouchObservation(TouchLedger ledger) {
        active=ledger.activeCount(); down=ledger.downCount(); up=ledger.upCount();
        cancel=ledger.cancelCount(); unknown=ledger.unknownCount();
    }
    public static TouchObservation capture(TouchLedger ledger) {
        if (ledger == null) throw new IllegalArgumentException("missing ledger");
        return new TouchObservation(ledger);
    }
    public Result compare(TouchLedger ledger) {
        if (ledger == null) throw new IllegalArgumentException("missing ledger");
        // Require a clean baseline and exactly one new DOWN/UP pair with no cancellation.
        if (active != 0 || ledger.cancelCount() != cancel || ledger.unknownCount() != unknown ||
                ledger.downCount() < down || ledger.upCount() < up) return Result.CANCELLED_OR_AMBIGUOUS;
        if (ledger.downCount() == down + 1 && ledger.upCount() == up + 1 && ledger.activeCount() == 0)
            return Result.OBSERVED_PAIR;
        if (ledger.downCount() > down + 1 || ledger.upCount() > up + 1) return Result.CANCELLED_OR_AMBIGUOUS;
        return Result.INCOMPLETE;
    }
}
