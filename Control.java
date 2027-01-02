package dev.lusecurity.hymini;
import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.view.View;
import android.provider.Settings;
import java.util.*;
import java.util.concurrent.*;

public class Control extends AccessibilityService {
 static volatile Control active;
 protected void onServiceConnected(){active=this;}
 public void onAccessibilityEvent(AccessibilityEvent e){}
 public void onInterrupt(){}
 public boolean onUnbind(Intent i){if(active==this)active=null;return super.onUnbind(i);}
 static String run(String op){
  Control c=active;
  if(c==null)return "No projetor, escolha Ativar controle";
  FutureTask<String> t=new FutureTask<>(()->{
   if(active!=c||!c.getSharedPreferences("hy",0).getBoolean("host",false))return "Servidor desligado";
   return c.act(op);
  });
  new Handler(Looper.getMainLooper()).post(t);
  try{return t.get(3,TimeUnit.SECONDS);}catch(Exception e){t.cancel(false);return "O Android recusou o comando";}
 }
 static final String[] keys={"back","home","recent","power","notice","quick","up","down","left","right","ok","menu"};
 static final int[] actions={1,2,3,6,4,5,16,17,18,19,20,21};
 static final int[] dirs={View.FOCUS_UP,View.FOCUS_DOWN,View.FOCUS_LEFT,View.FOCUS_RIGHT};
 String act(String op){
  if(op.equals("apps")||op.startsWith("app:"))return apps(this,op);
  if(op.equals("settings")||op.equals("dev")||op.equals("wifi")){
   startActivity(new Intent(op.equals("dev")?Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS:op.equals("wifi")?Settings.ACTION_WIFI_SETTINGS:Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
   return "OK";
  }
  if(op.startsWith("media:"))return media(op.substring(6));
  int i=Arrays.asList(keys).indexOf(op);
  if(i>=0&&performGlobalAction(actions[i]))return "OK";
  if(i==11)return apps(this,"apps");
  if(i==1){startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return "OK";}
  if(i<6&&!op.startsWith("text:"))return "Função indisponível neste Android";
  AccessibilityNodeInfo root=getRootInActiveWindow();
  if(root==null)return "Janela sem controles acessíveis";
  AccessibilityNodeInfo node=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
  if(op.startsWith("text:")){
   if(node==null||!node.isEditable())return "Selecione um campo de texto no projetor";
   if(node.isPassword() || (node.getInputType() & 15)!=1 || java.util.Arrays.asList(128,144,224).contains(node.getInputType() & 4080))return "Digite senhas diretamente no projetor";
   Bundle data=new Bundle();data.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,op.substring(5));
   return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,data)?"Texto enviado":"Campo incompatível";
  }
  if(node==null)node=root.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
  if(i==10){
   for(int j=0;node!=null&&j<8;j++,node=node.getParent())
    if(node.isClickable()&&node.performAction(AccessibilityNodeInfo.ACTION_CLICK))return "OK";
  }else if(i>=6&&i<=9){
   AccessibilityNodeInfo next=(node==null?root:node).focusSearch(dirs[i-6]);
   if(next==null&&node==null)next=root.focusSearch(View.FOCUS_FORWARD);
   if(next!=null&&(next.performAction(1)||next.performAction(64)))return "OK";
   if(node!=null)for(int j=0;node!=null&&j<8;j++,node=node.getParent())
    if(node.isScrollable()&&node.performAction(i==6||i==8?8192:4096))return "OK";
  }
  return "Este app não aceitou a navegação";
 }
 String media(String op){
  AccessibilityNodeInfo root=getRootInActiveWindow();
  if(root==null)return "fallback";
  String pkg=String.valueOf(root.getPackageName());
  if(!pkg.startsWith("com.google.android.youtube")&&!pkg.startsWith("com.netflix.")&&
     !pkg.startsWith("com.amazon.avod")&&!pkg.equals("com.amazon.amazonvideo.livingroom")&&
     !pkg.equals("org.videolan.vlc")&&!pkg.equals("org.xbmc.kodi"))return "fallback";
  String labels;
  switch(op){
   case "play":labels="reproduzir|pausar|pausa|play|pause|retomar|resume";break;
   case "next":labels="próximo vídeo|next video|next track|próxima faixa";break;
   case "prev":labels="vídeo anterior|previous video|previous track|faixa anterior";break;
   default:return "fallback";
  }
  ArrayDeque<AccessibilityNodeInfo> q=new ArrayDeque<>();q.add(root);
  for(int n=0;n<100&&!q.isEmpty();n++){
   AccessibilityNodeInfo v=q.remove();
   if(v.isVisibleToUser()&&v.isEnabled()&&v.isClickable()&&
     String.valueOf(v.getContentDescription()).trim().toLowerCase(Locale.ROOT).matches(labels)&&v.performAction(AccessibilityNodeInfo.ACTION_CLICK))return "OK";
   for(int j=0;j<v.getChildCount()&&q.size()<100;j++){
    AccessibilityNodeInfo child=v.getChild(j);if(child!=null)q.add(child);
   }
  }
  return "fallback";
 }
 static String apps(Context a,String op){
  PackageManager m=a.getPackageManager();TreeMap<String,String> map=new TreeMap<>();
  for(String cat:new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER,Intent.CATEGORY_LAUNCHER})
   for(ResolveInfo r:m.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat),0)){
    String pkg=r.activityInfo.packageName;
    if(!pkg.equals(a.getPackageName())&&r.activityInfo.exported)map.put(pkg,r.loadLabel(m).toString().replaceAll("[\\p{Cntrl}]"," "));
   }
  if(op.equals("apps")){
   StringBuilder b=new StringBuilder("LIST");
   for(String k:map.keySet())if(b.length()<12000)b.append("\n").append(k).append("\t").append(map.get(k));
   return b.toString();
  }
  String name=op.substring(4);
  for(String k:map.keySet())if(k.equals(name)||
   (name.equals("youtube")&&k.startsWith("com.google.android.youtube"))||
   (name.equals("netflix")&&k.startsWith("com.netflix."))||
   (name.equals("prime")&&(k.startsWith("com.amazon.avod")||k.equals("com.amazon.amazonvideo.livingroom")))){
    Intent intent=m.getLeanbackLaunchIntentForPackage(k);
    if(intent==null)intent=m.getLaunchIntentForPackage(k);
    if(intent!=null){a.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return "OK";}
   }
  return "App não encontrado. Confira a lista de aplicativos.";
 }
}
