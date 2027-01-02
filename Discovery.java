package dev.lusecurity.hymini;

import android.content.Context;
import android.net.nsd.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

// Both protocols locate addresses only. Neither supplies a trusted peer identity.
final class Discovery {
 static final String TYPE="_hymini._tcp.";
 final NsdManager nsd;
 final BlockingQueue<String> candidates=new LinkedBlockingQueue<>(32);
 final Queue<NsdServiceInfo> pending=new ArrayDeque<>();
 boolean resolving;
 volatile boolean stopped;
 Discovery(Context c){nsd=c.getApplicationContext().getSystemService(NsdManager.class);}

 final NsdManager.RegistrationListener registration=new NsdManager.RegistrationListener(){
  public void onServiceRegistered(NsdServiceInfo info){}
  public void onServiceUnregistered(NsdServiceInfo info){}
  public void onRegistrationFailed(NsdServiceInfo info,int code){}
  public void onUnregistrationFailed(NsdServiceInfo info,int code){}
 };
 void publish(){
  NsdServiceInfo info=new NsdServiceInfo();
  info.setServiceType(TYPE);info.setServiceName("HY Mini "+Link.shortId(Hub.id));info.setPort(Link.PORT);
  try{nsd.registerService(info,NsdManager.PROTOCOL_DNS_SD,registration);}catch(Exception ignored){}
 }
 void unpublish(){try{nsd.unregisterService(registration);}catch(Exception ignored){}}

 final NsdManager.DiscoveryListener listener=new NsdManager.DiscoveryListener(){
  public void onDiscoveryStarted(String type){}
  public void onDiscoveryStopped(String type){}
  public void onStartDiscoveryFailed(String type,int code){}
  public void onStopDiscoveryFailed(String type,int code){}
  public void onServiceLost(NsdServiceInfo service){}
  public void onServiceFound(NsdServiceInfo service){
   synchronized(Discovery.this){
    if(stopped||pending.size()>=8)return;
    pending.offer(service);resolve();
   }
  }
 };
 synchronized void resolve(){
  if(resolving||pending.isEmpty()||stopped)return;
  resolving=true;
  try{
   nsd.resolveService(pending.poll(),new NsdManager.ResolveListener(){
    public void onResolveFailed(NsdServiceInfo s,int e){done();}
    public void onServiceResolved(NsdServiceInfo s){
     if(s.getPort()==Link.PORT&&Link.local(s.getHost()))candidates.offer(s.getHost().getHostAddress());
     done();
    }
   });
  }catch(Exception e){done();}
 }
 synchronized void done(){resolving=false;resolve();}
 String[] find(String saved,String manual,String last)throws Exception{
  if(!manual.isEmpty()){
   if(!manual.matches("([0-9]{1,3}[.]){3}[0-9]{1,3}")||!Link.local(InetAddress.getByName(manual)))throw new IllegalArgumentException();
   return Link.verify(manual,saved);
  }
  long until=System.nanoTime()+5500000000L;
  if(!last.isEmpty()&&!saved.isEmpty())candidates.offer(last);
  Thread udp=new Thread(()->Link.discover(candidates,until));
  udp.start();
  try{nsd.discoverServices(TYPE,NsdManager.PROTOCOL_DNS_SD,listener);}catch(Exception ignored){}
  try{
   Set<String> tested=new HashSet<>();Exception error=null;
   while(!stopped&&System.nanoTime()<until&&tested.size()<8){
    String ip=candidates.poll(300,TimeUnit.MILLISECONDS);
    if(ip==null||!tested.add(ip))continue;
    try{return Link.verify(ip,saved);}catch(Exception e){error=e;}
   }
   if(error!=null)throw error;
   throw new Link.Failure("Não encontrei o projetor. Verifique isolamento no Wi-Fi ou use Opções → Conectar por IP.",null);
  }finally{
   stopped=true;udp.interrupt();
   try{nsd.stopServiceDiscovery(listener);}catch(Exception ignored){}
  }
 }
}
