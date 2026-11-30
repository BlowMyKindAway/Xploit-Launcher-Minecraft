package net.xploitlauncher.discord;

import lombok.extern.slf4j.Slf4j;
import net.xploitlauncher.util.OS;

import java.io.File;
import java.io.RandomAccessFile;
import java.net.ProtocolFamily;
import java.net.SocketAddress;
import java.net.StandardProtocolFamily;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.ByteChannel;
import java.nio.channels.FileChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
public class DiscordRPC {
    private static final String APPLICATION_ID = "450485984333660181"; // Registered "Minecraft" Discord App ID
    private static final AtomicBoolean running = new AtomicBoolean(false);
    private static final long startTime = System.currentTimeMillis() / 1000;

    private static volatile String currentDetails = "In Launcher";
    private static volatile String currentState = "XploitLauncher";
    private static volatile long currentStartTime = startTime;
    private static volatile ByteChannel currentChannel = null;

    public static void init() {
        if (running.compareAndSet(false, true)) {
            Thread thread = new Thread(DiscordRPC::runLoop, "DiscordRPC-Thread");
            thread.setDaemon(true);
            thread.start();
        }
    }

    public static void updatePresence(String details, String state) {
        currentDetails = details != null ? details : "In Launcher";
        currentState = state != null ? state : "XploitLauncher";
        currentStartTime = System.currentTimeMillis() / 1000;
        sendActivityQuietly();
    }

    public static void setPlaying(String version) {
        setPlaying(version, null);
    }

    public static void setPlaying(String version, String server) {
        String details = (version != null && !version.isEmpty())
                ? "Playing " + version + " via XploitLauncher"
                : "Playing Minecraft via XploitLauncher";
        String state = (server != null && !server.isEmpty())
                ? "Server: " + server
                : "XploitLauncher";
        updatePresence(details, state);
    }

    public static void setInLauncher() {
        updatePresence("In Launcher", "XploitLauncher");
    }

    private static void runLoop() {
        while (running.get()) {
            ByteChannel channel = null;
            try {
                channel = connectToDiscord();
                if (channel != null) {
                    currentChannel = channel;
                    log.info("Connected to Discord IPC!");
                    
                    // 1. Handshake
                    sendPacket(channel, 0, "{\"v\":1,\"client_id\":\"" + APPLICATION_ID + "\"}");
                    readPacket(channel); // Wait for READY response

                    // 2. Set Initial Activity
                    sendActivity(channel);

                    // 3. Heartbeat / Keep-alive loop
                    while (running.get() && channel.isOpen()) {
                        Thread.sleep(15000);
                        // Send ping or refresh activity
                        sendActivity(channel);
                    }
                }
            } catch (Exception e) {
                log.debug("Discord IPC connection lost or unavailable: {}", e.getMessage());
            } finally {
                currentChannel = null;
                if (channel != null) {
                    try {
                        channel.close();
                    } catch (Exception ignored) {
                    }
                }
            }

            // Retry after 10 seconds if disconnected
            try {
                Thread.sleep(10000);
            } catch (InterruptedException ignored) {
                break;
            }
        }
    }

    private static ByteChannel connectToDiscord() {
        if (OS.WINDOWS.isCurrent()) {
            for (int i = 0; i < 10; i++) {
                String pipePath = "\\\\.\\pipe\\discord-ipc-" + i;
                try {
                    File file = new File(pipePath);
                    if (file.exists()) {
                        RandomAccessFile raf = new RandomAccessFile(file, "rw");
                        return raf.getChannel();
                    }
                } catch (Exception ignored) {
                }
            }
        } else {
            // Linux / macOS Unix Domain Socket
            String[] possiblePaths = {
                    System.getenv("XDG_RUNTIME_DIR") != null ? System.getenv("XDG_RUNTIME_DIR") + "/discord-ipc-0" : null,
                    System.getenv("TMPDIR") != null ? System.getenv("TMPDIR") + "/discord-ipc-0" : null,
                    "/tmp/discord-ipc-0"
            };
            for (String p : possiblePaths) {
                if (p != null && new File(p).exists()) {
                    try {
                        ProtocolFamily unixFamily = StandardProtocolFamily.valueOf("UNIX");
                        Class<?> unixAddrClass = Class.forName("java.net.UnixDomainSocketAddress");
                        SocketAddress addr = (SocketAddress) unixAddrClass.getMethod("of", String.class).invoke(null, p);
                        SocketChannel sc = (SocketChannel) SocketChannel.class.getMethod("open", ProtocolFamily.class)
                                .invoke(null, unixFamily);
                        sc.connect(addr);
                        return sc;
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return null;
    }

    private static void sendActivityQuietly() {
        ByteChannel ch = currentChannel;
        if (ch != null && ch.isOpen()) {
            try {
                sendActivity(ch);
            } catch (Exception ignored) {
            }
        }
    }

    private static long getCurrentPid() {
        try {
            String name = java.lang.management.ManagementFactory.getRuntimeMXBean().getName();
            int at = name.indexOf('@');
            if (at > 0) {
                return Long.parseLong(name.substring(0, at));
            }
        } catch (Exception ignored) {
        }
        return 0L;
    }

    private static void sendActivity(ByteChannel channel) throws Exception {
        String json = "{"
                + "\"cmd\":\"SET_ACTIVITY\","
                + "\"args\":{"
                + "\"pid\":" + getCurrentPid() + ","
                + "\"activity\":{"
                + "\"state\":\"" + escapeJson(currentState) + "\","
                + "\"details\":\"" + escapeJson(currentDetails) + "\","
                + "\"timestamps\":{\"start\":" + currentStartTime + "},"
                + "\"assets\":{"
                + "\"large_image\":\"minecraft\","
                + "\"large_text\":\"XploitLauncher - Powered by XploitHUB\""
                + "},"
                + "\"buttons\":["
                + "{\"label\":\"Join Discord\",\"url\":\"https://discord.gg/AVFfV8fXAN\"}"
                + "]"
                + "}"
                + "},"
                + "\"nonce\":\"" + System.nanoTime() + "\""
                + "}";
        sendPacket(channel, 1, json);
    }

    private static void sendPacket(ByteChannel channel, int opcode, String json) throws Exception {
        byte[] payload = json.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buf = ByteBuffer.allocate(8 + payload.length);
        buf.order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(opcode);
        buf.putInt(payload.length);
        buf.put(payload);
        buf.flip();

        while (buf.hasRemaining()) {
            channel.write(buf);
        }
    }

    private static String readPacket(ByteChannel channel) throws Exception {
        ByteBuffer header = ByteBuffer.allocate(8);
        header.order(ByteOrder.LITTLE_ENDIAN);
        while (header.hasRemaining()) {
            if (channel.read(header) < 0) {
                throw new java.io.EOFException("Discord pipe closed");
            }
        }
        header.flip();
        int opcode = header.getInt();
        int length = header.getInt();

        ByteBuffer body = ByteBuffer.allocate(length);
        while (body.hasRemaining()) {
            if (channel.read(body) < 0) {
                throw new java.io.EOFException("Discord pipe closed reading body");
            }
        }
        body.flip();
        return new String(body.array(), StandardCharsets.UTF_8);
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", "");
    }
}
