package dev.lusecurity.hymini;
import android.app.*;
import java.util.concurrent.*;
import android.content.*;
import android.media.*;
import android.os.*;
import java.net.*;
import java.io.*;
import java.security.*;
import java.util.*;
public class Hub extends Service {
 static volatile String id="",status="Iniciando…",code="";
 static volatile long until;
 static int attempts;
 static SecureRandom rng=new SecureRandom();
 volatile boolean running=true;
 volatile ServerSocket ss;
 volatile DatagramSocket udp;
 SharedPreferences prefs;
 android.net.wifi.WifiManager.MulticastLock lock;
 static volatile boolean ready;
 Discovery discovery;
 static volatile String diagnostic="";
 static void migrate(SharedPreferences p){
  if(!p.getBoolean("pin-v3",false))
   p.edit().remove("guest").remove("id").remove("token").remove("ip").putBoolean("pin-v3",true).apply();
 }
 void listenForDiscovery(){
  try{
   android.net.wifi.WifiManager wifi=getApplicationContext().getSystemService(android.net.wifi.WifiManager.class);
   if(wifi!=null){lock=wifi.createMulticastLock("HY Mini");lock.acquire();}
  }catch(Exception e){CrashLog.event("Multicast indisponível");}
  discovery=new Discovery(this);discovery.publish();
  try{udp=new DatagramSocket(Link.PORT);new Thread(this::announce).start();}
  catch(Exception e){status="Use o IP em Opções";}
 }
 static synchronized void generate(){
  attempts=5;until=SystemClock.elapsedRealtime()+180000;
  code=String.format(Locale.US,"%06d",rng.nextInt(1000000));
 }
 static synchronized void cancel(){code="";until=0;}
 static synchronized String exchange(SharedPreferences p,String input){
  if(code.isEmpty()||SystemClock.elapsedRealtime()>=until||attempts==0)return "Código expirado";
  if(!code.equals(input)){if(--attempts==0)cancel();return "Código incorreto";}
  cancel();byte[] secret=new byte[32];rng.nextBytes(secret);
  String token=Link.hex(secret);
  p.edit().putString("guest",token).apply();return token;
 }
 public IBinder onBind(Intent i){return null;}
 public void onCreate(){
  super.onCreate();prefs=getSharedPreferences("hy",0);migrate(prefs);
  try {
  NotificationManager nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel("mini","Controle local",NotificationManager.IMPORTANCE_LOW));
  PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE);
  startForeground(10,new Notification.Builder(this,"mini").setSmallIcon(android.R.drawable.ic_media_play)
   .setContentTitle("HY Mini • Projetor").setContentText("Toque para gerenciar o controle local").setOngoing(true).setContentIntent(open).build());
  } catch (RuntimeException e) {
   running=false;status="Android bloqueou o serviço";CrashLog.loss("Receptor · início bloqueado");stopSelf();return;
  }
  CrashLog.event("Receptor iniciado");
  new Thread(this::serve,"HY-Receiver").start();
 }
 public int onStartCommand(Intent i,int flags,int start){return running?START_STICKY:START_NOT_STICKY;}
 public void onDestroy(){
  running=false;
  ready=false;
  FieldEvents.stop();
  CrashLog.loss("Serviço receptor encerrado");
  cancel();
  close();
  super.onDestroy();
 }
 // Only the receiver thread creates and releases discovery resources.
 private void endDiscovery(){
  if(discovery!=null)discovery.unpublish();
  try{if(lock!=null&&lock.isHeld())lock.release();}
  catch(RuntimeException e){CrashLog.event("Wi-Fi · falha ao liberar multicast");}
 }
 void close(){NetworkClose.later(ss);NetworkClose.later(udp);}
 void serve(){
  try{
   status="Testando conexão local…";
   Identity local=new Identity(getNoBackupFilesDir());
   Link.selfTest(local);
   id=local.fingerprint;
   ss=local.open(null,Link.PORT);
   if(!running)return;
   status="";diagnostic="";ready=true;listenForDiscovery();
   while(running){
    String phase="TLS";
    Socket client=null;
    try{
     client=ss.accept();
     if(!running||!client.getInetAddress().isSiteLocalAddress())continue;
     client.setSoTimeout(5500);
     ((javax.net.ssl.SSLSocket)client).startHandshake();
     diagnostic="";
     phase="Leitura";
     DataInputStream in=new DataInputStream(client.getInputStream());
     String auth=in.readUTF(), op=in.readUTF();
     if((op.equals("watch25") || op.equals("watch26")) && paired(auth)){
      client.setTcpNoDelay(true);
      FieldEvents.subscribe(client,()->paired(auth),op.equals("watch26")
       ? command->ProjectorIme.receive(auth,command) : null);
      client=null;
      continue;
     }
     DataOutputStream out=new DataOutputStream(client.getOutputStream());
     phase="Resposta";
     out.writeUTF(handle(auth,op));out.flush();phase="Fim";
    }catch(Exception e){if(!running||ss.isClosed())break;if(!phase.equals("Fim"))diagnostic=phase+" · "+Link.detail(e);}
    finally{if(client!=null)try{client.close();}catch(IOException ignored){}}
   }
  }catch(Exception e){if(running){status="Teste local · "+Link.detail(e);CrashLog.loss("Receptor · "+e.getClass().getSimpleName());stopSelf();}}
  finally{close();endDiscovery();}
 }
 void announce(){
  while(running)try{
   DatagramPacket p=new DatagramPacket(new byte[32],32);udp.receive(p);
   if(p.getAddress().isSiteLocalAddress() && Link.QUERY.equals(Link.decode(p))){
    byte[] data=Link.RESPONSE.getBytes("UTF-8");
    udp.send(new DatagramPacket(data,data.length,p.getSocketAddress()));
   }
  }catch(Exception e){break;}
 }
 boolean paired(String auth){
  return running && prefs.getBoolean("host",false) && auth.length()==64 && auth.equals(prefs.getString("guest",""));
 }
 String handle(String auth,String op){
  if(!running||!prefs.getBoolean("host",false))return "Inativo";
  if(op.equals("probe")&&auth.isEmpty())return "HY13 "+id;
  if(op.equals("pair"))return exchange(prefs,auth);
  if(auth.length()!=64||!auth.equals(prefs.getString("guest","")))return "Pareie novamente";
  if(op.startsWith("ime25:"))return ProjectorIme.receive(auth,op);
  AudioManager m=getSystemService(AudioManager.class);
  switch(op){
   case "+":case "-":case "mute":
    if(m.isVolumeFixed())return "Volume fixo neste aparelho";
    m.adjustStreamVolume(3,op.equals("+")?1:op.equals("-")?-1:AudioManager.ADJUST_TOGGLE_MUTE,1);
    return m.isStreamMute(3)?"Sem som":"Volume  "+m.getStreamVolume(3)+" / "+m.getStreamMaxVolume(3);
   case "play":case "next":case "prev":case "rew":case "ff":case "stop":
    if(Control.active!=null&&"OK".equals(Control.run("media:"+op)))return "OK";
    int k=op.equals("play")?85:op.equals("next")?87:op.equals("rew")?89:op.equals("ff")?90:op.equals("stop")?86:88;
    long now=SystemClock.uptimeMillis();
    try{
     for(int a=0;a<2;a++)m.dispatchMediaKeyEvent(new android.view.KeyEvent(now,SystemClock.uptimeMillis(),a,k,0));
     return "Comando enviado ao player";
    }catch(SecurityException blocked){return "Controle de mídia bloqueado";}

   case "ram":return memory(this);
   case "ping":return "Conectado  •  "+Build.MODEL;
   case "imeStatus":return InputChoice.snapshot(this);
   case "network":return ReceiverNetwork.report(this);
   case "report":return Access.report(this);
   case "apps":return Control.apps(this,op);
   default:
    if(Control.active==null && (op.startsWith("app:")||op.equals("home")||op.equals("settings")||op.equals("dev")||op.equals("wifi")||op.equals("menu"))){
     if(op.equals("menu"))return Control.apps(this,"apps");
     FutureTask<String> task=new FutureTask<>(()->{
      Main a=Main.foreground;
      if(a==null||a.screen!=1)return "Abra HY Mini no projetor ou ative Acessibilidade";
      if(op.startsWith("app:"))return Control.apps(a,op);
      if(op.equals("home"))a.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
      else a.startActivity(new Intent(op.equals("settings")?"android.settings.SETTINGS":op.equals("dev")?"android.settings.APPLICATION_DEVELOPMENT_SETTINGS":"android.settings.WIFI_SETTINGS"));
      return "OK";
     });
     new Handler(Looper.getMainLooper()).post(task);
     try{return task.get(3,TimeUnit.SECONDS);}catch(Exception e){task.cancel(false);return "Ação indisponível no projetor";}
    }
    return Control.run(op);
  }
 }
 static String memory(Context c){
  ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
  c.getSystemService(ActivityManager.class).getMemoryInfo(info);
  return info.availMem/1048576+" de "+info.totalMem/1048576+" MiB livres para uso";
 }
}
