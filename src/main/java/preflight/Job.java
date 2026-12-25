package preflight;

/** What a run reports while it works: one step after the other. */
interface Job {
    enum Step {
        FILE("Game file", "Looking at your copy of the game"), TRACK("Data track", "Taking the data track out of it"),
        PROGRAM("Program", "Checking which build it is"), SOURCE("Source code", "Writing the source code"),
        IMAGE("Program data", "Writing the program’s tables and texts"), DISC("Disc files", "Copying the disc’s files"),
        CHECK("Cross-check", "Checking what was saved");
        final String title, doing;
        Step(String title, String doing) { this.title = title; this.doing = doing; }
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
