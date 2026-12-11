package fizik1asansör;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Polygon;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.net.URL;
import java.net.URLConnection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

public class ElevatorFishSimulation extends JFrame {

    private static final Color BG_DARK = new Color(11, 15, 25);
    private static final Color CARD_BG = new Color(20, 27, 45);
    private static final Color CARD_BORDER = new Color(45, 58, 89);
    private static final Color TEXT_PRIMARY = new Color(241, 245, 249);
    private static final Color TEXT_MUTED = new Color(148, 163, 184);
    private static final Color ACCENT_BLUE = new Color(56, 189, 248);
    private static final Color ACCENT_GREEN = new Color(52, 211, 153);
    private static final Color ACCENT_RED = new Color(248, 113, 113);
    private static final Color ACCENT_AMBER = new Color(251, 191, 36);

    // WGS84 normal yerçekimi sabitleri.
    private static final double EQUATOR_GRAVITY = 9.7803253359;
    private static final double SOMIGLIANA_K = 0.00193185265241;
    private static final double FIRST_ECCENTRICITY_SQ = 0.00669437999014;
    // Elipsoid parametreleri, yükseklik düzeltmesinde kullanılır.
    private static final double WGS84_SEMI_MAJOR_AXIS = 6_378_137.0; // metre
    private static final double WGS84_FLATTENING = 1.0 / 298.257223563;
    private static final double WGS84_ROTATION_PARAMETER = 0.00344978650684;

    private static final class GeoPoint {
        private final String name;
        private final double latDeg;
        private final double lonDeg;
        private final double altMeters;

        private GeoPoint(String name, double latDeg, double lonDeg, double altMeters) {
            this.name = name;
            this.latDeg = latDeg;
            this.lonDeg = lonDeg;
            this.altMeters = altMeters;
        }
    }

    private final Map<String, GeoPoint> presets = new LinkedHashMap<>();

    private double selectedLat = 36.80;
    private double selectedLon = 34.63;
    private double selectedAlt = 10.0;
    private String selectedTitle = "Mersin";

    private volatile double yawRad = Math.toRadians(-34.63);
    private volatile double pitchRad = Math.toRadians(22.0);
    private boolean autoRotate = true;
    private boolean userDraggingGlobe = false;
    private volatile double globeZoom = 1.0;

    private double fishMassKg = 2.0;
    private double targetAccel = 0.0;
    private double elevatorAccel = 0.0;
    private double elevatorVelocity = 0.0;
    private double elevatorNormY = 0.5;
    private double motorAngleRad = 0.0;
    private double springExtensionPx = 0.0;
    private double springVelPx = 0.0;
    private double localGravity = 9.80;
    private int simulationFrameCounter = 0;

    private JComboBox<String> presetCombo;
    private ModernSliderBar accelBar;
    private ModernSliderBar massBar;
    private Globe3DCanvas globeCanvas;
    private ModernElevatorCanvas elevatorCanvas;
    private TelemetryCanvas telemetryCanvas;

    public ElevatorFishSimulation() {
        super("3D Asansör Yerçekimi ve Yaylı Terazi Simülasyonu");
        initPresets();
        recalculateGravity();
        initUI();
        startSimulationLoop();
    }

    private void initPresets() {
        presets.put("Mersin (36.8°K, 34.6°D)", new GeoPoint("Mersin", 36.80, 34.63, 10.0));
        presets.put("Kuzey Kutbu (90.0°K, 0.0°)", new GeoPoint("Kuzey Kutbu", 90.0, 0.0, 0.0));
        presets.put("Güney Kutbu (90.0°G, 0.0°)", new GeoPoint("Güney Kutbu", -90.0, 0.0, 0.0));
        presets.put("Quito - Ekvator (0.0°, 78.5°B)", new GeoPoint("Quito (Ekvator)", 0.0, -78.47, 2850.0));
        presets.put("Atlantik Ekvator (0.0°, 15.0°B)", new GeoPoint("Ekvator (Deniz Sev.)", 0.0, -15.0, 0.0));
        presets.put("Everest Zirvesi (28.0°K, 86.9°D)", new GeoPoint("Everest", 27.99, 86.93, 8848.86));
    }

    /**
     * WGS84 normal yercekimi: Somigliana enlem formulu ve elipsoid
     * yuksekligi icin ikinci dereceden duzeltme.
     * Kutup degeri ekvatordan buyuktur; yukseklik arttikca g azalir.
     */
    public static double computeGravity(double latDeg, double altMeters) {
        double clampedLat = Math.max(-90.0, Math.min(90.0, latDeg));
        double height = Math.max(-500.0, altMeters);
        double phi = Math.toRadians(clampedLat);
        double sin2 = Math.pow(Math.sin(phi), 2);

        // Somigliana bağıntısı, enleme bağlı normal yerçekimini verir.
        double gravityAtSeaLevel = EQUATOR_GRAVITY * (1.0 + SOMIGLIANA_K * sin2)
                / Math.sqrt(1.0 - FIRST_ECCENTRICITY_SQ * sin2);

        // Deniz seviyesinden yüksekliğe göre düzeltme.
        double heightFactor = 1.0
                - (2.0 / WGS84_SEMI_MAJOR_AXIS)
                    * (1.0 + WGS84_FLATTENING + WGS84_ROTATION_PARAMETER
                       - 2.0 * WGS84_FLATTENING * sin2) * height
                + (3.0 / (WGS84_SEMI_MAJOR_AXIS * WGS84_SEMI_MAJOR_AXIS))
                    * height * height;

        return gravityAtSeaLevel * heightFactor;
    }

    private void recalculateGravity() {
        this.localGravity = computeGravity(selectedLat, selectedAlt);
    }

    private void focusGlobeOn(double latDeg, double lonDeg) {
        this.yawRad = -Math.toRadians(lonDeg);
        this.pitchRad = Math.max(Math.toRadians(-65.0), Math.min(Math.toRadians(65.0), Math.toRadians(latDeg * 0.65)));
    }

    private void selectLocation(String title, double lat, double lon, double alt, boolean moveCamera) {
        this.selectedTitle = title;
        this.selectedLat = Math.max(-90.0, Math.min(90.0, lat));
        this.selectedLon = Math.max(-180.0, Math.min(180.0, lon));
        this.selectedAlt = alt;
        if (moveCamera) {
            focusGlobeOn(this.selectedLat, this.selectedLon);
        }
        recalculateGravity();
        repaintAll();
    }

    private double getEffectiveGravity() {
        return Math.max(0.0, localGravity + elevatorAccel);
    }

    private double getScaleTension() {
        return fishMassKg * getEffectiveGravity();
    }

