package preflight;

/** What a run reports while it works: one line of the checklist after the other. */
interface Job {
    enum Step {
        FILE("Game file"), TRACK("Data track"), PROGRAM("Program"), SOURCE("Source code"),
        IMAGE("Program data"), DISC("Disc files"), CHECK("Cross-check");
        final String title;
        Step(String title) { this.title = title; }
    }

    void start(Step s);
    /** done of total, for the line that is running */
    void progress(Step s, long done, long total);
    void done(Step s, String answer);
    void skipped(Step s, String answer);
    boolean cancelled();

    /** A run that ends with something the person can act on: what is wrong, and what to do. */
    final class Problem extends Exception {
        final String todo;
        Problem(String what, String todo) { super(what); this.todo = todo; }
        Problem(String what, String todo, Throwable cause) { super(what, cause); this.todo = todo; }
    }

    final class Cancelled extends RuntimeException {
        Cancelled() { super("cancelled", null, false, false); }
    }

    /** says nothing and never stops */
    Job QUIET = new Job() {
        @Override public void start(Step s) { }
        @Override public void progress(Step s, long done, long total) { }
        @Override public void done(Step s, String answer) { }
        @Override public void skipped(Step s, String answer) { }
        @Override public boolean cancelled() { return false; }
    };

    static void check(Job j) { if (j.cancelled()) throw new Cancelled(); }
}
