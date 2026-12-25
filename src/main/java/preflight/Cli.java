package preflight;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** The same run without a window: java -jar preflight.jar GAME FOLDER [--no-disc-files] */
final class Cli {
    static int run(String[] args) {
        List<String> a = new ArrayList<>(List.of(args));
        boolean disc = !a.remove("--no-disc-files");
        if (a.size() != 2) {
            System.err.println("preflight GAME FOLDER [--no-disc-files]\n  GAME    the .7z, .zip, .gdi, its folder or track03.bin\n  FOLDER  where the source goes");
            return 2;
        }
        Job job = new Job() {
            int shown = -1;
            @Override public void start(Step s) { shown = -1; }
            @Override public void progress(Step s, long done, long total) {
                int p = total <= 0 ? 0 : (int) (done * 10 / total);
                if (p != shown && p < 10) { shown = p; System.out.println("  " + s.title + " " + p * 10 + "%"); }
            }
            @Override public void done(Step s, String answer) { System.out.println(s.title + ": " + answer); }
            @Override public void skipped(Step s, String answer) { System.out.println(s.title + ": " + answer); }
            @Override public boolean cancelled() { return false; }
        };
        try {
            Runner.Result r = new Runner(job).run(new File(a.get(0)), new File(a.get(1)), disc);
            for (String d : r.differing()) System.out.println("  not the same as in the dump this was made from: " + d);
            System.out.println("Saved in " + r.folder());
            return 0;
        } catch (Job.Problem e) {
            System.err.println(e.getMessage() + "\n" + e.todo);
        } catch (IOException e) {
            System.err.println("Stopped: " + e.getMessage());
        }
        return 1;
    }
}
