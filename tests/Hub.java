package dev.lusecurity.hymini;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import javax.net.ssl.*;
class Hub {
 public static void main(String[] args)throws Exception {
  File dir=Files.createTempDirectory("testhy").toFile();
  Identity identity=new Identity(dir);
  Link.selfTest(identity);
  Identity reload=new Identity(dir);
  if(!reload.fingerprint.equals(identity.fingerprint))throw new Error("identity changed");
  Link.selfTest(reload);
  String ip="127.0.0.1",id=identity.fingerprint;
  try(SSLServerSocket server=identity.open(InetAddress.getByName(ip),Link.PORT)){
   Thread t=new Thread(()->{
    for(int i=0;i<6;i++)try(SSLSocket s=(SSLSocket)server.accept()){
     s.startHandshake();
     DataInputStream in=new DataInputStream(s.getInputStream());
     String auth=in.readUTF(),op=in.readUTF();
     DataOutputStream out=new DataOutputStream(s.getOutputStream());
     out.writeUTF(op.equals("probe")?"HY13 "+id:op.equals("pair")?(auth.equals("012345")?"saved":"wrong"):(auth.equals("saved")?"ok":"reject"));out.flush();
    }catch(Exception ignored){}
   });t.start();
   if(!Link.request(ip,"","","probe").equals(id))throw new Error();
   if(!Link.request(ip,id,"999999","pair").equals("wrong"))throw new Error();
   if(!Link.request(ip,id,"012345","pair").equals("saved"))throw new Error();
   if(!Link.request(ip,id,"saved","ping").equals("ok"))throw new Error();
   if(!Link.contact(ip,Link.PORT,id,"saved","ping",true).equals("ok"))throw new Error();
   try{Link.request(ip,"incorrect","012345","pair");throw new Error();}catch(Link.Failure expected){if(!expected.getMessage().startsWith("ID"))throw expected;}
   t.join();
  }
  Files.delete(dir.toPath().resolve("local-v2.bin"));Files.delete(dir.toPath());
  System.out.println("PASS • real identity generation, reload, self-test, probe, TLS 1.2/auto, PIN simulation, reconnect, wrong ID rejection");
 }
}
