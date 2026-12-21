package com.paodao.safeprobe;

/** Advisory text review only; does not identify, execute, or certify any game action. */
public final class RouteStageReview {
    public enum Status { OK, INVALID_ACTIONS, INVALID_TEXT, COUNT_MISMATCH, INVALID_STAGE, EXIT_MISSING, NON_EXIT_AFTER_EXIT }
    public static final class Result {
        public final Status status;
        /** One-based compiled action index, or zero if not associated with a single action. */
        public final int actionIndex;
        public final int actionCount,moveCount,searchCount,exitCount,otherCount;
        private Result(Status status,int index,int size,int move,int search,int exit,int other) {
            this.status=status; actionIndex=index; actionCount=size; moveCount=move; searchCount=search; exitCount=exit; otherCount=other;
        }
    }
    private static final int MAX_TEXT=1000;
    private RouteStageReview() { }
    private static Result reject(Status status,int index,int count) { return new Result(status,index,count,0,0,0,0); }
    /** Each supplied stage labels a compiled action, not a source line. Classification is user-provided. */
    public static Result review(String actions,String stages) {
        CompiledPlan plan;
        try { plan=CompiledPlan.compile(actions); }
        catch (IllegalArgumentException e) { return reject(Status.INVALID_ACTIONS,0,0); }
        int count=plan.size();
        if (stages==null || stages.length()>MAX_TEXT) return reject(Status.INVALID_TEXT,0,count);
        String[] lines=stages.split("\\R",-1);
        if (lines.length!=count) return reject(Status.COUNT_MISMATCH,0,count);
        int move=0,search=0,exit=0,other=0,firstOutOfOrder=0; boolean exiting=false;
        for (int i=0;i<count;i++) {
            String label=lines[i].trim();
            boolean isExit=label.equals("撤离");
            if (!isExit && !label.equals("移动") && !label.equals("搜索") && !label.equals("其他"))
                return reject(Status.INVALID_STAGE,i+1,count);
            if (exiting && !isExit && firstOutOfOrder==0) firstOutOfOrder=i+1;
            if (isExit) { exit++; exiting=true; }
            else if (label.equals("移动")) move++;
            else if (label.equals("搜索")) search++;
            else other++;
        }
        if (firstOutOfOrder!=0) return reject(Status.NON_EXIT_AFTER_EXIT,firstOutOfOrder,count);
        if (!exiting) return reject(Status.EXIT_MISSING,0,count);
        return new Result(Status.OK,0,count,move,search,exit,other);
    }
}
