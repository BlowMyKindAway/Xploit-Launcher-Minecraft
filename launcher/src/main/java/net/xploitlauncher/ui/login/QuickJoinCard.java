package net.xploitlauncher.ui.login;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import lombok.extern.slf4j.Slf4j;
import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.minecraft.Server;
import net.xploitlauncher.ui.alert.Alert;
import net.xploitlauncher.ui.center.CenterPanel;
import net.xploitlauncher.ui.scenes.DefaultScene;
import net.xploitlauncher.util.SwingUtil;
import net.xploitlauncher.util.async.AsyncThread;

import javax.swing.*;
import java.awt.*;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

@Slf4j
public class QuickJoinCard extends CenterPanel {
    private static final String SETTINGS_KEY = "gui.quickjoin.server";
    private static final String DEFAULT_SERVER = "play.hypixel.net";

    private final DefaultScene scene;
    private final JLabel titleLabel;
    private final JLabel statusLabel;
    private final JButton joinButton;
    private final JButton editButton;
    private final JButton refreshButton;
    private volatile boolean pinging = false;

    public QuickJoinCard(DefaultScene scene) {
        super(smallSquareNoTopInsets);
        this.scene = scene;
        setLayout(new BorderLayout(SwingUtil.magnify(6), SwingUtil.magnify(4)));
        setBorder(BorderFactory.createEmptyBorder(
                SwingUtil.magnify(8), SwingUtil.magnify(12),
                SwingUtil.magnify(8), SwingUtil.magnify(12)
        ));

        JPanel topRow = new JPanel(new BorderLayout(4, 0));
        topRow.setOpaque(false);

        titleLabel = new JLabel();
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 12.5f));
        titleLabel.setForeground(new Color(240, 242, 246));

        JPanel miniActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        miniActions.setOpaque(false);

        refreshButton = createMiniButton("Ping", "Refresh server status");
        refreshButton.addActionListener(e -> pingServer());

        editButton = createMiniButton("Edit", "Change favourite server");
        editButton.addActionListener(e -> promptServerChange());

        miniActions.add(refreshButton);
        miniActions.add(editButton);

        topRow.add(titleLabel, BorderLayout.CENTER);
        topRow.add(miniActions, BorderLayout.EAST);

        statusLabel = new JLabel("Checking...");
        statusLabel.setFont(statusLabel.getFont().deriveFont(11.5f));
        statusLabel.setForeground(new Color(156, 163, 175));

        joinButton = new JButton("Launch & Join");
        joinButton.setFocusable(false);
        joinButton.setFont(joinButton.getFont().deriveFont(Font.BOLD, 12f));
        joinButton.setPreferredSize(new Dimension(0, SwingUtil.magnify(28)));
        joinButton.addActionListener(e -> launchAndJoin());

        JPanel infoCol = new JPanel(new GridLayout(2, 1, 0, 3));
        infoCol.setOpaque(false);
        infoCol.add(topRow);
        infoCol.add(statusLabel);

        add(infoCol, BorderLayout.CENTER);
        add(joinButton, BorderLayout.SOUTH);

        updateTitle();
        pingServer();
    }

    private JButton createMiniButton(String text, String tooltip) {
        JButton btn = new JButton(text);
        btn.setFocusable(false);
        btn.setToolTipText(tooltip);
        btn.setMargin(new Insets(1, 5, 1, 5));
        btn.setFont(btn.getFont().deriveFont(11f));
        return btn;
    }

    public String getServerAddress() {
        String saved = XploitLauncher.getInstance().getSettings().get(SETTINGS_KEY);
        return (saved != null && !saved.trim().isEmpty()) ? saved.trim() : DEFAULT_SERVER;
    }

    private void updateTitle() {
        titleLabel.setText("Quick Join: " + getServerAddress());
    }

    private void promptServerChange() {
        String current = getServerAddress();
        Object result = JOptionPane.showInputDialog(
                this,
                "Enter Minecraft server IP (e.g. play.hypixel.net or ip:port):",
                "Quick Join Server",
                JOptionPane.PLAIN_MESSAGE,
                null,
                null,
                current
        );
        if (result != null) {
            String input = result.toString().trim();
            if (!input.isEmpty()) {
                XploitLauncher.getInstance().getSettings().set(SETTINGS_KEY, input, true);
                updateTitle();
                pingServer();
            }
        }
    }

    private void launchAndJoin() {
        String raw = getServerAddress();
        try {
            Server server = parseServer(raw);
            scene.loginForm.startLauncher(server, 0);
        } catch (Exception ex) {
            log.warn("Invalid Quick-Join server address: {}", raw, ex);
            Alert.showError("Quick Join", "Invalid server address: " + raw);
        }
    }

    private static Server parseServer(String raw) {
        String host = raw.trim();
        int port = Server.DEFAULT_PORT;
        int colon = host.lastIndexOf(':');
        if (colon > 0 && !host.endsWith("]")) {
            port = Integer.parseInt(host.substring(colon + 1));
            host = host.substring(0, colon);
        }
        return new Server(host, host, port);
    }

    public void pingServer() {
        if (pinging) {
            return;
        }
        pinging = true;
        final String raw = getServerAddress();
        SwingUtilities.invokeLater(() -> {
            statusLabel.setForeground(new Color(156, 163, 175));
            statusLabel.setText("Pinging " + raw + "...");
        });

        AsyncThread.execute(() -> {
            try {
                Server server = parseServer(raw);
                PingResult result = queryMinecraftServer(server.getAddress(), server.getPort());
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setForeground(new Color(110, 231, 183));
                    statusLabel.setText(String.format("Online  •  %d/%d players  •  %dms",
                            result.online, result.max, result.latencyMs));
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setForeground(new Color(248, 113, 113));
                    statusLabel.setText("Offline / Unreachable");
                });
            } finally {
                pinging = false;
            }
        });
    }

    private static PingResult queryMinecraftServer(String host, int port) throws IOException {
        long start = System.currentTimeMillis();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 3000);
            socket.setSoTimeout(3000);

            DataOutputStream out = new DataOutputStream(socket.getOutputStream());
            DataInputStream in = new DataInputStream(socket.getInputStream());

            // Handshake packet (0x00)
            ByteArrayOutputStream handshakeBytes = new ByteArrayOutputStream();
            DataOutputStream handshake = new DataOutputStream(handshakeBytes);
            handshake.writeByte(0x00);
            writeVarInt(handshake, 767); // 1.21+ protocol version
            writeString(handshake, host);
            handshake.writeShort(port);
            writeVarInt(handshake, 1); // Next state: status

            writeVarInt(out, handshakeBytes.size());
            out.write(handshakeBytes.toByteArray());

            // Status request packet (0x00)
            writeVarInt(out, 1);
            out.writeByte(0x00);
            out.flush();

            readVarInt(in); // packet length
            int packetId = readVarInt(in);
            if (packetId != 0x00) {
                throw new IOException("Unexpected SLP packet id: " + packetId);
            }
            int jsonLength = readVarInt(in);
            byte[] jsonData = new byte[jsonLength];
            in.readFully(jsonData);
            long latency = System.currentTimeMillis() - start;

            JsonObject root = JsonParser.parseString(new String(jsonData, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject players = root.getAsJsonObject("players");
            int online = players != null && players.has("online") ? players.get("online").getAsInt() : 0;
            int max = players != null && players.has("max") ? players.get("max").getAsInt() : 0;
            return new PingResult(online, max, latency);
        }
    }

    private static void writeVarInt(DataOutputStream out, int value) throws IOException {
        while ((value & ~0x7F) != 0) {
            out.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte(value);
    }

    private static int readVarInt(DataInputStream in) throws IOException {
        int numRead = 0;
        int result = 0;
        byte read;
        do {
            read = in.readByte();
            int value = (read & 0x7F);
            result |= (value << (7 * numRead));
            numRead++;
            if (numRead > 5) {
                throw new IOException("VarInt too big");
            }
        } while ((read & 0x80) != 0);
        return result;
    }

    private static void writeString(DataOutputStream out, String str) throws IOException {
        byte[] bytes = str.getBytes(StandardCharsets.UTF_8);
        writeVarInt(out, bytes.length);
        out.write(bytes);
    }

    private static class PingResult {
        final int online;
        final int max;
        final long latencyMs;

        PingResult(int online, int max, long latencyMs) {
            this.online = online;
            this.max = max;
            this.latencyMs = latencyMs;
        }
    }
}
