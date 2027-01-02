package dev.lusecurity.hymini;

import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.*;
import java.nio.file.Files;
import java.security.*;
import java.security.spec.RSAPublicKeySpec;
import java.util.*;
import java.util.concurrent.*;
import static java.nio.charset.StandardCharsets.US_ASCII;

/** Disposable test peer on this machine. No Android hardware or saved keys needed. */
public final class AdbTest {
    private static final byte[] MESSAGE = "test authorization".getBytes(US_ASCII);
    private DataInputStream in;
    private DataOutputStream out;
    private PublicKey registered;

    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    private byte[] expect(String name, int first) throws Exception {
        check(in.readInt() == ByteBuffer.wrap(name.getBytes(US_ASCII)).getInt());
        check(Integer.reverseBytes(in.readInt()) == first);
        in.readInt();
        byte[] data = new byte[Integer.reverseBytes(in.readInt())];
        int sum = Integer.reverseBytes(in.readInt());
        check(in.readInt() == ~ByteBuffer.wrap(name.getBytes(US_ASCII)).getInt());
        in.readFully(data);
        for (byte b : data) sum -= b & 255;
        check(sum == 0);
        return data;
    }

    private void reply(String name, int first, int second, byte[] data) throws Exception {
        out.writeBytes(name);
        int sum = 0;
        for (byte b : data) sum += b & 255;
        for (int i : new int[]{first, second, data.length, sum}) out.writeInt(Integer.reverseBytes(i));
        out.writeInt(~ByteBuffer.wrap(name.getBytes(US_ASCII)).getInt());
        out.write(data);
    }

    private void simulate(ServerSocket listener, boolean first) throws Exception {
        try (Socket peer = listener.accept()) {
            peer.setSoTimeout(5000);
            peer.setTcpNoDelay(true);
            in = new DataInputStream(peer.getInputStream());
            out = new DataOutputStream(peer.getOutputStream());
            expect("CNXN", 0x01000000);
            byte[] token = MessageDigest.getInstance("SHA-1").digest(MESSAGE);
            reply("AUTH", 1, 0, token);
            byte[] signed = expect("AUTH", 2);
            if (first) {
                reply("AUTH", 1, 0, token);
                String encoded = new String(expect("AUTH", 3), US_ASCII).split(" ")[0];
                byte[] key = Base64.getDecoder().decode(encoded);
                check(key.length == 524 && key[0] == 64);
                byte[] modulus = new byte[256];
                for (int i = 0; i < 256; i++) modulus[i] = key[263-i];
                int exponent = ByteBuffer.wrap(key).order(ByteOrder.LITTLE_ENDIAN).getInt(520);
                registered = KeyFactory.getInstance("RSA").generatePublic(
                    new RSAPublicKeySpec(new BigInteger(1, modulus), BigInteger.valueOf(exponent)));
            }
            Signature verifier = Signature.getInstance("SHA1withRSA");
            verifier.initVerify(registered);
            verifier.update(MESSAGE);
            check(verifier.verify(signed));
            reply("CNXN", 0x01000000, 4096, "device::\0".getBytes(US_ASCII));
            int id = 1;
            transaction(id++, "echo HYMINI", true);
            for (int code : new int[]{3,4,19,20,21,22,23,26,82,85,86,87,88,89,90,187,83,111})
                transaction(id++, "input keyevent " + code + " && echo HYMINI", true);
            transaction(id++, "input keyevent 4 && echo HYMINI", false);
            expect("OPEN", id);
            reply("CLSE", 0, id++, new byte[0]);
            transaction(id++, "echo HYMINI", true);
            for (int i = 0; i < 5000; i++) {
                transaction(id, "input keyevent 19 && echo HYMINI", true);
                reply("CLSE", 76, id++, new byte[0]);
            }
            expect("OPEN", id);
            reply("OKAY", 76, id, new byte[0]);
            // Disconnect before the confirmation, after accepting the key.
        }
    }

    private void transaction(int id, String command, boolean success) throws Exception {
        check(new String(expect("OPEN", id), US_ASCII).equals("shell:" + command + "\0"));
        reply("OKAY", 76, id, new byte[0]);
        reply("WRTE", 76, id, (success ? "HYMINI\r\n" : "denied").getBytes(US_ASCII));
        expect("OKAY", id);
        reply("CLSE", 76, id, new byte[0]);
        // Delayed close of a retired stream must never fail the next OPEN.
        if (id == 2) reply("CLSE", 76, id, new byte[0]);
    }

    private void run() throws Exception {
        File dir = Files.createTempDirectory("adb-test").toFile();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        InetAddress address = InetAddress.getLoopbackAddress();
        try (ServerSocket listener = new ServerSocket(0, 1, address)) {
            listener.setSoTimeout(5000);
            for (boolean first : new boolean[]{true, false}) {
                Future<?> server = pool.submit(() -> { simulate(listener, first); return null; });
                try (AdbClient client = new AdbClient(new Socket() {
                    @Override public void connect(SocketAddress dest, int timeout) throws IOException {
                        super.connect(new InetSocketAddress(address, listener.getLocalPort()), timeout);
                    }
                })) {
                    boolean[] prompted = {false};
                    client.connect("192.168.1.10", listener.getLocalPort(), dir, () -> prompted[0] = true);
                    check(prompted[0] == first);
                    for (AdbClient.Button key : AdbClient.Button.values()) client.press(key);
                    try {
                        client.press(AdbClient.Button.BACK);
                        throw new AssertionError("Denied key reported as accepted");
                    } catch (IOException expected) {
                        check(expected.getMessage().contains("recusou"));
                    }
                    try {
                        client.press(AdbClient.Button.HOME);
                        throw new AssertionError("OPEN rejection lost");
                    } catch (AdbClient.Refused expected) { }
                    client.probe();
                    for (int i = 0; i < 5000; i++) client.press(AdbClient.Button.UP);
                    try {
                        client.press(AdbClient.Button.OK);
                        throw new AssertionError("Missing acknowledgement lost");
                    } catch (EOFException expected) { }
                } finally {
                    server.get(60, TimeUnit.SECONDS);
                }
            }
        } finally {
            pool.shutdownNow();
            Files.deleteIfExists(new File(dir, "controller.key").toPath());
            Files.delete(dir.toPath());
        }
        System.out.println("PASS: ADB registration, saved key, 18 buttons, 10000 simulated presses, denial, refusal and dropped ACK");
    }

    public static void main(String[] args) throws Exception { new AdbTest().run(); }
}
