package preflight;

import javax.imageio.ImageIO;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JRootPane;
import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Font;
import java.awt.Image;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Look and feel, the same as in the Xperia Music and Xperia Album Re-Builders: FlatLaf with its macOS theme on a Mac and
 * its Windows 11 theme elsewhere, light or dark as the system is set. -Dpreflight.theme=dark or light forces one.
 */
final class Theme {
    private static final String OS = System.getProperty("os.name").toLowerCase(Locale.ROOT);
    static final boolean MAC = OS.contains("mac"), WINDOWS = OS.contains("win");
    private static boolean dark;

    private Theme() { }

    static void install() {
        if (MAC) {
            System.setProperty("apple.awt.application.name", "Preflight");
            System.setProperty("apple.awt.application.appearance", "system");
            System.setProperty("apple.laf.useScreenMenuBar", "true");
        }
        String force = System.getProperty("preflight.theme");
        dark = force != null ? force.equals("dark") : systemIsDark();
        boolean mac = System.getProperty("preflight.mac") != null || MAC;       // (to see the Mac's look on another system)
        try {
            if (WINDOWS) {
                JFrame.setDefaultLookAndFeelDecorated(true);
                JDialog.setDefaultLookAndFeelDecorated(true);
            }
            UIManager.put("Button.arc", 10);
            UIManager.put("Component.arc", 8);
            UIManager.put("TextComponent.arc", 8);
            UIManager.put("ProgressBar.arc", 6);
            UIManager.put("ScrollBar.thumbArc", 999);
            UIManager.put("ScrollBar.width", 10);
            UIManager.setLookAndFeel(mac ? dark ? "com.formdev.flatlaf.themes.FlatMacDarkLaf" : "com.formdev.flatlaf.themes.FlatMacLightLaf"
                : dark ? "com.formdev.flatlaf.FlatDarkLaf" : "com.formdev.flatlaf.FlatLightLaf");
        } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException e) { /* Java's own look then */ }
    }

    /** asks the system whether dark mode is on */
    private static boolean systemIsDark() {
        try {
            if (MAC) return run("defaults", "read", "-g", "AppleInterfaceStyle").trim().equalsIgnoreCase("dark");
            if (WINDOWS) return run("reg", "query", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                "/v", "AppsUseLightTheme").contains("0x0");
        } catch (IOException e) { /* light then */ }
        return false;
    }

    private static String run(String... command) throws IOException {
        Process p = new ProcessBuilder(command).redirectErrorStream(true).start();
        p.getOutputStream().close();
        return new String(p.getInputStream().readAllBytes(), Charset.defaultCharset());
    }

    /** a transparent title bar with the content running underneath, as in current macOS apps */
    static void macWindow(JFrame f) {
        if (!MAC) return;
        JRootPane r = f.getRootPane();
        r.putClientProperty("apple.awt.fullWindowContent", true);
        r.putClientProperty("apple.awt.transparentTitleBar", true);
        r.putClientProperty("apple.awt.windowTitleVisible", false);
    }

    static Font font(int style, float size) {
        Font base = UIManager.getFont("Label.font");
        return (base == null ? new Font(Font.SANS_SERIF, Font.PLAIN, 13) : base).deriveFont(style, size);
    }

    static Color text() { return UIManager.getColor("Label.foreground"); }
    static Color accent() {
        Color c = UIManager.getColor("Component.accentColor");
        return c != null ? c : MAC ? new Color(dark ? 0x0A84FF : 0x007AFF) : new Color(dark ? 0x4CC2FF : 0x005FB8);
    }
    static Color secondary() { return new Color(dark ? 0x9A9AA0 : 0x6E6E73); }
    static Color warning() { return new Color(dark ? 0xFFB340 : 0xB25E00); }
    static Color card() { return dark ? new Color(255, 255, 255, 14) : new Color(0, 0, 0, 9); }
    static Color cardBorder() { return dark ? new Color(255, 255, 255, 40) : new Color(0, 0, 0, 38); }
    static Color quietFill() { return dark ? new Color(255, 255, 255, 30) : new Color(0, 0, 0, 22); }

    static List<Image> icons() {
        List<Image> l = new ArrayList<>();
        for (int s : new int[] {16, 24, 32, 48, 64, 128, 256}) {
            try { l.add(ImageIO.read(Theme.class.getResource("icon-" + s + ".png"))); } catch (IOException | IllegalArgumentException e) { /* no icon then */ }
        }
        return l;
    }
}
