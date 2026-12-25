package preflight;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FileDialog;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.dnd.DropTargetEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TooManyListenersException;
import java.util.prefs.Preferences;

/** The window: pick the game, pick a folder, get the source. */
final class App {
    private static final int WIDTH = 620;

    private final JFrame frame = new JFrame("Preflight");
    private final Parts.Card gameCard = new Parts.Card(true);
    private final JLabel gameTitle = new JLabel();
    private final JTextArea gameDetail = Parts.text("", 330), folderText = Parts.text("", 400), room = Parts.text("", 530);
    private final JButton pickGame = new JButton(), pickFolder = new JButton("Choose…");
    private final JCheckBox withDisc = new JCheckBox("Copy the disc’s files too", true);
    private final Parts.MainButton go = new Parts.MainButton("Get Source");
    private final JProgressBar bar = new JProgressBar(0, 1000);
    private final JLabel status = new JLabel(" ");
    private final JPanel results = new JPanel();
    private final JTextArea log = new JTextArea(9, 40);
    private final JScrollPane logPane = new JScrollPane(log);

    private File game, folder = startFolder();
    private final Map<Job.Step, String> answers = new EnumMap<>(Job.Step.class);
    private volatile boolean stop;
    private Thread worker;

    static void open() {
        Theme.install();
        SwingUtilities.invokeLater(() -> new App().show());
    }

