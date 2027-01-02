package dev.lusecurity.hymini;

import java.io.*;
import java.net.*;
import java.nio.*;
import java.security.GeneralSecurityException;
import static java.nio.charset.StandardCharsets.US_ASCII;

/** Single worker, one stream at a time. Late frames from retired streams never belong to the current key. */
final class AdbClient implements Closeable {
    private final Socket socket;

    AdbClient() { this(new Socket()); }
    AdbClient(Socket socket) { this.socket = socket; }

    private DataInputStream input;
    private OutputStream output;
    private int sequence;
    private static final byte[] EMPTY = new byte[0];

    enum Button {
        HOME(3), BACK(4), UP(19), DOWN(20), LEFT(21), RIGHT(22), OK(23),
        POWER(26), MENU(82), PLAY(85), STOP(86), NEXT(87), PREV(88),
        REW(89), FF(90), RECENT(187), NOTICE(83), ESC(111);
        final int code;
        Button(int code) { this.code = code; }
    }

    void connect(String host, int port, File directory, Runnable prompt)
            throws IOException, GeneralSecurityException {
        InetAddress address = InetAddress.getByName(host);
        if (!address.isSiteLocalAddress() && !address.isLinkLocalAddress())
            throw new IOException("Use o endereço local do projetor");
        socket.connect(new InetSocketAddress(address, port), 3500);
        socket.setTcpNoDelay(true);
        socket.setKeepAlive(true);
        socket.setSoTimeout(6000);
        input = new DataInputStream(socket.getInputStream());
        output = socket.getOutputStream();
        send("CNXN", 0x01000000, 4096, "host::\0".getBytes(US_ASCII));
        Packet reply = receive();
        if (reply.token()) {
            AdbIdentity identity = AdbIdentity.load(directory);
            send("AUTH", 2, 0, identity.sign(reply.data));
            reply = receive();
            if (reply.token()) {
                send("AUTH", 3, 0, identity.registration());
                prompt.run();
                socket.setSoTimeout(45000);
                reply = receive();
            }
        }
        if (reply.is("STLS")) throw new IOException("Esta porta exige pareamento ADB por TLS");
        if (!reply.is("CNXN")) throw new IOException("ADB não autorizado pelo projetor");
        socket.setSoTimeout(5500);
        execute("echo HYMINI");
    }

    static final class Refused extends IOException {
        Refused() { super("Abertura do canal recusada"); }
    }

    static final class Rejected extends IOException {
        Rejected() { super("O Android recusou o comando"); }
    }

    // Called on demand after idle time. A failed probe has no key side effects.
    void probe() throws IOException {
        socket.setSoTimeout(2000);
        try {
            execute("echo HYMINI");
        } finally {
            socket.setSoTimeout(5500);
        }
    }

    private Packet next(int local) throws IOException {
        for (int count = 0; count < 16; count++) {
            Packet packet = receive();
            if (packet.second == local) return packet;
            if (packet.second > 0 && packet.second < local &&
                    (packet.is("CLSE") || packet.is("OKAY") || packet.is("WRTE"))) continue;
            throw new IOException("Canal ADB inesperado");
        }
        throw new IOException("Excesso de respostas antigas");
    }

    void selectInput(String component) throws IOException {
        if (component == null || component.length() > 240 ||
                !component.matches("[A-Za-z][A-Za-z0-9_.]*/[.A-Za-z_][.A-Za-z0-9_]*"))
            throw new IOException("Teclado inválido");
        execute("ime set " + component + " && echo HYMINI");
    }

    void press(Button key) throws IOException {
        execute("input keyevent " + key.code + " && echo HYMINI");
    }

    private void execute(String command) throws IOException {
        int local = ++sequence;
        send("OPEN", local, 0, ("shell:" + command + "\0").getBytes(US_ASCII));
        Packet ready = next(local);
        if (ready.is("CLSE") && ready.first == 0) throw new Refused();
        if (!ready.is("OKAY") || ready.second != local || ready.first == 0)
            throw new IOException("Abertura ADB sem confirmação");
        int remote = ready.first;
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < 32; i++) {
            Packet packet = next(local);
            if (packet.first != remote || packet.second != local) break;
            if (packet.is("CLSE")) {
                // CLSE is terminal. Replying here can produce a stale close on some peers.
                if (result.toString().trim().endsWith("HYMINI")) return;
                throw new Rejected();
            }
            if (!packet.is("WRTE")) break;
            result.append(new String(packet.data, US_ASCII));
            send("OKAY", local, remote, EMPTY);
        }
        throw new IOException("Resposta ADB inesperada");
    }

    private static int checksum(byte[] bytes) {
        int sum = 0;
        for (byte value : bytes) sum += value & 255;
        return sum;
    }

    private void send(String name, int first, int second, byte[] bytes) throws IOException {
        ByteBuffer header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        header.put(name.getBytes(US_ASCII)).putInt(first).putInt(second)
              .putInt(bytes.length).putInt(checksum(bytes)).putInt(~header.getInt(0));
        output.write(header.array());
        output.write(bytes);
        output.flush();
    }

    private Packet receive() throws IOException {
        byte[] bytes = new byte[24];
        input.readFully(bytes);
        ByteBuffer header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int size = header.getInt(12);
        if (size < 0 || size > 4096 || header.getInt(20) != ~header.getInt(0))
            throw new IOException("Porta incompatível com Internet ADB");
        byte[] data = new byte[size];
        input.readFully(data);
        if (header.getInt(16) != checksum(data)) throw new IOException("Pacote ADB inválido");
        return new Packet(new String(bytes, 0, 4, US_ASCII), header.getInt(4), header.getInt(8), data);
    }

    private static final class Packet {
        final String name;
        final int first, second;
        final byte[] data;

        Packet(String name, int first, int second, byte[] data) {
            this.name = name;
            this.first = first;
            this.second = second;
            this.data = data;
        }

        boolean is(String expected) { return name.equals(expected); }
        boolean token() { return is("AUTH") && first == 1 && data.length == 20; }
    }

    @Override public void close() {
        try { socket.close(); } catch (IOException ignored) { }
    }
}
