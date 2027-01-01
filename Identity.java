package dev.lusecurity.hymini;
import java.net.InetAddress;
import java.io.*;
import java.security.*;
import java.security.cert.*;
import java.security.spec.*;
import javax.net.ssl.*;
import javax.security.auth.x500.X500Principal;
import java.nio.file.*;
import java.math.BigInteger;

// A private, per-install TLS identity. No shared server key in the APK.
final class Identity {
 final SSLContext context;
 final String fingerprint;

 Identity(File dir)throws Exception {
  File file=new File(dir,"local-v2.bin");
  if(!file.exists())create(file);
  PrivateKey key;
  X509Certificate certificate;
  try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
   byte[] bytes=new byte[in.readUnsignedShort()];in.readFully(bytes);
   key=KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(bytes));
   java.util.Arrays.fill(bytes,(byte)0);
   certificate=(X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(in);
  }
  certificate.verify(certificate.getPublicKey());
  fingerprint=Link.pin(certificate);
  KeyStore keys=KeyStore.getInstance(KeyStore.getDefaultType());
  keys.load(null,null);
  char[] password=java.util.UUID.randomUUID().toString().toCharArray();
  keys.setKeyEntry("mini",key,password,new X509Certificate[]{certificate});
  KeyManagerFactory factory=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
  factory.init(keys,password);
  context=SSLContext.getInstance("TLS");
  context.init(factory.getKeyManagers(),null,null);
 }
 // DER containers for a self-signed X.509 certificate. JCA generates the key and signature.
 private static byte[] der(int tag,byte[]... items)throws IOException{
  ByteArrayOutputStream buffer=new ByteArrayOutputStream();
  DataOutputStream out=new DataOutputStream(buffer);
  int size=0;for(byte[] b:items)size+=b.length;
  out.writeByte(tag);
  if(size<128)out.writeByte(size);
  else if(size<256){out.writeByte(129);out.writeByte(size);}
  else{out.writeByte(130);out.writeShort(size);}
  for(byte[] b:items)out.write(b);
  return buffer.toByteArray();
 }
 private static void create(File file)throws Exception{
  KeyPairGenerator generator=KeyPairGenerator.getInstance("EC");
  generator.initialize(new ECGenParameterSpec("secp256r1"));
  KeyPair pair=generator.generateKeyPair();
  byte[] name=new X500Principal("CN=HY Mini").getEncoded();
  byte[] alg=der(48,der(6,new byte[]{42,(byte)134,72,(byte)206,61,4,3,2}));
  byte[] dates=der(48,der(23,"200101000000Z".getBytes("US-ASCII")),der(24,"20600101000000Z".getBytes("US-ASCII")));
  byte[] serial=new BigInteger(127,new SecureRandom()).setBit(126).toByteArray();
  byte[] tbs=der(48,der(160,der(2,new byte[]{2})),der(2,serial),alg,name,dates,name,pair.getPublic().getEncoded());
  Signature signer=Signature.getInstance("SHA256withECDSA");
  signer.initSign(pair.getPrivate());signer.update(tbs);
  byte[] certificate=der(48,tbs,alg,der(3,new byte[]{0},signer.sign()));
  File tmp=File.createTempFile("newid",".tmp",file.getParentFile());
  try{
   try(DataOutputStream out=new DataOutputStream(new FileOutputStream(tmp))){
    byte[] bytes=pair.getPrivate().getEncoded();
    out.writeShort(bytes.length);out.write(bytes);out.write(certificate);
   }
   Files.move(tmp.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE);
  }finally{tmp.delete();}
 }
 SSLServerSocket open(InetAddress bind,int port)throws IOException{
  SSLServerSocket s=(SSLServerSocket)context.getServerSocketFactory().createServerSocket();
  s.setReuseAddress(true);
  s.setEnabledProtocols(Link.protocols(s.getSupportedProtocols(),false));
  s.bind(new java.net.InetSocketAddress(bind,port));
  return s;
 }
}
