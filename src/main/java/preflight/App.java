package preflight;

import com.formdev.flatlaf.FlatLightLaf;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FileDialog;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.prefs.Preferences;

/** The window. */
final class App {
    private static final boolean MAC = System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("mac");

    private final JFrame frame = new JFrame("Preflight");
    private final JTextField game = field("The .7z the game came in, its .gdi, or its folder"), folder = field("");
    private final JButton pickGame = button("Choose..."), pickFolder = button("Choose..."), go = button("Start");
    private final JCheckBox withDisc = new JCheckBox("Copy the disc's files too (400 MB). The test build needs them to run the game.", true);
    private final Display display = new Display();
    private volatile boolean stop;
    private Thread worker;
    private File result;

    static void open() {
        System.setProperty("apple.awt.application.name", "Preflight");
        System.setProperty("apple.laf.useScreenMenuBar", "true");
        SwingUtilities.invokeLater(() -> {
            UIManager.put("defaultFont", Look.TEXT.deriveFont(14f));
            UIManager.put("Panel.background", Look.PANEL);
            UIManager.put("Label.foreground", Look.INK);
            UIManager.put("CheckBox.foreground", Look.INK);
            UIManager.put("Component.arc", 4);
            UIManager.put("Button.arc", 4);
            UIManager.put("CheckBox.arc", 2);
            UIManager.put("Component.focusWidth", 2);
            UIManager.put("Component.focusColor", new Color(0x0B6E86));
            UIManager.put("Component.focusedBorderColor", new Color(0x0B6E86));
            UIManager.put("Component.borderColor", Look.EDGE);
            UIManager.put("Component.disabledBorderColor", new Color(0xA5B2B8));
            UIManager.put("TextField.background", new Color(0xF4F7F8));
            UIManager.put("TextField.foreground", Look.INK);
            UIManager.put("TextField.placeholderForeground", new Color(0x55646B));
            UIManager.put("TextField.disabledBackground", new Color(0xDCE3E6));
            UIManager.put("TextField.inactiveForeground", Look.QUIET);
            UIManager.put("Button.background", new Color(0xE6ECEE));
            UIManager.put("Button.foreground", Look.INK);
            UIManager.put("Button.borderColor", Look.EDGE);
            UIManager.put("Button.default.background", Look.INK);
            UIManager.put("Button.default.foreground", Look.WHITE);
            UIManager.put("Button.default.hoverBackground", new Color(0x24333A));
            UIManager.put("Button.default.pressedBackground", new Color(0x34474F));
            UIManager.put("Button.default.focusedBackground", Look.INK);
            UIManager.put("Button.default.borderColor", Look.INK);
            UIManager.put("Button.default.hoverBorderColor", Look.INK);
            UIManager.put("Button.default.focusedBorderColor", new Color(0x0B6E86));
            UIManager.put("Button.default.boldText", false);
            UIManager.put("CheckBox.icon.checkmarkColor", Look.WHITE);
            UIManager.put("CheckBox.icon.selectedBackground", Look.INK);
            UIManager.put("CheckBox.icon.selectedBorderColor", Look.INK);
            UIManager.put("CheckBox.icon.borderColor", Look.EDGE);
            FlatLightLaf.setup();
            new App().show();
        });
    }

    private static JTextField field(String hint) {
        JTextField f = new JTextField();
        f.putClientProperty("JTextField.placeholderText", hint);
        return f;
    }
    private static JButton button(String s) { return new JButton(s); }

