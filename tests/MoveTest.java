package dev.lusecurity.hymini;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

/** Local-only simulation, using an identity that moves between two loopback addresses. */
final class MoveTest {
    private static void answer(Identity receiver,String host, String expected, String reply) throws Exception {
        try(SSLServerSocket ss=receiver.open(InetAddress.getByName(host),0)){
            ss.setSoTimeout(3000);
            FutureTask<String> answer=new FutureTask<>(()->Link.contact(host,ss.getLocalPort(),expected,"test-only","ping",false));
            Thread t=new Thread(answer);
            t.setDaemon(true);
            t.start();
            try(SSLSocket s=(SSLSocket)ss.accept()){
                s.setSoTimeout(3000);
                DataInputStream in=new DataInputStream(s.getInputStream());
                if(!"test-only".equals(in.readUTF()) || !"ping".equals(in.readUTF()))throw new AssertionError();
                DataOutputStream out=new DataOutputStream(s.getOutputStream());
                out.writeUTF(reply);out.flush();
            }
            if(!reply.equals(answer.get(4,TimeUnit.SECONDS)))throw new AssertionError();
        }
    }
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("hy-move");
        try{
            Identity receiver = new Identity(dir.toFile());
            answer(receiver,"127.0.0.1",receiver.fingerprint,"connected1");
            answer(new Identity(dir.toFile()),"127.0.0.2",receiver.fingerprint,"connected2");
            AdbRoute moved=new AdbRoute("192.168.1.45");
            moved.service("192.168.1.44",AdbRoute.CLASSIC,3268);
            moved.service("192.168.1.45",AdbRoute.CLASSIC,6781);
            if(moved.select(3268)!=6781)throw new AssertionError();
            System.out.println("PASS: same TLS receiver at two loopback IPs, simulated ADB advertisement changed from 3268 to 6781");
        }finally{
            Files.deleteIfExists(dir.resolve("local-v2.bin"));Files.delete(dir);
        }
    }
}
