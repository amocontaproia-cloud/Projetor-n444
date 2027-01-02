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
  // Use the public key, independently of certificate re-encoding on different devices.
  return hex(MessageDigest.getInstance("SHA-256").digest(c.getPublicKey().getEncoded()));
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
  return contact(ip,port,expected,auth,op,compat,null);
 }
 interface Observer {
  void opened(SSLSocket socket) throws IOException;
  void changed(String message) throws IOException;
 }
 static String contact(String ip,int port,String expected,String auth,String op,boolean compat,Observer observer)throws Exception{
  final boolean probe=op.equals("probe") && expected.isEmpty() && auth.isEmpty();
  if(!probe && expected.isEmpty())throw new Failure("Identidade ausente",null);
  String[] presented=new String[1];
  SSLContext ctx=SSLContext.getInstance("TLS");
  ctx.init(null,new TrustManager[]{new X509TrustManager(){
   public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
   public void checkClientTrusted(X509Certificate[] c,String s)throws java.security.cert.CertificateException{throw new java.security.cert.CertificateException();}
   public void checkServerTrusted(X509Certificate[] c,String s)throws java.security.cert.CertificateException{
    try{
     if(c==null||c.length!=1)throw new GeneralSecurityException();
     c[0].verify(c[0].getPublicKey());
     presented[0]=pin(c[0]);
     if(probe||expected.equals(presented[0]))return;
    }catch(Exception e){throw new java.security.cert.CertificateException("Certificado inválido",e);}
    throw new java.security.cert.CertificateException("Identidade diferente");
   }
  }},null);
  SSLSocket s=(SSLSocket)ctx.getSocketFactory().createSocket();
  String phase="Rede";
  try{
   s.connect(new InetSocketAddress(ip,port),2500);s.setTcpNoDelay(true);s.setKeepAlive(true);s.setSoTimeout(5500);
   phase="TLS";
   s.setEnabledProtocols(protocols(s.getSupportedProtocols(),compat));
   try{s.startHandshake();}catch(IOException e){

    if(!probe&&presented[0]!=null&&!expected.equals(presented[0]))throw new Failure("ID mudou de "+shortId(expected)+" para "+shortId(presented[0])+". Nenhum código enviado.",e);
    if(!compat&&Arrays.asList(s.getEnabledProtocols()).contains("TLSv1.3")){
     try{s.close();}catch(Exception ignored){}
     return contact(ip,port,expected,auth,op,true,observer);
    }
    throw e;
   }
   String actual=pin((X509Certificate)s.getSession().getPeerCertificates()[0]);
   if(!probe&&!expected.equals(actual))throw new Failure("Não foi possível confirmar o ID.",null);
   if(observer!=null)observer.opened(s);
   phase="Envio";
   DataOutputStream out=new DataOutputStream(s.getOutputStream());
   out.writeUTF(auth);out.writeUTF(op);out.flush();
   phase="Resposta";
   DataInputStream stream=new DataInputStream(s.getInputStream());
   if(observer!=null){
    s.setSoTimeout(28000);
    while(true)observer.changed(stream.readUTF());
   }
   String reply=stream.readUTF();
   if(probe){
    if(!reply.equals("HY13 "+actual))throw new Failure("Confirme se o projetor usa o HY Mini 1.3.",null);
    return actual;
   }
   return reply;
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
 static String shortId(String id){return id.substring(0,Math.min(10,id.length()));}
 static boolean local(InetAddress ip){
  return ip!=null && ip instanceof Inet4Address && ip.isSiteLocalAddress();
 }
 static String[] verify(String ip,String saved)throws Exception{
  String actual=request(ip,"","","probe");
  if(!saved.isEmpty()&&!actual.equals(saved))
   throw new Failure("O ID salvo "+shortId(saved)+" é diferente de "+shortId(actual)+". Confira a projeção.",null);
  return new String[]{ip,actual};
 }
 static final String QUERY="HYMINI2?", RESPONSE="HYMINI2!";
 static String decode(DatagramPacket p)throws Exception{
  return new String(p.getData(),p.getOffset(),p.getLength(),"UTF-8");
 }
 static void discover(java.util.concurrent.BlockingQueue<String> offers,long until){
  try(DatagramSocket d=new DatagramSocket()){
   d.setBroadcast(true);d.setSoTimeout(350);
   Set<InetAddress> dest=new HashSet<>();
   dest.add(InetAddress.getByName("255.255.255.255"));
   try{for(InterfaceAddress a:lanes())dest.add(a.getBroadcast());}catch(Exception ignored){}
   byte[] q=QUERY.getBytes("UTF-8");
   long next=0;
   while(!Thread.currentThread().isInterrupted()&&System.nanoTime()<until){
    if(System.nanoTime()>=next){
     for(InetAddress a:dest)try{d.send(new DatagramPacket(q,q.length,a,PORT));}catch(IOException ignored){}
     next=System.nanoTime()+700000000L;
    }
    DatagramPacket p=new DatagramPacket(new byte[80],80);
    try{d.receive(p);}catch(SocketTimeoutException e){continue;}
    if(local(p.getAddress())&&p.getPort()==PORT&&RESPONSE.equals(decode(p)))offers.offer(p.getAddress().getHostAddress());
   }
  }catch(Exception ignored){}
 }
}
