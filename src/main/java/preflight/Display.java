package preflight;

import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The checklist: what is still to do in blue, what is done in green, what went wrong in amber. */
final class Display extends JComponent {
    private enum State { TODO, RUNNING, DONE, SKIPPED, FAILED }
    private static final Map<Job.Step, String> ACTION = Map.of(Job.Step.FILE, "open", Job.Step.TRACK, "read", Job.Step.PROGRAM, "confirm",
        Job.Step.SOURCE, "unlock", Job.Step.IMAGE, "write", Job.Step.DISC, "copy", Job.Step.CHECK, "compare");
    private static final int PAD = 24, ROW = 32;

    private final Map<Job.Step, State> state = new EnumMap<>(Job.Step.class);
    private final Map<Job.Step, String> answer = new EnumMap<>(Job.Step.class);
    private double part;
    private String headline = "", detail = "";
    private Color headlineColor = Look.WHITE;
    private final Font row = Look.MONO.deriveFont(16f), title = Look.MONO_BOLD.deriveFont(16f), text = Look.TEXT.deriveFont(14f);

    Display() {
        setOpaque(true);
        reset(true);
    }

    @Override public Dimension getPreferredSize() { return new Dimension(672, PAD + 40 + Job.Step.values().length * ROW + 96 + PAD); }

    void reset(boolean withDisc) {
        for (Job.Step s : Job.Step.values()) { state.put(s, State.TODO); answer.put(s, ACTION.get(s)); }
        if (!withDisc) skipped(Job.Step.DISC, "left out");
        part = 0;
        changed();
    }
    void start(Job.Step s) { state.put(s, State.RUNNING); part = 0; changed(); }
    void progress(Job.Step s, double p) { if (state.get(s) == State.RUNNING) { part = p; repaint(); } }
    void done(Job.Step s, String a, boolean caution) { state.put(s, caution ? State.FAILED : State.DONE); answer.put(s, a); changed(); }
    void skipped(Job.Step s, String a) { state.put(s, State.SKIPPED); answer.put(s, a); changed(); }
    void failed() {
        for (Job.Step s : Job.Step.values()) if (state.get(s) == State.RUNNING) { state.put(s, State.FAILED); answer.put(s, "stopped"); }
        changed();
    }
    void say(String headline, String detail, Color c) { this.headline = headline; this.detail = detail; headlineColor = c; changed(); }

    private void changed() {
        StringBuilder b = new StringBuilder();
        for (Job.Step s : Job.Step.values()) b.append(s.title).append(": ").append(answer.get(s)).append(". ");
        getAccessibleContext().setAccessibleDescription(b + headline + " " + detail);
        repaint();
    }

    @Override public AccessibleContext getAccessibleContext() {
        if (accessibleContext == null) {
            accessibleContext = new AccessibleJComponent() { @Override public AccessibleRole getAccessibleRole() { return AccessibleRole.PANEL; } };
            accessibleContext.setAccessibleName("Checklist");
        }
        return accessibleContext;
    }

    @Override protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        int w = getWidth(), x0 = PAD, x1 = w - PAD, y = PAD;
        g.setColor(Look.SCREEN);
        g.fillRect(0, 0, w, getHeight());

        g.setFont(title);
        FontMetrics tm = g.getFontMetrics();
        String t = "PROPELLER ARENA V1.006";
        g.setColor(Look.WHITE);
        g.drawString(t, x0, y + tm.getAscent());
        Look.bar(g, x0, y + tm.getAscent() + 5, tm.stringWidth(t), 1);     // titles on such a screen are underlined

        y += 40;
        g.setFont(row);
        FontMetrics m = g.getFontMetrics();
        int cell = m.charWidth('0'), cols = (x1 - x0) / cell;
        for (Job.Step s : Job.Step.values()) {
            State st = state.get(s);
            int base = y + (ROW + m.getAscent() - m.getDescent()) / 2;
            Color c = switch (st) { case DONE -> Look.OK; case SKIPPED -> Look.DIM; case FAILED -> Look.CAUTION; default -> Look.TODO; };
            String a = st == State.RUNNING ? (part > 0 ? (int) (part * 100) + "%" : "...") : answer.get(s).toUpperCase(Locale.ROOT);
            String n = s.title.toUpperCase(Locale.ROOT);
            g.setColor(c);
            cells(g, n, x0, base, cell);
            g.setColor(st == State.RUNNING ? Look.WHITE : c);
            cells(g, a, x0 + (cols - a.length()) * cell, base, cell);
            g.setColor(st == State.TODO || st == State.RUNNING ? c : Look.DIM);
            int from = n.length() + 1, to = cols - a.length() - 1;
            for (int k = from; k < to; k++) g.drawString(".", x0 + k * cell, base);
            if (st == State.RUNNING) {
                g.setColor(Look.TRACK);
                Look.bar(g, x0, y + ROW - 4, x1 - x0, 2);
                g.setColor(Look.TODO);
                Look.bar(g, x0, y + ROW - 4, (x1 - x0) * part, 2);
            }
            y += ROW;
        }

        y += 16;
        g.setFont(text);
        FontMetrics f = g.getFontMetrics();
        g.setColor(headlineColor);
        y = lines(g, f, headline, x0, y, x1 - x0, 2);
        g.setColor(Look.WHITE);
        lines(g, f, detail, x0, y, x1 - x0, 3);
        g.dispose();
    }

    /** one letter in each cell, as on a real one: the answers end in one line */
    private static void cells(Graphics2D g, String s, int x, int y, int cell) {
        for (int k = 0; k < s.length(); k++) if (s.charAt(k) != ' ') g.drawString(s.substring(k, k + 1), x + k * cell, y);
    }

    private static int lines(Graphics2D g, FontMetrics f, String s, int x, int y, int w, int most) {
        for (String l : wrap(f, s, w, most)) { g.drawString(l, x, y + f.getAscent()); y += 22; }
        return y;
    }

    private static List<String> wrap(FontMetrics f, String s, int w, int most) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            while (f.stringWidth(word) > w) {                              // a long path is broken where it has to be
                int k = word.length();
                while (k > 1 && f.stringWidth(word.substring(0, k)) > w) k--;
                if (line.length() > 0) { out.add(line.toString()); line.setLength(0); }
                out.add(word.substring(0, k));
                word = word.substring(k);
            }
            if (line.length() > 0 && f.stringWidth(line + " " + word) > w) { out.add(line.toString()); line.setLength(0); }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) out.add(line.toString());
        return out.size() > most ? out.subList(0, most) : out;
    }
}
