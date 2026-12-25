package preflight;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.geom.AffineTransform;
import java.io.IOException;
import java.io.InputStream;

/** Colours and type. B612 was drawn for cockpit screens; the display's colours are the ones an Airbus checklist uses. */
final class Look {
    static final Color PANEL = new Color(0xC9D3D7), INK = new Color(0x10181C), QUIET = new Color(0x3D4B52), EDGE = new Color(0x7F8F96);
    static final Color SCREEN = new Color(0x07090B), WHITE = new Color(0xF1F5F6), TODO = new Color(0x4ADCF2), OK = new Color(0x43E573),
        CAUTION = new Color(0xFFB128), DIM = new Color(0x8D9AA0), TRACK = new Color(0x27343A);

    static final Font TEXT = font("B612-Regular", Font.PLAIN), BOLD = font("B612-Bold", Font.BOLD),
        MONO = font("B612Mono-Regular", Font.PLAIN), MONO_BOLD = font("B612Mono-Bold", Font.BOLD);

    private static Font font(String name, int fallback) {
        try (InputStream in = Look.class.getResourceAsStream("fonts/" + name + ".ttf")) {
            Font f = Font.createFont(Font.TRUETYPE_FONT, in);
            GraphicsEnvironment.getLocalGraphicsEnvironment().registerFont(f);
            return f;
        } catch (IOException | FontFormatException | NullPointerException e) {
            return new Font(name.contains("Mono") ? Font.MONOSPACED : Font.SANS_SERIF, fallback, 12);
        }
    }

    /**
     * A bar on whole pixels of the screen, whatever the scaling: thin lines that fall between pixels go grey or vanish.
     * x, y, w, h are in the component's units; h rounds to at least one pixel.
     */
    static void bar(Graphics2D g, double x, double y, double w, double h) {
        AffineTransform t = g.getTransform();
        double sx = t.getScaleX(), sy = t.getScaleY();
        long x0 = Math.round(t.getTranslateX() + x * sx), x1 = Math.round(t.getTranslateX() + (x + w) * sx);
        long y0 = Math.round(t.getTranslateY() + y * sy), hh = Math.max(1, Math.round(h * sy));
        g.setTransform(new AffineTransform());
        g.fillRect((int) x0, (int) y0, (int) Math.max(0, x1 - x0), (int) hh);
        g.setTransform(t);
    }
}
