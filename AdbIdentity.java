package dev.lusecurity.hymini;

import java.io.*;
import java.math.BigInteger;
import java.nio.*;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.*;
import java.util.Base64;
import static java.nio.charset.StandardCharsets.US_ASCII;

/** Per-phone ADB identity. The private file belongs in getNoBackupFilesDir(). */
final class AdbIdentity {
    private final PrivateKey secret;
    private final RSAPublicKey key;

    private AdbIdentity(KeyPair pair) {
        secret = pair.getPrivate();
        key = (RSAPublicKey) pair.getPublic();
    }

    static synchronized AdbIdentity load(File directory) throws IOException, GeneralSecurityException {
        File file = new File(directory, "controller.key");
        KeyFactory rsa = KeyFactory.getInstance("RSA");
        if (file.exists()) {
            try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
                PublicKey pub = rsa.generatePublic(new X509EncodedKeySpec(read(in)));
                PrivateKey priv = rsa.generatePrivate(new PKCS8EncodedKeySpec(read(in)));
                return new AdbIdentity(new KeyPair(pub, priv));
            }
        }
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        File temp = File.createTempFile("adb", ".tmp", directory);
        try {
            try (DataOutputStream out = new DataOutputStream(new FileOutputStream(temp))) {
                write(out, pair.getPublic());
                write(out, pair.getPrivate());
            }
            if (!temp.renameTo(file)) throw new IOException("Erro ao salvar a chave local");
        } finally {
            temp.delete();
        }
        return new AdbIdentity(pair);
    }

    private static void write(DataOutputStream out, Key key) throws IOException {
        byte[] bytes = key.getEncoded();
        out.writeShort(bytes.length);
        out.write(bytes);
    }

    private static byte[] read(DataInputStream in) throws IOException {
        byte[] bytes = new byte[in.readUnsignedShort()];
        in.readFully(bytes);
        return bytes;
    }

    // adbd supplies the digest itself. A second hash would invalidate the signature.
    byte[] sign(byte[] token) throws GeneralSecurityException {
        if (token.length != 20) throw new SignatureException();
        Signature signer = Signature.getInstance("NONEwithRSA");
        signer.initSign(secret);
        signer.update(new byte[]{48,33,48,9,6,5,43,14,3,2,26,5,0,4,20});
        signer.update(token);
        return signer.sign();
    }

    // Android's legacy RSA public key wire format (64 little-endian words).
    byte[] registration() {
        BigInteger n = key.getModulus();
        ByteBuffer data = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        data.putInt(64).putInt(-n.modInverse(BigInteger.ONE.shiftLeft(32)).intValue());
        putWords(data, n);
        putWords(data, BigInteger.ONE.shiftLeft(4096).mod(n));
        data.putInt(key.getPublicExponent().intValue());
        String encoded = Base64.getEncoder().encodeToString(data.array());
        return (encoded + " HYMini@Android\0").getBytes(US_ASCII);
    }

    private static void putWords(ByteBuffer data, BigInteger number) {
        for (int i = 0; i < 64; i++) data.putInt(number.shiftRight(i * 32).intValue());
    }
}
