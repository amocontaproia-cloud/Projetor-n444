package dev.lusecurity.hymini;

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
 static String[] protocols(String[] supported,boolean compat){
  return !compat&&Arrays.asList(supported).contains("TLSv1.3")?
   new String[]{"TLSv1.3","TLSv1.2"}:new String[]{"TLSv1.2"};
 }
 static class Failure extends IOException {
  Failure(String message,Exception cause){super(message,cause);}
 }
 static String detail(Exception e){
  Throwable root=e;
  for(int i=0;i<5 && root.getCause()!=null;i++)root=root.getCause();
  String msg=root.getMessage();
  if(msg==null)return root.getClass().getSimpleName();
  msg=msg.split("\\n")[0].replaceAll("[A-Fa-f0-9]{24,}","…");
  return root.getClass().getSimpleName()+" · "+msg.substring(0,Math.min(100,msg.length()));
 }
 static String request(String ip,String expected,String auth,String op)throws Exception{
  return contact(ip,PORT,expected,auth,op,false);
 }
 static String contact(String ip,int port,String expected,String auth,String op,boolean compat)throws Exception{
  String[] presented=new String[1];
  SSLContext ctx=SSLContext.getInstance("TLS");
  ctx.init(null,new TrustManager[]{new X509TrustManager(){
   public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
   public void checkClientTrusted(X509Certificate[] c,String s)throws java.security.cert.CertificateException{throw new java.security.cert.CertificateException();}
   public void checkServerTrusted(X509Certificate[] c,String s)throws java.security.cert.CertificateException{
    try{presented[0]=pin(c[0]);if(expected.equals(presented[0]))return;}catch(Exception ignored){}
    throw new java.security.cert.CertificateException("Identidade diferente");
   }
  }},null);
  SSLSocket s=(SSLSocket)ctx.getSocketFactory().createSocket();
  String phase="Rede";
  try{
   s.connect(new InetSocketAddress(ip,port),2500);s.setSoTimeout(5500);
   phase="TLS";
   s.setEnabledProtocols(protocols(s.getSupportedProtocols(),compat));
   try{s.startHandshake();}catch(IOException e){
    if(expected.isEmpty() && presented[0]!=null && op.equals("probe"))return presented[0];
    if(presented[0]!=null&&!expected.equals(presented[0]))throw new Failure("ID diferente. Confira o projetor e refaça a busca.",e);
    if(!compat&&Arrays.asList(s.getEnabledProtocols()).contains("TLSv1.3")){
     try{s.close();}catch(Exception ignored){}
     return contact(ip,port,expected,auth,op,true);
    }
    throw e;
   }
   if(expected.isEmpty()||!expected.equals(presented[0]))throw new Failure("Não foi possível confirmar o ID.",null);
   phase="Envio";
   DataOutputStream out=new DataOutputStream(s.getOutputStream());
   out.writeUTF(auth);out.writeUTF(op);out.flush();
   phase="Resposta";
   return new DataInputStream(s.getInputStream()).readUTF();
  }catch(Failure f){throw f;}
  catch(IOException e){throw new Failure(phase+" · "+detail(e),e);}
  finally{try{s.close();}catch(IOException ignored){}}
 }
 // Exercise the actual device provider and identity before displaying a PIN.
 static void selfTest(Identity identity)throws Exception{
  try(SSLServerSocket test=identity.open(InetAddress.getByName("127.0.0.1"),0)){
   test.setSoTimeout(6500);
   java.util.concurrent.FutureTask<String> reply=new java.util.concurrent.FutureTask<>(()->
     contact("127.0.0.1",test.getLocalPort(),identity.fingerprint,"","check",true));
   new Thread(reply).start();
   try(SSLSocket client=(SSLSocket)test.accept()){
    client.setSoTimeout(5500);client.startHandshake();
    DataInputStream in=new DataInputStream(client.getInputStream());
    if(!in.readUTF().isEmpty()||!"check".equals(in.readUTF()))throw new IOException("Teste inválido");
    DataOutputStream out=new DataOutputStream(client.getOutputStream());
    out.writeUTF("ok");out.flush();
    if(!"ok".equals(reply.get(6,java.util.concurrent.TimeUnit.SECONDS)))throw new IOException("Sem resposta");
   }
  }
 }
 static List<InterfaceAddress> lanes()throws Exception{
  List<InterfaceAddress> list=new ArrayList<>();
  for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces()))
   for(InterfaceAddress a:n.getInterfaceAddresses())if(a.getBroadcast()!=null && a.getAddress().isSiteLocalAddress())list.add(a);
  return list;
 }
 static String[] find(String saved,String manual)throws Exception{
  if(!manual.isEmpty()){
   if(!manual.matches("([0-9]{1,3}[.]){3}[0-9]{1,3}")||!InetAddress.getByName(manual).isSiteLocalAddress())throw new IllegalArgumentException();
   return new String[]{manual,saved.isEmpty()?request(manual,"","","probe"):saved};
  }
  try(DatagramSocket d=new DatagramSocket()){
   d.setBroadcast(true);d.setSoTimeout(400);
   Set<InetAddress> dest=new HashSet<>();
   dest.add(InetAddress.getByName("255.255.255.255"));
   try{for(InterfaceAddress a:lanes())dest.add(a.getBroadcast());}catch(Exception ignored){}
   byte[] q="HYMINI1?".getBytes("UTF-8");
   for(int i=0;i<5;i++){
    for(InetAddress a:dest)try{d.send(new DatagramPacket(q,q.length,a,PORT));}catch(IOException ignored){}
    DatagramPacket p=new DatagramPacket(new byte[100],100);
    try{d.receive(p);}catch(SocketTimeoutException e){continue;}
    String msg=new String(p.getData(),0,p.getLength(),"UTF-8");
    if(p.getAddress().isSiteLocalAddress() && msg.matches("HYMINI1:[A-F0-9]{64}") && (saved.isEmpty()||saved.equals(msg.substring(8))))
     return new String[]{p.getAddress().getHostAddress(),msg.substring(8)};
   }
  }
  throw new IOException();
 }
}