    // ---- the window ----
    void show() {
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { close(); }
        });
        frame.setIconImages(Theme.icons());
        Theme.macWindow(frame);

        JLabel title = new JLabel("Preflight");
        title.setFont(Theme.font(Font.BOLD, 22f));
        Box all = Box.createVerticalBox();
        add(all, title, 4);
        add(all, Parts.text("Turns your copy of Propeller Arena for the Dreamcast into the C source code of the game, decompiled function by function.", 560), 18);
        add(all, heading("1", "Your copy of the game"), 8);
        add(all, gameCard(), 18);
        add(all, heading("2", "Where to save it"), 8);
        add(all, folderCard(), 18);
        add(all, actions(), 12);
        results.setLayout(new BoxLayout(results, BoxLayout.Y_AXIS));
        results.setOpaque(false);
        results.setVisible(false);
        add(all, results, 8);

        log.setEditable(false);
        log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        log.getAccessibleContext().setAccessibleName("Details");
        logPane.setVisible(false);
        JButton details = Parts.link("Show details");
        details.addActionListener(e -> {
            logPane.setVisible(!logPane.isVisible());
            details.setText(logPane.isVisible() ? "Hide details" : "Show details");
            fit();
        });
        add(all, details, 4);
        add(all, logPane, 0);

        JPanel root = new JPanel(new BorderLayout());
        root.setBorder(new EmptyBorder(Theme.MAC ? 34 : 20, 24, 20, 24));
        root.add(all, BorderLayout.NORTH);
        frame.setContentPane(root);
        frame.getRootPane().setDefaultButton(go);
        go.addActionListener(e -> press());
        refresh();
        fit();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    private static void add(Box all, JComponent c, int gap) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        all.add(c);
        if (gap > 0) all.add(Box.createVerticalStrut(gap));
    }

    private static JComponent heading(String n, String s) {
        JLabel l = new JLabel(n + "   " + s);
        l.setFont(Theme.font(Font.BOLD, 14f));
        return l;
    }

    /** the height the content needs; the width stays */
    private void fit() {
        frame.getContentPane().invalidate();
        frame.setMinimumSize(new Dimension(WIDTH, 200));
        frame.setSize(WIDTH, frame.getPreferredSize().height);
        frame.validate();
    }

    private JComponent gameCard() {
        gameCard.setLayout(new BorderLayout(14, 0));
        gameCard.setBorder(new EmptyBorder(18, 18, 18, 18));
        gameTitle.setFont(Theme.font(Font.BOLD, 14f));
        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.setOpaque(false);
        gameTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        gameDetail.setAlignmentX(Component.LEFT_ALIGNMENT);
        text.add(gameTitle);
        text.add(Box.createVerticalStrut(3));
        text.add(gameDetail);
        gameCard.add(new JLabel(new Parts.Propeller(34)), BorderLayout.WEST);
        gameCard.add(centred(text, 1), BorderLayout.CENTER);
        gameCard.add(centred(pickGame, 0), BorderLayout.EAST);
        pickGame.addActionListener(e -> chooseGame());

        TransferHandler drop = new Drop();
        gameCard.setTransferHandler(drop);
        frame.setTransferHandler(drop);
        for (java.awt.dnd.DropTarget t : new java.awt.dnd.DropTarget[] {gameCard.getDropTarget(), frame.getDropTarget()}) {
            if (t != null) try {                                    // the card lights up while a file is held over the window
                t.addDropTargetListener(new DropTargetAdapter() {
                    @Override public void dragEnter(DropTargetDragEvent e) { gameCard.over(worker == null && e.isDataFlavorSupported(DataFlavor.javaFileListFlavor)); }
                    @Override public void dragExit(DropTargetEvent e) { gameCard.over(false); }
                    @Override public void drop(DropTargetDropEvent e) { gameCard.over(false); }
                });
            } catch (TooManyListenersException e) { /* then without */ }
        }
        return gameCard;
    }

    private JComponent folderCard() {
        Parts.Card card = new Parts.Card(false);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(14, 18, 14, 18));
        folderText.setForeground(Theme.text());
        JPanel row = new JPanel(new BorderLayout(14, 0));
        row.setOpaque(false);
        row.add(centred(folderText, 1), BorderLayout.CENTER);
        row.add(centred(pickFolder, 0), BorderLayout.EAST);
        pickFolder.getAccessibleContext().setAccessibleName("Choose the folder to save in");
        pickFolder.addActionListener(e -> chooseFolder());
        withDisc.setOpaque(false);
        withDisc.addActionListener(e -> { results.setVisible(false); refresh(); fit(); });
        JTextArea why = Parts.text("The test build that comes with the source needs them to run the game.", 500);
        why.setFont(Theme.font(Font.PLAIN, 11.5f));
        why.setBorder(new EmptyBorder(0, 24, 0, 0));
        room.setFont(Theme.font(Font.PLAIN, 11.5f));
        room.setBorder(new EmptyBorder(10, 0, 0, 0));
        Component[] parts = {row, Box.createVerticalStrut(8), withDisc, why, room};
        for (Component c : parts) {
            if (c instanceof JComponent j) j.setAlignmentX(Component.LEFT_ALIGNMENT);
            card.add(c);
        }
        return card;
    }

    private JComponent actions() {
        JPanel p = new JPanel(new BorderLayout(12, 0)), left = new JPanel(new BorderLayout(0, 6));
        p.setOpaque(false);
        left.setOpaque(false);
        status.setForeground(Theme.secondary());
        bar.setVisible(false);
        left.add(status, BorderLayout.NORTH);
        left.add(bar, BorderLayout.SOUTH);
        p.add(left, BorderLayout.CENTER);
        p.add(go, BorderLayout.EAST);
        return p;
    }

    private static JComponent centred(JComponent c, double weight) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setOpaque(false);
        GridBagConstraints g = new GridBagConstraints();
        g.anchor = GridBagConstraints.WEST;
        g.weightx = weight;
        p.add(c, g);
        return p;
    }

    /** what the window shows for what is chosen */
    private void refresh() {
        boolean busy = worker != null;
        if (game == null) {
            gameTitle.setText("Drop your copy of the game here");
            gameDetail.setText("or choose the .7z, .zip or .gdi file. It has to be V1.006 (11.09.2001), the first GDI dump.");
        } else {
            gameTitle.setText(answers.containsKey(Job.Step.PROGRAM) ? "Propeller Arena " + answers.get(Job.Step.PROGRAM) : capital(Input.kind(game)));
            gameDetail.setText(game.getName());
        }
        pickGame.setText(game == null ? "Choose File…" : "Change…");
        folderText.setText(folder.getPath());
        room.setText(withDisc.isSelected() ? "The finished folder is about 430 MB. You need about 1.8 GB of free space while Preflight works."
            : "The finished folder is about 25 MB. You need about 1.3 GB of free space while Preflight works.");
        for (JComponent c : new JComponent[] {pickGame, pickFolder, withDisc}) c.setEnabled(!busy);
        go.setText(busy ? "Stop" : "Get Source");
        go.quiet(busy);
        go.setEnabled(game != null);
    }

    private static String capital(String s) { return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1); }

    private static File startFolder() {
        String s = Preferences.userNodeForPackage(App.class).get("folder", "");
        if (!s.isEmpty() && new File(s).isDirectory()) return new File(s);
        File home = new File(System.getProperty("user.home")), d = new File(home, "Documents");
        return d.isDirectory() ? d : home;
    }

    // ---- choosing ----
    private void chooseGame() {
        FileDialog d = new FileDialog(frame, "Choose your copy of the game", FileDialog.LOAD);
        d.setFilenameFilter((dir, name) -> name.toLowerCase(Locale.ROOT).matches(".*\\.(7z|zip|gdi|bin|iso|raw)"));
        if (Theme.WINDOWS) d.setFile("*.7z;*.zip;*.gdi;*.bin;*.iso;*.raw");
        d.setVisible(true);
        if (d.getFile() != null) take(new File(d.getDirectory(), d.getFile()));
    }

    private void chooseFolder() {
        File f = null;
        if (Theme.MAC) {
            System.setProperty("apple.awt.fileDialogForDirectories", "true");
            FileDialog d = new FileDialog(frame, "Choose where to save", FileDialog.LOAD);
            d.setDirectory(folder.getPath());
            d.setVisible(true);
            System.setProperty("apple.awt.fileDialogForDirectories", "false");
            if (d.getFile() != null) f = new File(d.getDirectory(), d.getFile());
        } else {
            JFileChooser d = new JFileChooser(folder);
            d.setDialogTitle("Choose where to save");
            d.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            if (d.showDialog(frame, "Choose") == JFileChooser.APPROVE_OPTION) f = d.getSelectedFile();
        }
        if (f == null) return;
        folder = f;
        results.setVisible(false);
        refresh();
        fit();
    }

    void take(File f) {
        if (worker != null) return;
        game = f;
        answers.clear();
        results.setVisible(false);
        status.setText(" ");
        refresh();
        fit();
    }

    private final class Drop extends TransferHandler {
        @Override public boolean canImport(TransferSupport s) { return worker == null && s.isDataFlavorSupported(DataFlavor.javaFileListFlavor); }
        @Override public boolean importData(TransferSupport s) {
            if (!canImport(s)) return false;
            try {
                @SuppressWarnings("unchecked") List<File> l = (List<File>) s.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                if (l.isEmpty()) return false;
                take(l.get(0));
                return true;
            } catch (UnsupportedFlavorException | IOException e) { return false; }
        }
    }

    // ---- the run ----
    void press() {
        if (worker != null) {
            stop = true;
            go.setEnabled(false);
            status.setText("Stopping…");
            return;
        }
        if (game == null) return;
        Preferences.userNodeForPackage(App.class).put("folder", folder.getPath());
        answers.clear();
        results.setVisible(false);
        log.setText("");
        log(game.getPath());
        bar.setValue(0);
        bar.setVisible(true);
        status.setText("Starting…");
        stop = false;
        File in = game, out = folder;
        boolean disc = withDisc.isSelected();
        worker = new Thread(() -> work(in, out, disc), "run");
        worker.setDaemon(true);
        refresh();
        fit();
        worker.start();
    }

    private void log(String s) { log.append(s + "\n"); log.setCaretPosition(log.getDocument().getLength()); }

    /** where the bar stands: roughly how long each step takes, in thousandths of the whole */
    private static int[] share(boolean packed, boolean disc) {
        int[] w = {2, packed ? 600 : 5, 5, 60, 20, disc ? 250 : 0, 60};
        int sum = 0, at = 0;
        for (int x : w) sum += x;
        int[] from = new int[w.length + 1];
        for (int i = 0; i < w.length; i++) { from[i] = at * 1000 / sum; at += w[i]; }
        from[w.length] = 1000;
        return from;
    }

    private void work(File in, File out, boolean disc) {
        int[] from = share(in.getName().toLowerCase(Locale.ROOT).matches(".*\\.(7z|zip)"), disc);
        Job job = new Job() {
            private long shown;
            @Override public void start(Step s) {
                SwingUtilities.invokeLater(() -> {
                    if (!stop) status.setText(s.doing + "…");
                    bar.setValue(from[s.ordinal()]);
                    log(s.doing + "…");
                });
            }
            @Override public void progress(Step s, long done, long total) {
                long now = System.nanoTime();
                if (now - shown < 50_000_000L || total <= 0) return;
                shown = now;
                int i = s.ordinal(), at = from[i] + (int) ((from[i + 1] - from[i]) * Math.min(1, (double) done / total));
                SwingUtilities.invokeLater(() -> bar.setValue(at));
            }
            @Override public void done(Step s, String a) {
                SwingUtilities.invokeLater(() -> {
                    answers.put(s, a);
                    log("  " + s.title + ": " + a);
                    if (s == Step.PROGRAM) refresh();
                });
            }
            @Override public void skipped(Step s, String a) { SwingUtilities.invokeLater(() -> log("  " + s.title + ": " + a)); }
            @Override public boolean cancelled() { return stop; }
        };
        try {
            Runner.Result r = new Runner(job).run(in, out, disc);
            SwingUtilities.invokeLater(() -> {
                log("Saved in " + r.folder());
                for (String d : r.differing()) log("  not as in the dump this source was made from: " + d);
                end(r.differing().isEmpty() ? "Done. The source is complete." : "Done. The source is complete, but some of the disc’s files differ.");
                showResults(r);
                fit();
            });
        } catch (Job.Cancelled e) {
            SwingUtilities.invokeLater(() -> { log("Stopped"); end("Stopped. Nothing was saved."); });
        } catch (Job.Problem e) {
            failed(e.getMessage(), e.todo, null);
        } catch (IOException | RuntimeException | Error e) {
            String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            failed("Something went wrong: " + m + ".", "Try again, or try another copy of the game.", e);
        }
    }

    private void failed(String what, String todo, Throwable t) {
        StringWriter w = new StringWriter();
        if (t != null) t.printStackTrace(new PrintWriter(w));
        SwingUtilities.invokeLater(() -> {
            log(what + "\n" + todo + "\n" + w);
            end("Nothing was saved.");
            JOptionPane.showMessageDialog(frame, Parts.text(what + "\n\n" + todo, 380), "Couldn’t get the source", JOptionPane.WARNING_MESSAGE);
        });
    }

    private void end(String s) {
        worker = null;
        bar.setVisible(false);
        status.setText(s);
        refresh();
        fit();
    }

    private void showResults(Runner.Result r) {
        results.removeAll();
        Parts.Card card = new Parts.Card(false);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(12, 18, 14, 18));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        line(card, true, "The right build of the game", answers.get(Job.Step.PROGRAM));
        line(card, true, "Source code in C", String.format("%,d files", r.sourceFiles()));
        line(card, true, "The program’s tables and texts", null);
        if (r.discFiles() > 0) line(card, true, "The disc’s files", String.format("%,d files", r.discFiles()));
        if (r.differing().isEmpty()) line(card, true, "Checked after saving", null);
        else line(card, false, r.differing().size() + " of the disc’s files are not as in the first GDI dump", "see the details");
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setBorder(new EmptyBorder(10, 0, 0, 0));
        JLabel saved = new JLabel("Saved as " + r.folder().getFileName() + "   ");
        saved.setForeground(Theme.secondary());
        JButton reveal = new JButton(Theme.MAC ? "Show in Finder" : Theme.WINDOWS ? "Show in Explorer" : "Show Folder");
        reveal.addActionListener(e -> reveal(r.folder().toFile()));
        row.add(saved);
        row.add(reveal);
        card.add(row);
        results.add(card);
        results.setVisible(true);
    }

    private static void line(JPanel card, boolean ok, String s, String more) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        p.setOpaque(false);
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        p.setBorder(new EmptyBorder(2, 0, 2, 0));
        JLabel l = new JLabel((ok ? "✓  " : "✗  ") + s);
        l.setForeground(ok ? Theme.text() : Theme.warning());
        p.add(l);
        if (more != null) {
            JLabel m = new JLabel("   " + more);
            m.setForeground(Theme.secondary());
            p.add(m);
        }
        card.add(p);
    }

    private void reveal(File f) {
        try {
            if (Theme.MAC) new ProcessBuilder("open", "-R", f.getPath()).start();
            else if (Theme.WINDOWS) new ProcessBuilder("explorer.exe", "/select,", f.getPath()).start();
            else Desktop.getDesktop().open(f);
        } catch (IOException | UnsupportedOperationException e) {
            JOptionPane.showMessageDialog(frame, Parts.text("The folder could not be opened from here. It is at " + f.getPath() + ".", 380), "Preflight", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void close() {
        if (worker != null) {                                       // the unfinished files go first
            stop = true;
            Thread w = worker;
            frame.setVisible(false);
            new Thread(() -> { try { w.join(5000); } catch (InterruptedException e) { /* leave then */ } System.exit(0); }).start();
        } else System.exit(0);
    }
}
