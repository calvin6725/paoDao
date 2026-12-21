package com.paodao.safeprobe;

/** Builds a bounded local snapshot; no IO, no global touch state, no action coordinates. */
public final class TouchTraceReport {
    private TouchTraceReport() { }
    public static String create(TouchTrace trace,TouchLedger ledger,long snapshotUptimeMs) {
        if (trace==null || ledger==null || snapshotUptimeMs<0) throw new IllegalArgumentException("Invalid trace snapshot");
        StringBuilder out=new StringBuilder("PAODAO_TOUCH_TRACE_V1\n");
        out.append("Scope: app-owned view and callbacks delivered to this activity only.\n")
           .append("Not proof of input source, global release, cancellation, or emergency stop.\n")
           .append("Snapshot uptime ms: ").append(snapshotUptimeMs).append('\n')
           .append("Events after snapshot are not included. Consecutive MOVE events may be summarized.\n")
           .append("Original events discarded: ").append(trace.discarded()).append('\n')
           .append("View counts: active=").append(ledger.activeCount()).append(" down=").append(ledger.downCount())
           .append(" move=").append(ledger.moveCount()).append(" up=").append(ledger.upCount())
           .append(" cancel=").append(ledger.cancelCount()).append(" anomalies=").append(ledger.unknownCount()).append('\n');
        for (TouchTrace.Entry e:trace.entries()) {
            out.append(e.kind).append(" first_ms=").append(e.firstTimeMs).append(" last_ms=").append(e.timeMs)
               .append(" count=").append(e.count).append(" time_valid=").append(e.timeValid)
               .append(" active=").append(e.activeCount);
            if (e.pointerId>=0) out.append(" pointer_id=").append(e.pointerId);
            out.append('\n');
        }
        return out.toString();
    }
}
