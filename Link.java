package dev.lusecurity.hymini;
import android.security.keystore.*;
import java.security.*;
import java.security.cert.X509Certificate;
import javax.net.ssl.*;
import java.net.*;
import java.io.*;
import java.util.*;
class Link {
 static final int PORT=39184;
 static String hex(byte[] data){
  StringBuilder s=new StringBuilder();
  for(byte b:data)s.append(String.format(Locale.US,"%02X",b&255));
  return s.toString();
 }
 static String pin(X509Certificate c)throws Exception{
  return hex(MessageDigest.getInstance("SHA-256").digest(c.getEncoded()));
 }
 static SSLServerSocket server()throws Exception{
  KeyStore k=KeyStore.getInstance("AndroidKeyStore");k.load(null);
  String a="hymini";
  if(!k.containsAlias(a)){
   KeyPairGenerator g=KeyPairGenerator.getInstance("RSA","AndroidKeyStore");
   g.initialize(new KeyGenParameterSpec.Builder(a,KeyProperties.PURPOSE_SIGN|KeyProperties.PURPOSE_VERIFY)
    .setKeySize(2048).setDigests("NONE","SHA-256","SHA-384","SHA-512")
    .setSignaturePaddings("PKCS1","PSS").build());
   g.generateKeyPair();
  }
  X509Certificate cert=(X509Certificate)k.getCertificate(a);
  PrivateKey key=(PrivateKey)k.getKey(a,null);
  Hub.id=pin(cert);
  SSLContext ctx=SSLContext.getInstance("TLS");
  ctx.init(new KeyManager[]{new X509ExtendedKeyManager(){
   public String[] getClientAliases(String t,Principal[] p){return null;}
   public String chooseClientAlias(String[] t,Principal[] p,Socket s){return null;}
   public String[] getServerAliases(String t,Principal[] p){return "RSA".equals(t)?new String[]{a}:null;}
   public String chooseServerAlias(String t,Principal[] p,Socket s){return "RSA".equals(t)?a:null;}
   public String chooseEngineServerAlias(String t,Principal[] p,SSLEngine e){return chooseServerAlias(t,p,null);}
   public X509Certificate[] getCertificateChain(String name){return new X509Certificate[]{cert};}
   public PrivateKey getPrivateKey(String name){return key;}
  }},null,null);
  SSLServerSocket ss=(SSLServerSocket)ctx.getServerSocketFactory().createServerSocket(PORT);
  ss.setEnabledProtocols(new String[]{"TLSv1.2"});
  ss.setEnabledCipherSuites(new String[]{"TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256"});
  return ss;
 }
 static String request(String ip,String expected,String auth,String op)throws Exception{
  SSLContext ctx=SSLContext.getInstance("TLS");
  ctx.init(null,new TrustManager[]{new X509TrustManager(){
   public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
   public void checkClientTrusted(X509Certificate[] c,String s)throws java.security.cert.CertificateException{throw new java.security.cert.CertificateException();}
   public void checkServerTrusted(X509Certificate[] c,String s)throws java.security.cert.CertificateException{
    try{if(expected.equals(pin(c[0])))return;}catch(Exception ignored){}
    throw new java.security.cert.CertificateException();
   }
  }},null);
  try(SSLSocket s=(SSLSocket)ctx.getSocketFactory().createSocket()){
   s.connect(new InetSocketAddress(ip,PORT),1800);s.setSoTimeout(3500);
   s.setEnabledProtocols(new String[]{"TLSv1.2"});s.startHandshake();
   DataOutputStream out=new DataOutputStream(s.getOutputStream());
   out.writeUTF(auth);out.writeUTF(op);out.flush();
   return new DataInputStream(s.getInputStream()).readUTF();
  }
 }
 static List<InterfaceAddress> lanes()throws Exception{
  List<InterfaceAddress> list=new ArrayList<>();
  for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces()))
   for(InterfaceAddress a:n.getInterfaceAddresses())if(a.getBroadcast()!=null && a.getAddress().isSiteLocalAddress())list.add(a);
  return list;
 }
 static String[] find(String saved,String manual)throws Exception{
  try(DatagramSocket d=new DatagramSocket()){
   d.setBroadcast(true);d.setSoTimeout(400);
   Set<InetAddress> dest=new HashSet<>();
   if(manual.isEmpty()){
    dest.add(InetAddress.getByName("255.255.255.255"));
    for(InterfaceAddress a:lanes())dest.add(a.getBroadcast());
   }else{
    if(!manual.matches("[0-9.]{7,15}")||!InetAddress.getByName(manual).isSiteLocalAddress())throw new IOException();
    dest.add(InetAddress.getByName(manual));
   }
   byte[] q="HYMINI1?".getBytes("UTF-8");
   for(int i=0;i<5;i++){
    for(InetAddress a:dest)try{d.send(new DatagramPacket(q,q.length,a,PORT));}catch(IOException ignored){}
    DatagramPacket p=new DatagramPacket(new byte[100],100);
    try{d.receive(p);}catch(SocketTimeoutException e){continue;}
    String msg=new String(p.getData(),0,p.getLength(),"UTF-8");
    if(msg.matches("HYMINI1:[A-F0-9]{64}") && (saved.isEmpty()||saved.equals(msg.substring(8))))
     return new String[]{p.getAddress().getHostAddress(),msg.substring(8)};
   }
  }
  throw new IOException();
 }
}
