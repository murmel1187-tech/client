package dev.sinus.installer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.nio.file.Path;

public final class Main {

    private static final Color BG = new Color(0x0D0D0D);
    private static final Color ALT = new Color(0x141414);
    private static final Color BORDER = new Color(0x3A3A3A);
    private static final Color GREY = new Color(0xA0A0A0);

    private Main() {
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
            // Standard-Look nutzen
        }
        SwingUtilities.invokeLater(Main::show);
    }

    private static final class Logo extends JComponent {
        Logo() {
            setPreferredSize(new Dimension(360, 70));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

            double width = getWidth();
            double height = getHeight();
            double amplitude = height * 0.32;
            double centerY = height / 2.0;
            double left = width * 0.2;
            double right = width * 0.8;

            Path2D path = new Path2D.Double();
            for (int i = 0; i <= 200; i++) {
                double t = i / 200.0;
                double x = left + (right - left) * t;
                double y = centerY - Math.sin(t * Math.PI * 4) * amplitude;
                if (i == 0) {
                    path.moveTo(x, y);
                } else {
                    path.lineTo(x, y);
                }
            }
            g2.draw(path);
            g2.dispose();
        }
    }

    private static JLabel label(String text, float size, int style, Color color) {
        JLabel label = new JLabel(text, JLabel.CENTER);
        label.setFont(label.getFont().deriveFont(style, size));
        label.setForeground(color);
        return label;
    }

    private static void show() {
        JFrame frame = new JFrame("Sinus Client Installer");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setResizable(false);

        JPanel content = new JPanel(new GridBagLayout());
        content.setBackground(BG);
        content.setBorder(BorderFactory.createEmptyBorder(28, 32, 28, 32));
        frame.setContentPane(content);

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.weightx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(0, 0, 0, 0);

        int row = 0;

        gbc.gridy = row++;
        content.add(new Logo(), gbc);

        gbc.gridy = row++;
        content.add(label("Sinus Client", 26f, Font.BOLD, Color.WHITE), gbc);

        gbc.gridy = row++;
        gbc.insets = new Insets(4, 0, 24, 0);
        content.add(label("Minecraft " + Installer.MC_VERSION + "  ·  Fabric", 13f, Font.PLAIN, GREY), gbc);

        gbc.insets = new Insets(0, 0, 6, 0);
        gbc.gridy = row++;
        JLabel pathLabel = new JLabel("Minecraft-Ordner");
        pathLabel.setForeground(GREY);
        content.add(pathLabel, gbc);

        JTextField pathField = new JTextField(Installer.defaultMinecraftDir().toString());
        pathField.setBackground(ALT);
        pathField.setForeground(Color.WHITE);
        pathField.setCaretColor(Color.WHITE);
        pathField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), BorderFactory.createEmptyBorder(8, 10, 8, 10)));

        JButton browse = new JButton("...");
        styleSecondary(browse);
        browse.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser(pathField.getText());
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            if (chooser.showOpenDialog(frame) == JFileChooser.APPROVE_OPTION) {
                pathField.setText(chooser.getSelectedFile().getAbsolutePath());
            }
        });

        JPanel pathRow = new JPanel(new BorderLayout(8, 0));
        pathRow.setOpaque(false);
        pathRow.add(pathField, BorderLayout.CENTER);
        pathRow.add(browse, BorderLayout.EAST);

        gbc.gridy = row++;
        gbc.insets = new Insets(0, 0, 20, 0);
        content.add(pathRow, gbc);

        JProgressBar bar = new JProgressBar(0, 100);
        bar.setForeground(Color.WHITE);
        bar.setBackground(ALT);
        bar.setBorder(BorderFactory.createLineBorder(BORDER));
        bar.setPreferredSize(new Dimension(360, 8));
        gbc.gridy = row++;
        gbc.insets = new Insets(0, 0, 12, 0);
        content.add(bar, gbc);

        JTextArea status = new JTextArea("Bereit.", 3, 30);
        status.setEditable(false);
        status.setLineWrap(true);
        status.setWrapStyleWord(true);
        status.setOpaque(false);
        status.setForeground(GREY);
        status.setBorder(null);
        gbc.gridy = row++;
        gbc.insets = new Insets(0, 0, 20, 0);
        content.add(status, gbc);

        JButton install = new JButton("Installieren");
        install.setBackground(Color.WHITE);
        install.setForeground(BG);
        install.setFocusPainted(false);
        install.setFont(install.getFont().deriveFont(Font.BOLD, 14f));
        install.setBorder(BorderFactory.createEmptyBorder(12, 24, 12, 24));
        gbc.gridy = row;
        gbc.insets = new Insets(0, 0, 0, 0);
        content.add(install, gbc);

        install.addActionListener(e -> {
            install.setEnabled(false);
            bar.setValue(0);
            Path mcDir = Path.of(pathField.getText().trim());

            Thread worker = new Thread(() -> {
                try {
                    new Installer().install(mcDir, new Installer.Listener() {
                        @Override
                        public void status(String text) {
                            SwingUtilities.invokeLater(() -> status.setText(text));
                        }

                        @Override
                        public void progress(int percent) {
                            SwingUtilities.invokeLater(() -> bar.setValue(percent));
                        }
                    });
                } catch (Exception ex) {
                    String message = ex.getMessage() == null ? ex.toString() : ex.getMessage();
                    SwingUtilities.invokeLater(() -> status.setText("Fehler: " + message));
                } finally {
                    SwingUtilities.invokeLater(() -> install.setEnabled(true));
                }
            }, "Sinus-Installer");
            worker.setDaemon(true);
            worker.start();
        });

        frame.pack();
        frame.setSize(Math.max(frame.getWidth(), 440), frame.getHeight());
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    private static void styleSecondary(JButton button) {
        button.setBackground(ALT);
        button.setForeground(Color.WHITE);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), BorderFactory.createEmptyBorder(8, 14, 8, 14)));
    }
}