    private void initUI() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1280, 760);
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG_DARK);
        setLayout(new BorderLayout(14, 14));

        JPanel root = new JPanel(new BorderLayout(14, 12));
        root.setBackground(BG_DARK);
        root.setBorder(javax.swing.BorderFactory.createEmptyBorder(14, 14, 14, 14));
        setContentPane(root);

        JPanel leftCard = new JPanel(new BorderLayout(10, 10));
        leftCard.setBackground(CARD_BG);
        leftCard.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createLineBorder(CARD_BORDER, 1, true),
                javax.swing.BorderFactory.createEmptyBorder(12, 12, 12, 12)
        ));

        JPanel mapHeader = new JPanel(new BorderLayout(10, 0));
        mapHeader.setOpaque(false);

        JLabel mapTitle = new JLabel("3D DÜNYA HARİTASI");
        mapTitle.setFont(new Font("SansSerif", Font.BOLD, 14));
        mapTitle.setForeground(TEXT_PRIMARY);

        JLabel mapSub = new JLabel("Sürükleyerek döndür, ön yüze tıklayarak konum seç");
        mapSub.setFont(new Font("SansSerif", Font.PLAIN, 12));
        mapSub.setForeground(TEXT_MUTED);

        JPanel titleStack = new JPanel();
        titleStack.setLayout(new javax.swing.BoxLayout(titleStack, javax.swing.BoxLayout.Y_AXIS));
        titleStack.setOpaque(false);
        titleStack.add(mapTitle);
        titleStack.add(mapSub);

        JPanel rightHeader = new JPanel();
        rightHeader.setLayout(new javax.swing.BoxLayout(rightHeader, javax.swing.BoxLayout.X_AXIS));
        rightHeader.setOpaque(false);

        PillButton rotateToggle = new PillButton("Oto Dönüş: AÇIK", ACCENT_GREEN, null);
        rotateToggle.setPreferredSize(new Dimension(132, 30));
        rotateToggle.setOnClickAction(() -> {
            autoRotate = !autoRotate;
            rotateToggle.setText(autoRotate ? "Oto Dönüş: AÇIK" : "Oto Dönüş: KAPALI");
            rotateToggle.setAccent(autoRotate ? ACCENT_GREEN : TEXT_MUTED);
        });

        presetCombo = new JComboBox<>(presets.keySet().toArray(new String[0]));
        presetCombo.setPreferredSize(new Dimension(220, 30));
        presetCombo.setMaximumSize(new Dimension(220, 30));
        presetCombo.setBackground(new Color(30, 41, 68));
        presetCombo.setForeground(TEXT_PRIMARY);
        presetCombo.addActionListener(e -> {
            Object sel = presetCombo.getSelectedItem();
            if (sel != null && presets.containsKey(sel.toString())) {
                GeoPoint p = presets.get(sel.toString());
                selectLocation(p.name, p.latDeg, p.lonDeg, p.altMeters, true);
            }
        });

        rightHeader.add(rotateToggle);
        rightHeader.add(javax.swing.Box.createHorizontalStrut(8));
        rightHeader.add(presetCombo);

        mapHeader.add(titleStack, BorderLayout.WEST);
        mapHeader.add(rightHeader, BorderLayout.EAST);

        globeCanvas = new Globe3DCanvas();
        leftCard.add(mapHeader, BorderLayout.NORTH);
        leftCard.add(globeCanvas, BorderLayout.CENTER);
        // Sol sütunda dünya ve telemetri, sağ sütunda asansör ve kontroller bulunur.
        JPanel mainViews = new JPanel(new java.awt.GridLayout(1, 2, 14, 0));
        mainViews.setOpaque(false);

        JPanel leftColumn = new JPanel(new BorderLayout(0, 10));
        leftColumn.setOpaque(false);
        leftColumn.add(leftCard, BorderLayout.CENTER);
        telemetryCanvas = new TelemetryCanvas();
        // Telemetri satırlarının tamamı rahatça görünsün.
        telemetryCanvas.setPreferredSize(new Dimension(500, 195));
        telemetryCanvas.setMinimumSize(new Dimension(300, 180));
        leftColumn.add(telemetryCanvas, BorderLayout.SOUTH);

        JPanel rightColumn = new JPanel(new BorderLayout(0, 10));
        rightColumn.setOpaque(false);
        elevatorCanvas = new ModernElevatorCanvas();
        elevatorCanvas.setMinimumSize(new Dimension(320, 300));
        rightColumn.add(elevatorCanvas, BorderLayout.CENTER);
        JPanel controlsCard = buildModernControlsCard();
        controlsCard.setPreferredSize(new Dimension(500, 178));
        rightColumn.add(controlsCard, BorderLayout.SOUTH);

        mainViews.add(leftColumn);
        mainViews.add(rightColumn);
        root.add(mainViews, BorderLayout.CENTER);
    }

    private JPanel buildModernControlsCard() {
        JPanel card = new JPanel();
        card.setLayout(new javax.swing.BoxLayout(card, javax.swing.BoxLayout.Y_AXIS));
        card.setBackground(CARD_BG);
        card.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createLineBorder(CARD_BORDER, 1, true),
                javax.swing.BorderFactory.createEmptyBorder(10, 12, 10, 12)
        ));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 190));

        accelBar = new ModernSliderBar("Asansör İvmesi (a)", -8.0, 8.0, 0.0, " m/s²", ACCENT_BLUE, val -> {
            targetAccel = val;
            repaintAll();
        });
        accelBar.setPreferredSize(new Dimension(390, 42));
        accelBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));

        massBar = new ModernSliderBar("Balık Kütlesi (m)", 0.5, 10.0, fishMassKg, " kg", ACCENT_AMBER, val -> {
            fishMassKg = val;
            repaintAll();
        });
        massBar.setPreferredSize(new Dimension(390, 42));
        massBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));

        JPanel quickRow = new JPanel(new java.awt.GridLayout(1, 3, 8, 0));
        quickRow.setOpaque(false);
        quickRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));

        PillButton btnUp = new PillButton("Yukarı (+4 m/s²)", ACCENT_GREEN, () -> {
            targetAccel = 4.0;
            accelBar.setValue(4.0);
            repaintAll();
        });
        PillButton btnZero = new PillButton("Sabit (0)", ACCENT_BLUE, () -> {
            targetAccel = 0.0;
            accelBar.setValue(0.0);
            repaintAll();
        });
        PillButton btnDown = new PillButton("Aşağı (-4 m/s²)", ACCENT_RED, () -> {
            targetAccel = -4.0;
            accelBar.setValue(-4.0);
            repaintAll();
        });

        quickRow.add(btnUp);
        quickRow.add(btnZero);
        quickRow.add(btnDown);

        card.add(accelBar);
        card.add(javax.swing.Box.createVerticalStrut(4));
        card.add(massBar);
        card.add(javax.swing.Box.createVerticalStrut(8));
        card.add(quickRow);

        return card;
    }

    private void repaintAll() {
        if (globeCanvas != null) {
            globeCanvas.repaint();
        }
        if (elevatorCanvas != null) {
            elevatorCanvas.repaint();
        }
        if (telemetryCanvas != null) {
            telemetryCanvas.repaint();
        }
    }

    private void startSimulationLoop() {
        final double dt = 0.02;
        Timer timer = new Timer(20, e -> {
            if (autoRotate && !userDraggingGlobe) {
                yawRad += 0.35 * dt;
                if (yawRad > Math.PI * 2.0) {
                    yawRad -= Math.PI * 2.0;
                }
            }

            // İvme değişimini yumuşatarak ani hareketleri önle.
            elevatorAccel += (targetAccel - elevatorAccel) * Math.min(1.0, dt * 7.0);

            // Pozitif hız ve ivme yukarı yönü temsil eder.
            elevatorVelocity += elevatorAccel * dt;
            elevatorVelocity = Math.max(-6.0, Math.min(6.0, elevatorVelocity));
            elevatorNormY += elevatorVelocity * dt * 0.13;

            if (elevatorNormY > 0.94) {
                elevatorNormY = 0.94;
                if (elevatorVelocity > 0) elevatorVelocity = 0;
            } else if (elevatorNormY < 0.06) {
                elevatorNormY = 0.06;
                if (elevatorVelocity < 0) elevatorVelocity = 0;
            }
            motorAngleRad += elevatorVelocity * dt * 0.9;

            double tension = getScaleTension();
            double targetExt = Math.max(-10.0, Math.min(22.0, ((tension - fishMassKg * 9.8) / 80.0) * 16.0));
            double springForce = (targetExt - springExtensionPx) * 85.0 - springVelPx * 11.0;
            springVelPx += springForce * dt;
            springExtensionPx += springVelPx * dt;

            if (globeCanvas != null) {
                // Dünya küresini yaklaşık 24 FPS hızında yenile.
                if ((simulationFrameCounter++ % 2) == 0) {
                    globeCanvas.repaint();
                }
            }
            if (elevatorCanvas != null) elevatorCanvas.repaint();
            if (telemetryCanvas != null) telemetryCanvas.repaint();
        });
        timer.start();
    }

    @FunctionalInterface
    private interface ValueChangeListener {
        void onValueChanged(double newValue);
    }

    private static final class ModernSliderBar extends JPanel {
        private final String title;
        private final double min;
        private final double max;
        private final String unit;
        private final Color accent;
        private final ValueChangeListener listener;
        private double value;
        private boolean dragging = false;

        ModernSliderBar(String title, double min, double max, double initial, String unit,
                        Color accent, ValueChangeListener listener) {
            this.title = title;
            this.min = min;
            this.max = max;
            this.value = initial;
            this.unit = unit;
            this.accent = accent;
            this.listener = listener;
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    dragging = true;
                    updateFromX(e.getX());
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    dragging = false;
                }
            });

            addMouseMotionListener(new MouseMotionAdapter() {
                @Override
                public void mouseDragged(MouseEvent e) {
                    if (dragging) {
                        updateFromX(e.getX());
                    }
                }
            });
        }

        void setValue(double v) {
            this.value = Math.max(min, Math.min(max, v));
            repaint();
        }

        private void updateFromX(int mx) {
            int pad = 6;
            int barW = Math.max(20, getWidth() - pad * 2);
            double ratio = Math.max(0.0, Math.min(1.0, (mx - pad) / (double) barW));
            double raw = min + ratio * (max - min);
            value = Math.round(raw * 10.0) / 10.0;
            if (listener != null) {
                listener.onValueChanged(value);
            }
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            g2.setFont(new Font("SansSerif", Font.BOLD, 12));
            g2.setColor(TEXT_PRIMARY);
            g2.drawString(title, 6, 14);

            String valStr = String.format(Locale.US, (min < 0 ? "%+.1f" : "%.1f") + "%s", value, unit);
            int valW = g2.getFontMetrics().stringWidth(valStr);
            g2.setColor(accent);
            g2.drawString(valStr, w - valW - 6, 14);

            int pad = 6;
            int trackY = 24;
            int trackH = 8;
            int trackW = Math.max(20, w - pad * 2);

            g2.setColor(new Color(30, 41, 68));
            g2.fill(new RoundRectangle2D.Float(pad, trackY, trackW, trackH, 8, 8));

            double norm = (value - min) / (max - min);
            int thumbX = pad + (int) (norm * trackW);

            if (min < 0) {
                int zeroX = pad + (int) (((0.0 - min) / (max - min)) * trackW);
                int x1 = Math.min(zeroX, thumbX);
                int fw = Math.abs(thumbX - zeroX);
                g2.setColor(accent);
                g2.fill(new RoundRectangle2D.Float(x1, trackY, fw, trackH, 8, 8));
            } else {
                g2.setColor(accent);
                g2.fill(new RoundRectangle2D.Float(pad, trackY, Math.max(0, thumbX - pad), trackH, 8, 8));
            }

            g2.setColor(Color.WHITE);
            g2.fillOval(thumbX - 7, trackY - 3, 14, 14);
            g2.setColor(accent);
            g2.setStroke(new BasicStroke(2f));
            g2.drawOval(thumbX - 7, trackY - 3, 14, 14);

            g2.dispose();
        }
    }

    private static final class PillButton extends JPanel {
        private String text;
        private Color accent;
        private Runnable action;
        private boolean hover = false;

        PillButton(String text, Color accent, Runnable action) {
            this.text = text;
            this.accent = accent;
            this.action = action;
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    if (action != null) {
                        action.run();
                    }
                }
            });
        }

        void setText(String text) {
            this.text = text;
            repaint();
        }

        void setAccent(Color accent) {
            this.accent = accent;
            repaint();
        }

        void setOnClickAction(Runnable action) {
            this.action = action;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();

            g2.setColor(hover ? new Color(37, 51, 84) : new Color(27, 37, 61));
            g2.fill(new RoundRectangle2D.Float(0, 0, w, h, 10, 10));

            g2.setColor(hover ? accent : CARD_BORDER);
            g2.setStroke(new BasicStroke(1.4f));
            g2.draw(new RoundRectangle2D.Float(0.7f, 0.7f, w - 1.4f, h - 1.4f, 10, 10));

            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.setColor(accent);
            int tw = g2.getFontMetrics().stringWidth(text);
            int th = g2.getFontMetrics().getAscent();
            g2.drawString(text, (w - tw) / 2, (h + th) / 2 - 2);

            g2.dispose();
        }
    }

    private final class Globe3DCanvas extends JPanel {
        private Point lastDragPt = null;
        private boolean movedDuringDrag = false;
        private volatile BufferedImage earthTexture;
        private volatile boolean satelliteLoaded = false;
        private volatile String textureStatus = "Uydu görüntüsü yükleniyor...";
        // Harita görüntüsüyle kamera açılarını aynı karede sakla.
        private static final class SphereRenderFrame {
            final BufferedImage image;
            final int centerX;
            final int centerY;
            final int radius;
            final double yaw;
            final double pitch;

            SphereRenderFrame(BufferedImage image, int centerX, int centerY,
                              int radius, double yaw, double pitch) {
                this.image = image;
                this.centerX = centerX;
                this.centerY = centerY;
                this.radius = radius;
                this.yaw = yaw;
                this.pitch = pitch;
            }
        }

        private volatile SphereRenderFrame renderedFrame;
        private volatile boolean rendererRunning = true;

        Globe3DCanvas() {
            this.earthTexture = buildBuiltInWorldTexture(720, 360); // İnternet bağlantısı yoksa kullanılacak yedek doku.
            loadSatelliteTexture();
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
            setToolTipText("Döndürmek için sürükle • Yakınlaştırmak için fare tekerleğini kullan");

            addMouseWheelListener(e -> {
                globeZoom *= (e.getWheelRotation() < 0) ? 1.12 : 1.0 / 1.12;
                globeZoom = Math.max(1.0, Math.min(2.6, globeZoom));
                repaint();
            });

            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    lastDragPt = e.getPoint();
                    movedDuringDrag = false;
                    userDraggingGlobe = true;
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (!movedDuringDrag) {
                        handleGlobeClick(e.getX(), e.getY());
                    }
                    lastDragPt = null;
                    userDraggingGlobe = false;
                }
            });

            addMouseMotionListener(new MouseMotionAdapter() {
                @Override
                public void mouseDragged(MouseEvent e) {
                    if (lastDragPt != null) {
                        int dx = e.getX() - lastDragPt.x;
                        int dy = e.getY() - lastDragPt.y;
                        if (Math.abs(dx) + Math.abs(dy) > 2) {
                            movedDuringDrag = true;
                        }
                        yawRad += dx * 0.008;
                        pitchRad = Math.max(Math.toRadians(-75.0),
                                Math.min(Math.toRadians(75.0), pitchRad + dy * 0.008));
                        lastDragPt = e.getPoint();
                        repaintAll();
                    }
                }
            });

            startSphereRenderer();
        }

        /** Dünya görüntüsünü arayüz iş parçacığından bağımsız üretir. */
        private void startSphereRenderer() {
            Thread renderer = new Thread(() -> {
                while (rendererRunning) {
                    long startedAt = System.nanoTime();
                    int w = getWidth();
                    int h = getHeight();
                    if (w > 0 && h > 0) {
                        int cx = w / 2;
                        int cy = h / 2 - 8;
                        double frameYaw = yawRad;
                        double framePitch = pitchRad;
                        double frameZoom = globeZoom;
                        BufferedImage frameTexture = earthTexture;
                        int radius = (int) (Math.max(60, Math.min(w, h - 55) / 2 - 14) * frameZoom);
                        BufferedImage image = createSphereFrame(radius, frameYaw, framePitch, frameTexture);
                        renderedFrame = new SphereRenderFrame(image, cx, cy, radius, frameYaw, framePitch);
                        SwingUtilities.invokeLater(this::repaint);
                    }
                    long elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L;
                    long waitMs = Math.max(5L, 42L - elapsedMs); // yaklaşık 24 FPS
                    try {
                        Thread.sleep(waitMs);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }, "earth-sphere-renderer");
            renderer.setDaemon(true);
            renderer.start();
        }

        /**
         * ArcGIS World Imagery katmanından gerçek uydu dokusu indirir.
         * İndirme Swing arayüzünü kilitlememesi için arka plan iş parçacığında yapılır.
         */
        private void loadSatelliteTexture() {
            Thread loader = new Thread(() -> {
                final int columns = 4;
                final int rows = 2;
                final int tileSize = 1024;
                final int textureWidth = columns * tileSize;
                final int textureHeight = rows * tileSize;

                try {
                    BufferedImage highResolutionTexture = new BufferedImage(
                            textureWidth, textureHeight, BufferedImage.TYPE_INT_RGB);
                    Graphics2D textureGraphics = highResolutionTexture.createGraphics();
                    textureGraphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                            RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    textureGraphics.setRenderingHint(RenderingHints.KEY_RENDERING,
                            RenderingHints.VALUE_RENDER_QUALITY);

                    for (int row = 0; row < rows; row++) {
                        for (int col = 0; col < columns; col++) {
                            double minLon = -180.0 + col * 90.0;
                            double maxLon = minLon + 90.0;
                            double maxLat = 90.0 - row * 90.0;
                            double minLat = maxLat - 90.0;

                            String bbox = String.format(Locale.US, "%.1f,%.1f,%.1f,%.1f",
                                    minLon, minLat, maxLon, maxLat);
                            String imageUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/"
                                    + "World_Imagery/MapServer/export"
                                    + "?bbox=" + bbox
                                    + "&bboxSR=4326&imageSR=4326"
                                    + "&size=" + tileSize + "," + tileSize
                                    + "&format=jpg&f=image";

                            URLConnection connection = new URL(imageUrl).openConnection();
                            connection.setConnectTimeout(15000);
                            connection.setReadTimeout(30000);
                            connection.setRequestProperty("User-Agent", "JavaEarthGlobe/2.0");

                            BufferedImage tile;
                            try (java.io.InputStream input = connection.getInputStream()) {
                                tile = ImageIO.read(input);
                            }
                            if (tile == null) {
                                throw new IOException("Uydu görüntüsü parçası okunamadı: " + bbox);
                            }

                            textureGraphics.drawImage(tile,
                                    col * tileSize, row * tileSize,
                                    tileSize, tileSize, null);
                            textureStatus = "Yüksek çözünürlüklü uydu haritası yükleniyor... %"
                                    + ((row * columns + col + 1) * 100 / (rows * columns));
                            SwingUtilities.invokeLater(this::repaint);
                        }
                    }

                    textureGraphics.dispose();
                    earthTexture = highResolutionTexture;
                    satelliteLoaded = true;
                    textureStatus = "Yüksek çözünürlüklü uydu görüntüsü • 4096 × 2048";
                } catch (IOException | RuntimeException ex) {
                    textureStatus = "Uydu görüntüsü yüklenemedi • Yedek harita kullanılıyor";
                }
                SwingUtilities.invokeLater(this::repaint);
            }, "high-resolution-satellite-loader");
            loader.setDaemon(true);
            loader.start();
        }

        private BufferedImage buildBuiltInWorldTexture(int texW, int texH) {
            BufferedImage maskImg = new BufferedImage(texW, texH, BufferedImage.TYPE_INT_ARGB);
            Graphics2D mg = maskImg.createGraphics();
            mg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            mg.setColor(Color.BLACK);
            mg.fillRect(0, 0, texW, texH);

            double[][][] landmasses = {
                {{-168, 65}, {-163, 70}, {-155, 71}, {-140, 70}, {-125, 71}, {-110, 74}, {-95, 74},
                 {-82, 72}, {-65, 65}, {-64, 58}, {-55, 51}, {-62, 46}, {-67, 44}, {-71, 41},
                 {-75, 35}, {-81, 31}, {-80, 25}, {-83, 28}, {-89, 29}, {-95, 29}, {-97, 26},
                 {-96, 20}, {-91, 21}, {-87, 21}, {-87, 16}, {-83, 10}, {-79, 8}, {-84, 9},
                 {-92, 14}, {-105, 19}, {-110, 24}, {-114, 31}, {-120, 34}, {-124, 41},
                 {-125, 48}, {-135, 56}, {-146, 60}, {-160, 55}, {-166, 60}},
                {{-52, 60}, {-43, 60}, {-37, 65}, {-22, 70}, {-19, 77}, {-25, 82},
                 {-44, 83}, {-60, 77}, {-68, 76}, {-56, 68}},
                {{-77, 11}, {-72, 12}, {-62, 10}, {-51, 2}, {-44, -2}, {-35, -6}, {-38, -13},
                 {-41, -21}, {-48, -26}, {-53, -33}, {-58, -38}, {-65, -43}, {-68, -51},
                 {-67, -55}, {-74, -52}, {-75, -45}, {-73, -37}, {-71, -29}, {-70, -18},
                 {-77, -12}, {-81, -5}, {-79, 1}},
                {{-9, 38}, {-9, 43}, {-2, 43}, {-4, 48}, {2, 51}, {8, 54}, {10, 57},
                 {6, 60}, {11, 63}, {18, 69}, {28, 71}, {31, 69}, {24, 65}, {20, 60},
                 {24, 59}, {28, 60}, {38, 66}, {45, 68}, {58, 69}, {60, 56}, {53, 52},
                 {48, 46}, {39, 46}, {37, 45}, {33, 45}, {29, 46}, {28, 41}, {26, 40},
                 {23, 38}, {22, 36}, {18, 40}, {15, 38}, {12, 42}, {14, 45}, {9, 44},
                 {3, 42}, {-5, 36}},
                {{-17, 15}, {-16, 21}, {-12, 28}, {-6, 36}, {3, 37}, {10, 37}, {11, 33},
                 {20, 32}, {25, 31}, {32, 31}, {35, 27}, {40, 18}, {43, 12}, {51, 12},
                 {49, 6}, {41, -2}, {40, -11}, {36, -18}, {32, -26}, {28, -33}, {18, -34},
                 {15, -26}, {12, -17}, {12, -6}, {9, 1}, {9, 5}, {2, 6}, {-8, 5}, {-14, 10}},
                {{60, 56}, {60, 69}, {75, 72}, {105, 77}, {135, 72}, {165, 69}, {178, 66},
                 {163, 60}, {157, 51}, {142, 53}, {136, 44}, {130, 42}, {128, 35}, {125, 38},
                 {122, 40}, {122, 31}, {118, 24}, {109, 21}, {108, 12}, {103, 2}, {100, 13},
                 {97, 16}, {92, 22}, {88, 22}, {80, 13}, {77, 8}, {72, 19}, {68, 23},
                 {60, 25}, {56, 26}, {51, 29}, {48, 30}, {56, 23}, {59, 17}, {53, 13},
                 {44, 13}, {35, 29}, {36, 36}, {29, 37}, {26, 40}, {35, 42}, {41, 42},
                 {48, 39}, {53, 45}, {53, 52}},
                {{114, -22}, {122, -18}, {130, -12}, {136, -12}, {142, -11}, {143, -15},
                 {149, -20}, {153, -28}, {150, -37}, {139, -35}, {134, -34}, {129, -32},
                 {115, -34}, {113, -26}},
                {{-180, -72}, {-120, -75}, {-60, -76}, {0, -74}, {60, -73}, {120, -74},
                 {180, -72}, {180, -90}, {-180, -90}}
            };

            mg.setColor(Color.WHITE);
            for (double[][] polyCoords : landmasses) {
                Polygon p = new Polygon();
                for (double[] c : polyCoords) {
                    int px = (int) Math.round(((c[0] + 180.0) / 360.0) * texW);
                    int py = (int) Math.round(((90.0 - c[1]) / 180.0) * texH);
                    p.addPoint(px, py);
                }
                mg.fillPolygon(p);
            }
            mg.dispose();

            BufferedImage tex = new BufferedImage(texW, texH, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < texH; y++) {
                double lat = 90.0 - (y / (double) texH) * 180.0;
                double absLat = Math.abs(lat);
                for (int x = 0; x < texW; x++) {
                    boolean isLand = (maskImg.getRGB(x, y) & 0x00FFFFFF) > 0x808080;
                    double n = Math.sin(x * 0.14) * Math.cos(y * 0.17) * 0.5
                             + Math.sin((x + y) * 0.06) * 0.5;

                    int r, g, b;
                    if (absLat > 74.0 || (lat < -68.0 && isLand)) {
                        r = 232;
                        g = 240;
                        b = 248;
                    } else if (isLand) {
                        double desertFactor = Math.exp(-Math.pow((absLat - 23.0) / 8.5, 2.0));
                        double mountainFactor = Math.max(0.0, n) * 0.45;

                        int vegR = 54, vegG = 122, vegB = 68;
                        int desR = 188, desG = 152, desB = 98;
                        int mtnR = 116, mtnG = 96, mtnB = 80;

                        r = (int) (vegR * (1.0 - desertFactor) + desR * desertFactor);
                        g = (int) (vegG * (1.0 - desertFactor) + desG * desertFactor);
                        b = (int) (vegB * (1.0 - desertFactor) + desB * desertFactor);

                        r = (int) (r * (1.0 - mountainFactor) + mtnR * mountainFactor);
                        g = (int) (g * (1.0 - mountainFactor) + mtnG * mountainFactor);
                        b = (int) (b * (1.0 - mountainFactor) + mtnB * mountainFactor);

                        double shade = 1.0 + n * 0.12;
                        r = Math.max(0, Math.min(255, (int) (r * shade)));
                        g = Math.max(0, Math.min(255, (int) (g * shade)));
                        b = Math.max(0, Math.min(255, (int) (b * shade)));
                    } else {
                        double depthWave = 1.0 + n * 0.08;
                        r = Math.max(0, Math.min(255, (int) (16 * depthWave)));
                        g = Math.max(0, Math.min(255, (int) (58 * depthWave)));
                        b = Math.max(0, Math.min(255, (int) (118 * depthWave)));
                    }

                    tex.setRGB(x, y, (255 << 24) | (r << 16) | (g << 8) | b);
                }
            }
            return tex;
        }

        private void handleGlobeClick(int mx, int my) {
            int w = getWidth();
            int h = getHeight();
            SphereRenderFrame shown = renderedFrame;
            int cx = shown != null ? shown.centerX : w / 2;
            int cy = shown != null ? shown.centerY : h / 2 - 8;
            int r = shown != null ? shown.radius
                    : (int) (Math.max(60, Math.min(w, h - 55) / 2 - 14) * globeZoom);
            double clickYaw = shown != null ? shown.yaw : yawRad;
            double clickPitch = shown != null ? shown.pitch : pitchRad;

            double nx = (mx - cx) / (double) r;
            double ny = (my - cy) / (double) r;
            double d2 = nx * nx + ny * ny;
            if (d2 > 1.0) return;

            double xCam = nx;
            double yCam = -ny;
            double zCam = Math.sqrt(Math.max(0.0, 1.0 - d2));

            double y1 = yCam * Math.cos(clickPitch) + zCam * Math.sin(clickPitch);
            double z1 = -yCam * Math.sin(clickPitch) + zCam * Math.cos(clickPitch);
            double xWorld = xCam * Math.cos(clickYaw) - z1 * Math.sin(clickYaw);
            double zWorld = xCam * Math.sin(clickYaw) + z1 * Math.cos(clickYaw);

            double latDeg = Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, y1))));
            double lonDeg = Math.toDegrees(Math.atan2(xWorld, zWorld));
            selectLocation("3D Küre Seçimi", latDeg, lonDeg, 0.0, false);
        }

        private double[] projectGeo(double latDeg, double lonDeg, int cx, int cy, int r,
                                    double frameYaw, double framePitch) {
            double phi = Math.toRadians(latDeg);
            double lam = Math.toRadians(lonDeg);

            double cosPhi = Math.cos(phi);
            double x = cosPhi * Math.sin(lam);
            double y = Math.sin(phi);
            double z = cosPhi * Math.cos(lam);

            double xYaw = x * Math.cos(frameYaw) + z * Math.sin(frameYaw);
            double zYaw = -x * Math.sin(frameYaw) + z * Math.cos(frameYaw);
            double yPitch = y * Math.cos(framePitch) - zYaw * Math.sin(framePitch);
            double zPitch = y * Math.sin(framePitch) + zYaw * Math.cos(framePitch);

            return new double[]{cx + xYaw * r, cy - yPitch * r, zPitch};
        }

        private BufferedImage createSphereFrame(int r, double yaw, double pitch, BufferedImage texture) {
            int diameter = Math.max(2, r * 2);
            BufferedImage frame = new BufferedImage(diameter, diameter, BufferedImage.TYPE_INT_ARGB);
            int[] output = ((DataBufferInt) frame.getRaster().getDataBuffer()).getData();
            int texW = texture.getWidth();
            int texH = texture.getHeight();
            int[] texturePixels = ((DataBufferInt) texture.getRaster().getDataBuffer()).getData();

            double cosYaw = Math.cos(yaw);
            double sinYaw = Math.sin(yaw);
            double cosPitch = Math.cos(pitch);
            double sinPitch = Math.sin(pitch);
            double lx = -0.35, ly = 0.45, lz = 0.82;
            double lLen = Math.sqrt(lx * lx + ly * ly + lz * lz);
            lx /= lLen;
            ly /= lLen;
            lz /= lLen;

            // Küre, ara çözünürlük kullanılmadan doğrudan çizilir.
            for (int py = 0; py < diameter; py++) {
                double yCam = (r - py - 0.5) / (double) r;
                double y2 = yCam * yCam;
                int rowOffset = py * diameter;
                for (int px = 0; px < diameter; px++) {
                    double xCam = (px + 0.5 - r) / (double) r;
                    double r2 = xCam * xCam + y2;
                    if (r2 > 1.0) continue;

                    double zCam = Math.sqrt(1.0 - r2);
                    double y1 = yCam * cosPitch + zCam * sinPitch;
                    double z1 = -yCam * sinPitch + zCam * cosPitch;
                    double xWorld = xCam * cosYaw - z1 * sinYaw;
                    double zWorld = xCam * sinYaw + z1 * cosYaw;

                    double lat = Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, y1))));
                    double lon = Math.toDegrees(Math.atan2(xWorld, zWorld));
                    int tx = (int) (((lon + 180.0) / 360.0) * (texW - 1));
                    int ty = (int) (((90.0 - lat) / 180.0) * (texH - 1));
                    tx = Math.max(0, Math.min(texW - 1, tx));
                    ty = Math.max(0, Math.min(texH - 1, ty));

                    int argb = texturePixels[ty * texW + tx];
                    int cr = (argb >> 16) & 0xFF;
                    int cg = (argb >> 8) & 0xFF;
                    int cb = argb & 0xFF;
                    double light = Math.max(0.32, xCam * lx + yCam * ly + zCam * lz);
                    cr = Math.min(255, (int) (cr * light));
                    cg = Math.min(255, (int) (cg * light));
                    cb = Math.min(255, (int) (cb * light));
                    output[rowOffset + px] = (0xFF << 24) | (cr << 16) | (cg << 8) | cb;
                }
            }
            return frame;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();

            g2.setPaint(new GradientPaint(0, 0, new Color(5, 12, 27), 0, h, new Color(12, 27, 48)));
            g2.fill(new RoundRectangle2D.Float(0, 0, w, h, 12, 12));

            SphereRenderFrame shown = renderedFrame;
            int cx = shown != null ? shown.centerX : w / 2;
            int cy = shown != null ? shown.centerY : h / 2 - 8;
            int r = shown != null ? shown.radius
                    : (int) (Math.max(60, Math.min(w, h - 55) / 2 - 14) * globeZoom);
            double frameYaw = shown != null ? shown.yaw : yawRad;
            double framePitch = shown != null ? shown.pitch : pitchRad;

            g2.setColor(new Color(56, 189, 248, 24));
            g2.fillOval(cx - r - 18, cy - r - 18, (r + 18) * 2, (r + 18) * 2);
            g2.setColor(new Color(56, 189, 248, 42));
            g2.setStroke(new BasicStroke(5f));
            g2.drawOval(cx - r - 3, cy - r - 3, (r + 3) * 2, (r + 3) * 2);

            if (shown != null) {
                Object oldInterpolation = g2.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2.drawImage(shown.image, shown.centerX - shown.radius, shown.centerY - shown.radius,
                        shown.radius * 2, shown.radius * 2, null);
                if (oldInterpolation != null) {
                    g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldInterpolation);
                }
            }

            RadialGradientPaint rimShade = new RadialGradientPaint(
                    cx, cy, r,
                    new float[]{0.80f, 1.0f},
                    new Color[]{new Color(0, 0, 0, 0), new Color(6, 18, 38, 125)}
            );
            g2.setPaint(rimShade);
            g2.fillOval(cx - r, cy - r, r * 2, r * 2);

            // Seçili konumu, ekranda gösterilen kamera açısına göre çiz.
            double[] sel = projectGeo(selectedLat, selectedLon, cx, cy, r, frameYaw, framePitch);
            if (sel[2] > 0.0) {
                int sx = (int) Math.round(sel[0]);
                int sy = (int) Math.round(sel[1]);
                g2.setColor(new Color(239, 68, 68, 95));
                g2.fillOval(sx - 13, sy - 13, 26, 26);
                g2.setColor(ACCENT_RED);
                g2.fillOval(sx - 6, sy - 6, 12, 12);
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(1.8f));
                g2.drawOval(sx - 6, sy - 6, 12, 12);
            }

            g2.setColor(new Color(255, 255, 255, 160));
            g2.setStroke(new BasicStroke(1.5f));
            g2.drawOval(cx - r, cy - r, r * 2, r * 2);

            g2.setFont(new Font("SansSerif", Font.BOLD, 10));
            g2.setColor(satelliteLoaded ? new Color(110, 231, 183) : new Color(251, 191, 36));
            g2.drawString(textureStatus, 16, 20);

            g2.setColor(new Color(15, 23, 42, 230));
            g2.fill(new RoundRectangle2D.Float(12, h - 38, w - 24, 26, 8, 8));
            g2.setColor(TEXT_PRIMARY);
            g2.setFont(new Font("Monospaced", Font.BOLD, 11));
            g2.drawString(String.format(Locale.US,
                    "%s  |  Enlem: %.2f° %s  |  Boylam: %.2f° %s  |  g_yerel = %.5f m/s²",
                    selectedTitle, Math.abs(selectedLat), selectedLat >= 0 ? "K" : "G",
                    Math.abs(selectedLon), selectedLon >= 0 ? "D" : "B", localGravity),
                    20, h - 21);

            g2.dispose();
        }
    }

    private final class ModernElevatorCanvas extends JPanel {
        ModernElevatorCanvas() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

            int componentW = getWidth();
            int componentH = getHeight();
            if (componentW < 20 || componentH < 20) {
                g2.dispose();
                return;
            }

            // Asansör kuyusunun ve mekanik parçaların konumları.
            final double designW = 600.0;
            final double designH = 430.0;
            double scale = Math.min((componentW - 12.0) / designW, (componentH - 12.0) / designH);
            scale = Math.max(0.1, scale);
            g2.translate((componentW - designW * scale) / 2.0,
                    (componentH - designH * scale) / 2.0);
            g2.scale(scale, scale);

            g2.setColor(CARD_BG);
            g2.fill(new RoundRectangle2D.Float(0, 0, (float) designW, (float) designH, 18, 18));
            g2.setColor(CARD_BORDER);
            g2.setStroke(new BasicStroke(1.3f));
            g2.draw(new RoundRectangle2D.Float(0.7f, 0.7f, (float) designW - 1.4f,
                    (float) designH - 1.4f, 18, 18));

            // Başlık ve hareket bilgisi için üst şerit.
            g2.setFont(new Font("SansSerif", Font.BOLD, 17));
            g2.setColor(TEXT_PRIMARY);
            g2.drawString("ÇEKİŞLİ ASANSÖR SİSTEMİ", 22, 31);
            String motionState;
            Color stateColor;
            if (Math.abs(elevatorVelocity) < 0.08 && Math.abs(elevatorAccel) < 0.08) {
                motionState = "DURUYOR";
                stateColor = TEXT_MUTED;
            } else if (elevatorVelocity > 0.08) {
                motionState = "YUKARI HAREKET";
                stateColor = ACCENT_GREEN;
            } else if (elevatorVelocity < -0.08) {
                motionState = "AŞAĞI HAREKET";
                stateColor = ACCENT_RED;
            } else {
                motionState = elevatorAccel >= 0 ? "YUKARI İVMELENİYOR" : "AŞAĞI İVMELENİYOR";
                stateColor = ACCENT_AMBER;
            }
            g2.setFont(new Font("Monospaced", Font.BOLD, 11));
            g2.setColor(stateColor);
            g2.drawString(motionState, 440, 31);

            // Asansör kuyusu ve kat seviyeleri.
            int shaftX = 24;
            int shaftY = 88;
            int shaftW = 340;
            int shaftH = 310;
            g2.setPaint(new GradientPaint(shaftX, shaftY, new Color(7, 15, 29),
                    shaftX + shaftW, shaftY + shaftH, new Color(24, 38, 59)));
            g2.fillRoundRect(shaftX, shaftY, shaftW, shaftH, 12, 12);
            g2.setColor(new Color(91, 108, 137));
            g2.setStroke(new BasicStroke(2.2f));
            g2.drawRoundRect(shaftX, shaftY, shaftW, shaftH, 12, 12);

            // Kat kirişleri.
            for (int i = 1; i <= 4; i++) {
                int fy = shaftY + i * shaftH / 5;
                g2.setColor(new Color(100, 116, 139, 75));
                g2.setStroke(new BasicStroke(1.1f));
                g2.drawLine(shaftX + 8, fy, shaftX + shaftW - 8, fy);
            }

            // Kılavuz raylar ve bağlantı noktaları.
            int railL = shaftX + 22;
            int railR = shaftX + shaftW - 22;
            g2.setColor(new Color(71, 85, 105));
            g2.setStroke(new BasicStroke(8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.drawLine(railL, shaftY + 18, railL, shaftY + shaftH - 18);
            g2.drawLine(railR, shaftY + 18, railR, shaftY + shaftH - 18);
            g2.setColor(new Color(203, 213, 225, 175));
            g2.setStroke(new BasicStroke(1.5f));
            g2.drawLine(railL - 2, shaftY + 18, railL - 2, shaftY + shaftH - 18);
            g2.drawLine(railR - 2, shaftY + 18, railR - 2, shaftY + shaftH - 18);
            for (int yy = shaftY + 35; yy < shaftY + shaftH - 20; yy += 48) {
                g2.setColor(new Color(100, 116, 139));
                g2.fillRoundRect(railL - 8, yy, 16, 7, 3, 3);
                g2.fillRoundRect(railR - 8, yy, 16, 7, 3, 3);
            }

            int cabinW = 128;
            int cabinH = 150;
            int travel = shaftH - cabinH - 42;
            int cabinX = shaftX + 48;
            int cabinY = shaftY + 22 + (int) Math.round((1.0 - elevatorNormY) * travel);
            int cwW = 48;
            int cwH = 112;
            int cwX = shaftX + shaftW - 82;
            int cwY = shaftY + 26 + (int) Math.round(elevatorNormY * travel);

            // Motor ve makine dairesi.
            g2.setColor(new Color(30, 41, 59));
            g2.fillRoundRect(shaftX + 112, 49, 150, 34, 8, 8);
            g2.setColor(new Color(100, 116, 139));
            g2.setStroke(new BasicStroke(1.5f));
            g2.drawRoundRect(shaftX + 112, 49, 150, 34, 8, 8);
            g2.setPaint(new GradientPaint(shaftX + 125, 52, new Color(56, 189, 248),
                    shaftX + 155, 79, new Color(14, 116, 144)));
            g2.fillRoundRect(shaftX + 124, 56, 26, 20, 5, 5);
            g2.setColor(new Color(203, 213, 225));
            g2.fillRoundRect(shaftX + 158, 57, 88, 18, 4, 4);
            g2.setColor(new Color(71, 85, 105));
            g2.drawRoundRect(shaftX + 158, 57, 88, 18, 4, 4);

            // Tahrik kasnağı.
            int sheaveX = shaftX + 190;
            int sheaveY = shaftY + 8;
            int sheaveR = 27;

            // Halatlar kasnaktan geçerek kabinle karşı ağırlığı birbirine bağlar.
            g2.setColor(new Color(203, 213, 225));
            g2.setStroke(new BasicStroke(2.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int offset : new int[]{-5, 5}) {
                java.awt.geom.Path2D cable = new java.awt.geom.Path2D.Double();
                cable.moveTo(cabinX + cabinW - 10 + offset, cabinY + 5);
                cable.lineTo(sheaveX - 22 + offset, sheaveY - 4);
                cable.curveTo(sheaveX - 10 + offset, sheaveY - sheaveR - 4,
                        sheaveX + 10 + offset, sheaveY - sheaveR - 4,
                        sheaveX + 22 + offset, sheaveY - 4);
                cable.lineTo(cwX + 10 + offset, cwY + 4);
                g2.draw(cable);
            }

            // Kasnak gövdesi ve dönüş kolları.
            g2.setColor(new Color(8, 15, 28));
            g2.fillOval(sheaveX - sheaveR - 4, sheaveY - sheaveR - 4,
                    (sheaveR + 4) * 2, (sheaveR + 4) * 2);
            g2.setColor(new Color(148, 163, 184));
            g2.setStroke(new BasicStroke(4f));
            g2.drawOval(sheaveX - sheaveR, sheaveY - sheaveR,
                    sheaveR * 2, sheaveR * 2);
            g2.setColor(new Color(56, 189, 248, 90));
            g2.setStroke(new BasicStroke(7f));
            g2.drawArc(sheaveX - sheaveR + 4, sheaveY - sheaveR + 4,
                    (sheaveR - 4) * 2, (sheaveR - 4) * 2, 25, 130);
            g2.setColor(ACCENT_AMBER);
            g2.fillOval(sheaveX - 6, sheaveY - 6, 12, 12);
            g2.setColor(new Color(226, 232, 240));
            g2.setStroke(new BasicStroke(2.3f));
            for (int i = 0; i < 4; i++) {
                double a = motorAngleRad + i * Math.PI / 2.0;
                int ex = sheaveX + (int) Math.round(Math.cos(a) * 19);
                int ey = sheaveY + (int) Math.round(Math.sin(a) * 19);
                g2.drawLine(sheaveX, sheaveY, ex, ey);
            }

            // Karşı ağırlık ve kılavuz pabuçları.
            g2.setPaint(new GradientPaint(cwX, cwY, new Color(100, 116, 139),
                    cwX + cwW, cwY + cwH, new Color(30, 41, 59)));
            g2.fillRoundRect(cwX, cwY, cwW, cwH, 7, 7);
            g2.setColor(new Color(203, 213, 225));
            g2.setStroke(new BasicStroke(1.6f));
            g2.drawRoundRect(cwX, cwY, cwW, cwH, 7, 7);
            for (int i = 1; i <= 4; i++) {
                int py = cwY + i * cwH / 5;
                g2.setColor(new Color(15, 23, 42, 180));
                g2.drawLine(cwX + 6, py, cwX + cwW - 6, py);
                g2.setColor(new Color(148, 163, 184, 100));
                g2.drawLine(cwX + 7, py + 2, cwX + cwW - 7, py + 2);
            }
            g2.setColor(new Color(56, 189, 248));
            g2.fillRoundRect(cwX - 5, cwY + 18, 6, 18, 3, 3);
            g2.fillRoundRect(cwX - 5, cwY + cwH - 36, 6, 18, 3, 3);

            // Kabin şasesi ve gövdesi.
            g2.setColor(new Color(2, 6, 23, 150));
            g2.fillRoundRect(cabinX + 5, cabinY + 7, cabinW, cabinH, 10, 10);
            g2.setPaint(new GradientPaint(cabinX, cabinY, new Color(71, 85, 105),
                    cabinX + cabinW, cabinY + cabinH, new Color(15, 23, 42)));
            g2.fillRoundRect(cabinX, cabinY, cabinW, cabinH, 10, 10);
            g2.setColor(new Color(226, 232, 240));
            g2.setStroke(new BasicStroke(2.4f));
            g2.drawRoundRect(cabinX, cabinY, cabinW, cabinH, 10, 10);
            g2.setColor(new Color(56, 189, 248, 55));
            g2.fillRoundRect(cabinX + 9, cabinY + 10, cabinW - 18, cabinH - 20, 6, 6);
            g2.setColor(new Color(125, 211, 252, 185));
            g2.setStroke(new BasicStroke(1.4f));
            g2.drawRoundRect(cabinX + 9, cabinY + 10, cabinW - 18, cabinH - 20, 6, 6);

            // Cam kapılar ve orta birleşim çizgisi.
            int doorTop = cabinY + 30;
            int doorBottom = cabinY + cabinH - 12;
            int doorMid = cabinX + cabinW / 2;
            g2.setColor(new Color(7, 18, 34, 190));
            g2.fillRoundRect(cabinX + 17, doorTop, cabinW - 34, doorBottom - doorTop, 3, 3);
            g2.setColor(new Color(148, 163, 184, 190));
            g2.setStroke(new BasicStroke(1.2f));
            g2.drawRect(cabinX + 17, doorTop, cabinW - 34, doorBottom - doorTop);
            g2.drawLine(doorMid, doorTop, doorMid, doorBottom);
            g2.setColor(new Color(226, 232, 240, 115));
            g2.drawLine(doorMid - 2, doorTop + 5, doorMid - 2, doorBottom - 5);
            g2.drawLine(doorMid + 2, doorTop + 5, doorMid + 2, doorBottom - 5);

            // Askı kirişi ve ray pabuçları.
            g2.setColor(new Color(203, 213, 225));
            g2.setStroke(new BasicStroke(4f));
            g2.drawLine(cabinX + 8, cabinY + 5, cabinX + cabinW - 8, cabinY + 5);
            g2.setColor(new Color(148, 163, 184));
            g2.fillRoundRect(cabinX - 7, cabinY + 28, 9, 22, 3, 3);
            g2.fillRoundRect(cabinX - 7, cabinY + cabinH - 50, 9, 22, 3, 3);
            g2.fillRoundRect(cabinX + cabinW - 2, cabinY + 28, 9, 22, 3, 3);
            g2.fillRoundRect(cabinX + cabinW - 2, cabinY + cabinH - 50, 9, 22, 3, 3);

            // Kabin içindeki yaylı terazi ve balık.
            int fishCenterX = cabinX + cabinW / 2;
            int springTop = cabinY + 43;
            int springBottom = Math.min(cabinY + cabinH - 43,
                    springTop + 25 + (int) Math.round(springExtensionPx));
            drawCoilSpring(g2, fishCenterX, springTop, springBottom, 7, 18);
            int fishY = Math.min(cabinY + cabinH - 25, springBottom + 13);
            g2.setColor(new Color(203, 213, 225));
            g2.setStroke(new BasicStroke(1.5f));
            g2.drawLine(fishCenterX, springBottom, fishCenterX, fishY - 7);
            g2.setPaint(new GradientPaint(fishCenterX - 17, fishY - 8, new Color(251, 191, 36),
                    fishCenterX + 17, fishY + 8, new Color(217, 119, 6)));
            g2.fillOval(fishCenterX - 16, fishY - 8, 32, 16);
            g2.fill(new Polygon(new int[]{fishCenterX - 15, fishCenterX - 24, fishCenterX - 24},
                    new int[]{fishY, fishY - 7, fishY + 7}, 3));
            g2.setColor(new Color(255, 247, 237));
            g2.fillOval(fishCenterX + 7, fishY - 4, 4, 4);

            // Alt tamponlar ve hareket yönü göstergesi.
            int bufferY = shaftY + shaftH - 12;
            g2.setColor(new Color(148, 163, 184));
            g2.fillRoundRect(cabinX + 22, bufferY - 12, 18, 12, 4, 4);
            g2.fillRoundRect(cwX + 14, bufferY - 12, 18, 12, 4, 4);
            g2.setColor(ACCENT_AMBER);
            g2.drawLine(cabinX + 22, bufferY - 6, cabinX + 40, bufferY - 6);
            g2.drawLine(cwX + 14, bufferY - 6, cwX + 32, bufferY - 6);
            if (Math.abs(elevatorVelocity) > 0.08) {
                int arrowX = shaftX + shaftW - 7;
                int arrowY = cabinY + cabinH / 2;
                int direction = elevatorVelocity > 0 ? -1 : 1;
                g2.setColor(stateColor);
                g2.setStroke(new BasicStroke(2.5f));
                g2.drawLine(arrowX, arrowY - direction * 12, arrowX, arrowY + direction * 12);
                g2.drawLine(arrowX, arrowY - direction * 12, arrowX - 5, arrowY - direction * 5);
                g2.drawLine(arrowX, arrowY - direction * 12, arrowX + 5, arrowY - direction * 5);
            }

            // Anlık fiziksel değerler.
            int infoX = 395;
            g2.setColor(new Color(30, 41, 59, 170));
            g2.fillRoundRect(382, 70, 198, 300, 12, 12);
            g2.setColor(CARD_BORDER);
            g2.setStroke(new BasicStroke(1.2f));
            g2.drawRoundRect(382, 70, 198, 300, 12, 12);

            drawMetric(g2, "TERAZİ OKUMASI", String.format(Locale.US, "%.2f N", getScaleTension()),
                    infoX, 111, ACCENT_BLUE, 23);
            drawMetric(g2, "ETKİN YERÇEKİMİ", String.format(Locale.US, "%.3f m/s²", getEffectiveGravity()),
                    infoX, 190, ACCENT_GREEN, 18);
            drawMetric(g2, "İVME", String.format(Locale.US, "%+.2f m/s²", elevatorAccel),
                    infoX, 269, stateColor, 17);
            drawMetric(g2, "HIZ", String.format(Locale.US, "%+.2f m/s", elevatorVelocity),
                    infoX, 337, TEXT_PRIMARY, 17);

            g2.dispose();
        }

        private void drawMetric(Graphics2D g2, String label, String value, int x, int y,
                                Color valueColor, int valueSize) {
            g2.setFont(new Font("Monospaced", Font.BOLD, 11));
            g2.setColor(TEXT_MUTED);
            g2.drawString(label, x, y);
            g2.setFont(new Font("SansSerif", Font.BOLD, valueSize));
            g2.setColor(valueColor);
            g2.drawString(value, x, y + 29);
        }

        private void drawCoilSpring(Graphics2D g2, int cx, int y1, int y2, int coils, int width) {
            int span = Math.max(8, y2 - y1);
            g2.setColor(ACCENT_BLUE);
            g2.setStroke(new BasicStroke(2.2f));
            int prevX = cx;
            int prevY = y1;
            int steps = coils * 2;
            for (int i = 1; i <= steps; i++) {
                int ny = y1 + (i * span) / steps;
                int nx = (i == steps) ? cx : cx + ((i % 2 == 1) ? -width / 2 : width / 2);
                g2.drawLine(prevX, prevY, nx, ny);
                prevX = nx;
                prevY = ny;
            }
        }
    }

    private final class TelemetryCanvas extends JPanel {
        TelemetryCanvas() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();

            g2.setColor(CARD_BG);
            g2.fill(new RoundRectangle2D.Float(0, 0, w, h, 14, 14));
            g2.setColor(CARD_BORDER);
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 1f, h - 1f, 14, 14));

            double realWeight = fishMassKg * localGravity;
            double tension = getScaleTension();
            double appMass = localGravity > 0 ? tension / localGravity : 0.0;

            String formula;
            if (elevatorAccel > 0.05) {
                formula = "Yukarı İvmeli  |  T = m(g + a)";
            } else if (elevatorAccel < -0.05) {
                formula = "Aşağı İvmeli   |  T = m(g - a)";
            } else {
                formula = "Sabit / Durgun |  T = mg";
            }

            g2.setFont(new Font("SansSerif", Font.BOLD, 12));
            g2.setColor(ACCENT_AMBER);
            g2.drawString(formula, 18, 29);

            g2.setFont(new Font("Monospaced", Font.PLAIN, 12));
            g2.setColor(TEXT_PRIMARY);
            g2.drawString(String.format(Locale.US, "Yerel Yerçekimi (g) : %.5f m/s²", localGravity), 18, 62);
            g2.drawString(String.format(Locale.US, "Gerçek Ağırlık (mg): %.3f N", realWeight), 18, 89);
            g2.drawString(String.format(Locale.US, "Terazi Okuması (T) : %.3f N", tension), 18, 116);
            g2.drawString(String.format(Locale.US, "Görünür Kütle (T/g): %.3f kg", appMass), 18, 143);
            g2.setColor(TEXT_MUTED);
            g2.drawString(String.format(Locale.US, "Asansör Hızı (v)   : %+.2f m/s", elevatorVelocity), 18, 170);

            g2.dispose();
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            ElevatorFishSimulation app = new ElevatorFishSimulation();
            app.setVisible(true);
        });
    }
}