    private void show() {
        JLabel name = new JLabel("Preflight");
        name.setFont(Look.BOLD.deriveFont(24f));
        JLabel what = new JLabel("Your copy of Propeller Arena for the Dreamcast in, its source in C out.");
        what.setForeground(Look.QUIET);

        JPanel head = new JPanel();
        head.setLayout(new BoxLayout(head, BoxLayout.Y_AXIS));
        head.add(name);
        head.add(Box.createVerticalStrut(4));
        head.add(what);

        JPanel form = new JPanel(new GridBagLayout());
        row(form, 0, "Game", game, pickGame);
        row(form, 1, "Save in", folder, pickFolder);
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 1; c.gridy = 2; c.gridwidth = 2; c.anchor = GridBagConstraints.WEST; c.insets = new Insets(8, 0, 0, 0);
        withDisc.setOpaque(false);
        form.add(withDisc, c);

        JPanel foot = new JPanel(new BorderLayout());
        go.setFont(Look.BOLD.deriveFont(14f));
        go.setPreferredSize(new Dimension(160, 40));
        foot.add(go, BorderLayout.EAST);

        JPanel all = new JPanel();
        all.setLayout(new BoxLayout(all, BoxLayout.Y_AXIS));
        all.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        for (JComponent p : new JComponent[] {head, form, display, foot}) p.setAlignmentX(Component.LEFT_ALIGNMENT);
        all.add(head);
        all.add(Box.createVerticalStrut(24));
        all.add(form);
        all.add(Box.createVerticalStrut(24));
        all.add(display);
        all.add(Box.createVerticalStrut(16));
        all.add(foot);

        folder.setText(startFolder().getPath());
        pickGame.addActionListener(e -> chooseGame());
        pickFolder.addActionListener(e -> chooseFolder());
        withDisc.addActionListener(e -> changed());
        for (JTextField t : new JTextField[] {game, folder}) t.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { changed(); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { changed(); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { }
        });
        go.addActionListener(e -> press());
        TransferHandler drop = new Drop();
        all.setTransferHandler(drop);
        display.setTransferHandler(drop);
        game.setTransferHandler(drop);
        idle();

        frame.setContentPane(all);
        frame.getRootPane().setDefaultButton(go);
        frame.setIconImages(icons());
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { close(); }
        });
        frame.pack();
        frame.setMinimumSize(frame.getSize());
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        go.requestFocusInWindow();
    }

    private static void row(JPanel p, int y, String label, JTextField f, JButton b) {
        GridBagConstraints c = new GridBagConstraints();
        int top = y == 0 ? 0 : 8;
        c.gridy = y;
        c.insets = new Insets(top, 0, 0, 16);
        c.anchor = GridBagConstraints.WEST;
        JLabel l = new JLabel(label);
        l.setLabelFor(f);
        p.add(l, c);
        c.gridx = 1; c.weightx = 1; c.fill = GridBagConstraints.HORIZONTAL; c.insets = new Insets(top, 0, 0, 8);
        f.setPreferredSize(new Dimension(460, 32));
        p.add(f, c);
        c.gridx = 2; c.weightx = 0; c.insets = new Insets(top, 0, 0, 0);
        b.setPreferredSize(new Dimension(112, 32));
        b.getAccessibleContext().setAccessibleName(label + ": choose");
        p.add(b, c);
    }

    private static List<Image> icons() {
        List<Image> l = new ArrayList<>();
        for (int s : new int[] {16, 32, 64, 128, 256}) {
            try { l.add(ImageIO.read(App.class.getResource("icon-" + s + ".png"))); } catch (IOException | IllegalArgumentException e) { /* no icon then */ }
        }
        return l;
    }

    private static File startFolder() {
        String s = Preferences.userNodeForPackage(App.class).get("folder", "");
        if (!s.isEmpty() && new File(s).isDirectory()) return new File(s);
        File home = new File(System.getProperty("user.home")), d = new File(home, "Documents");
        return d.isDirectory() ? d : home;
    }

    // ---- choosing ----
    private void chooseGame() {
        FileDialog d = new FileDialog(frame, "The game", FileDialog.LOAD);
        d.setVisible(true);
        if (d.getFile() != null) take(new File(d.getDirectory(), d.getFile()));
    }

    private void chooseFolder() {
        File f = null;
        if (MAC) {
            System.setProperty("apple.awt.fileDialogForDirectories", "true");
            FileDialog d = new FileDialog(frame, "Save in", FileDialog.LOAD);
            d.setDirectory(folder.getText());
            d.setVisible(true);
            System.setProperty("apple.awt.fileDialogForDirectories", "false");
            if (d.getFile() != null) f = new File(d.getDirectory(), d.getFile());
        } else {
            JFileChooser d = new JFileChooser(folder.getText());
            d.setDialogTitle("Save in");
            d.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            if (d.showDialog(frame, "Choose") == JFileChooser.APPROVE_OPTION) f = d.getSelectedFile();
        }
        if (f != null) folder.setText(f.getPath());
    }

    private void take(File f) {
        if (worker != null) return;
        game.setText(f.getPath());
        result = null;
        idle();
    }

    private final class Drop extends TransferHandler {
        @Override public boolean canImport(TransferSupport s) {
            return worker == null && (s.isDataFlavorSupported(DataFlavor.javaFileListFlavor) || s.getComponent() == game && s.isDataFlavorSupported(DataFlavor.stringFlavor));
        }
        @Override public boolean importData(TransferSupport s) {
            if (!canImport(s)) return false;
            try {
                if (s.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    @SuppressWarnings("unchecked") List<File> l = (List<File>) s.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                    if (l.isEmpty()) return false;
                    take(l.get(0));
                } else game.replaceSelection((String) s.getTransferable().getTransferData(DataFlavor.stringFlavor));
                return true;
            } catch (java.awt.datatransfer.UnsupportedFlavorException | IOException e) { return false; }
        }
    }

    // ---- the run ----
    /** another game, folder or choice: the last run no longer counts */
    private void changed() {
        if (worker != null) return;
        result = null;
        idle();
    }

    private void idle() {
        display.reset(withDisc.isSelected());
        if (game.getText().isBlank()) display.say("Drop your copy of the game on this window, or choose it above.", "", Look.WHITE);
        else display.say("Ready.", "", Look.WHITE);
        go.setText("Start");
    }

    private void press() {
        if (worker != null) { stop = true; go.setEnabled(false); go.setText("Stopping"); return; }
        if (result != null) { show(result); return; }
        File in = new File(game.getText().trim()), out = new File(folder.getText().trim());
        display.reset(withDisc.isSelected());
        if (game.getText().isBlank()) {
            display.say("Preflight needs your copy of the game first.", "Drop it on this window, or choose it above.", Look.CAUTION);
            game.requestFocusInWindow();
            return;
        }
        if (folder.getText().isBlank()) {
            display.say("Preflight needs a folder to save in.", "", Look.CAUTION);
            folder.requestFocusInWindow();
            return;
        }
        Preferences.userNodeForPackage(App.class).put("folder", out.getPath());
        busy(true);
        display.say("", "", Look.WHITE);
        stop = false;
        boolean disc = withDisc.isSelected();
        worker = new Thread(() -> work(in, out, disc), "run");
        worker.setDaemon(true);
        worker.start();
    }

    private void busy(boolean b) {
        for (JComponent x : new JComponent[] {game, folder, pickGame, pickFolder, withDisc}) x.setEnabled(!b);
        go.setText(b ? "Stop" : "Start");
        go.setEnabled(true);
    }

    private void work(File in, File out, boolean disc) {
        Job job = new Job() {
            private long shown;
            @Override public void start(Step s) { SwingUtilities.invokeLater(() -> display.start(s)); }
            @Override public void progress(Step s, long done, long total) {
                long now = System.nanoTime();
                if (now - shown < 50_000_000L || total <= 0) return;
                shown = now;
                SwingUtilities.invokeLater(() -> display.progress(s, Math.min(1, (double) done / total)));
            }
            @Override public void done(Step s, String a) { SwingUtilities.invokeLater(() -> display.done(s, a, a.endsWith("differ"))); }
            @Override public void skipped(Step s, String a) { SwingUtilities.invokeLater(() -> display.skipped(s, a)); }
            @Override public boolean cancelled() { return stop; }
        };
        try {
            Runner.Result r = new Runner(job).run(in, out, disc);
            SwingUtilities.invokeLater(() -> {
                end();
                result = r.folder().toFile();
                go.setText("Open folder");
                if (r.differing().isEmpty()) display.say("Saved in " + r.folder() + ".", "Start with README.md.", Look.OK);
                else display.say("Saved in " + r.folder() + ".", r.differing().size() + " of the disc's files are not the same as in the dump this source was made from, "
                    + r.differing().get(0) + " for one. The source itself is complete.", Look.OK);
            });
        } catch (Job.Cancelled e) {
            SwingUtilities.invokeLater(() -> { end(); display.failed(); display.say("Stopped. Nothing was saved.", "", Look.WHITE); });
        } catch (Job.Problem e) {
            SwingUtilities.invokeLater(() -> { end(); display.failed(); display.say(e.getMessage(), e.todo, Look.CAUTION); });
        } catch (IOException | RuntimeException | Error e) {
            StringWriter w = new StringWriter();
            e.printStackTrace(new PrintWriter(w));
            System.err.println(w);
            String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            SwingUtilities.invokeLater(() -> { end(); display.failed(); display.say("Something went wrong: " + m + ".", "Nothing was saved. Try again, or try another copy of the game.", Look.CAUTION); });
        }
    }

    private void end() { worker = null; busy(false); }

    private void show(File f) {
        try { Desktop.getDesktop().open(f); } catch (IOException | UnsupportedOperationException e) {
            display.say("The folder could not be opened from here.", "It is at " + f.getPath() + ".", Look.CAUTION);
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
