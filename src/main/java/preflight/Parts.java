package preflight;

import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/** The pieces the window is made of. */
final class Parts {
    private Parts() { }

    /** A rounded card; the one that takes files has a dashed outline. */
    static final class Card extends JPanel {
        private final boolean dashed;
        private boolean over;
        Card(boolean dashed) { this.dashed = dashed; setOpaque(false); }

        /** a file is being held over it */
        void over(boolean b) { if (over != b) { over = b; repaint(); } }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D d = (Graphics2D) g.create();
            d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            // In the screen's own pixels, so that the outline sits on whole ones at any scaling and no side of it goes grey or missing.
            AffineTransform t = d.getTransform();
            double s = t.getScaleX();
            long x = Math.round(t.getTranslateX()), y = Math.round(t.getTranslateY());
            long w = Math.round(t.getTranslateX() + getWidth() * s) - x, h = Math.round(t.getTranslateY() + getHeight() * t.getScaleY()) - y;
            int line = Math.max(1, (int) Math.round(dashed && s > 1 ? 1.4 * s : s));
            d.setTransform(new AffineTransform());
            RoundRectangle2D r = new RoundRectangle2D.Double(x + line / 2.0, y + line / 2.0, w - line, h - line, 14 * s, 14 * s);
            d.setColor(Theme.card());
            d.fill(r);
            d.setColor(over ? Theme.accent() : Theme.cardBorder());
            d.setStroke(dashed && !over ? new BasicStroke(line, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] {(float) (6 * s), (float) (5 * s)}, 0f)
                : new BasicStroke(line));
            d.draw(r);
            d.dispose();
            super.paintComponent(g);
        }
        @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); }
    }

    /** The main button, in the system's accent colour; quiet while a click on it would stop the run. */
    static final class MainButton extends JButton {
        private boolean hover, quiet;
        MainButton(String text) {
            super(text);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setFont(Theme.font(Font.BOLD, 13.5f));
            setBorder(new EmptyBorder(9, 22, 9, 22));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = false; repaint(); }
            });
        }
        void quiet(boolean b) { quiet = b; repaint(); }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D d = (Graphics2D) g.create();
            d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            boolean pressed = getModel().isArmed() && getModel().isPressed();
            d.setColor(!isEnabled() || quiet ? Theme.quietFill() : hover || pressed ? Theme.accent().darker() : Theme.accent());
            d.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 10, 10));
            if (isFocusOwner() && isEnabled()) {                    // for the keyboard: which button Space would press
                d.setColor(quiet ? Theme.accent() : new Color(255, 255, 255, 150));
                d.setStroke(new BasicStroke(1));
                d.draw(new RoundRectangle2D.Float(2.5f, 2.5f, getWidth() - 5, getHeight() - 5, 6, 6));
            }
            d.dispose();
            setForeground(!isEnabled() ? Theme.secondary() : quiet ? Theme.text() : Color.WHITE);
            super.paintComponent(g);
        }
    }

    static JButton link(String text) {
        JButton b = new JButton(text);
        b.setBorderPainted(false);
        b.setContentAreaFilled(false);
        b.setForeground(Theme.accent());
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setBorder(new EmptyBorder(0, 0, 0, 0));
        return b;
    }

    /** Read-only text that wraps at a fixed width. */
    static JTextArea text(String value, int width) {
        JTextArea t = new JTextArea(value) {
            @Override public Dimension getPreferredSize() {
                setSize(width, Short.MAX_VALUE);
                return new Dimension(width, super.getPreferredSize().height);
            }
            @Override public Dimension getMaximumSize() { return getPreferredSize(); }
        };
        t.setLineWrap(true);
        t.setWrapStyleWord(true);
        t.setEditable(false);
        t.setFocusable(false);
        t.setOpaque(false);
        t.setBorder(null);
        t.setHighlighter(null);
        t.setTransferHandler(null);         // files dropped on it go to what is under it
        t.setDropTarget(null);
        t.setFont(UIManager.getFont("Label.font"));
        t.setForeground(Theme.secondary());
        return t;
    }

    /** A propeller, for the card the game is dropped on. */
    static final class Propeller implements Icon {
        private final int size;
        Propeller(int size) { this.size = size; }
        @Override public int getIconWidth() { return size; }
        @Override public int getIconHeight() { return size; }
        @Override public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D d = (Graphics2D) g.create();
            d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            d.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            double r = size / 2.0;
            d.translate(x + r, y + r * 1.12);                       // (three blades weigh to the top)
            d.scale(r, r);
            Path2D blade = new Path2D.Double();                     // pointing up, one long
            blade.moveTo(-0.09, 0);
            blade.curveTo(-0.16, -0.30, -0.30, -0.62, -0.17, -0.90);
            blade.curveTo(-0.12, -1.02, 0.07, -1.03, 0.13, -0.90);
            blade.curveTo(0.22, -0.66, 0.13, -0.32, 0.09, 0);
            blade.closePath();
            Area a = new Area();
            for (int i = 0; i < 3; i++) a.add(new Area(AffineTransform.getRotateInstance(i * Math.PI * 2 / 3).createTransformedShape(blade)));
            a.subtract(new Area(new Ellipse2D.Double(-0.27, -0.27, 0.54, 0.54)));
            a.add(new Area(new Ellipse2D.Double(-0.18, -0.18, 0.36, 0.36)));
            d.setColor(Theme.accent());
            d.fill(a);
            d.dispose();
        }
    }
}
