package dev.lusecurity.hymini;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.accessibility.AccessibilityManager;
import android.accessibilityservice.AccessibilityServiceInfo;
import java.util.*;
final class Access {
 static String report(Context a){
  String result="Android "+Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT+"\n"+Build.MANUFACTURER+" "+Build.MODEL+" · "+Build.HARDWARE;
  try{
   AccessibilityManager m=a.getSystemService(AccessibilityManager.class);
   ComponentName key=new ComponentName(a,Control.class);
   boolean listed=false,enabled=false;
   for(AccessibilityServiceInfo s:m.getInstalledAccessibilityServiceList())listed|=key.equals(ComponentName.unflattenFromString(s.getId()));
   for(AccessibilityServiceInfo s:m.getEnabledAccessibilityServiceList(-1))enabled|=key.equals(ComponentName.unflattenFromString(s.getId()));
   result+="\nHY Mini Controle · "+(Control.active!=null?"ativo":enabled?"habilitado, sem conexão":listed?"instalado, desativado":"não listado");
  }catch(Exception e){result+="\nAcessibilidade indisponível";}
  result+="\nDepuração USB · "+flag(a,"adb_enabled")+"\nDepuração Wi-Fi · "+flag(a,"adb_wifi_enabled");
  return result;
 }
 static String flag(Context a,String k){
  try{return Settings.Global.getInt(a.getContentResolver(),k)==1?"ligada":"desligada";}catch(Exception e){return "sem informação";}
 }
 static void show(Main a){
  ArrayList<String> names=new ArrayList<>();ArrayList<Intent> intents=new ArrayList<>();
  Intent normal=new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
  Intent direct=new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").putExtra(Intent.EXTRA_COMPONENT_NAME,new ComponentName(a,Control.class).flattenToString());
  names.add("Abrir acessibilidade");intents.add(normal);
  names.add("Abrir serviço HY Mini");intents.add(direct);
  PackageManager pm=a.getPackageManager();
  Set<String> pkgs=new LinkedHashSet<>(Arrays.asList("com.android.settings","com.android.tv.settings","com.google.android.tv.settings"));
  for(Intent i:new Intent[]{normal,direct,new Intent(Settings.ACTION_SETTINGS)})
   for(ResolveInfo r:pm.queryIntentActivities(i,0))pkgs.add(r.activityInfo.packageName);
  for(String pkg:pkgs)try{
   PackageInfo pi=pm.getPackageInfo(pkg,PackageManager.GET_ACTIVITIES);
   if((pi.applicationInfo.flags&ApplicationInfo.FLAG_SYSTEM)==0||pi.activities==null)continue;
   for(ActivityInfo ai:pi.activities){
    String n=ai.name.toLowerCase(Locale.ROOT);
    if(!ai.enabled||!ai.exported||!n.contains("accessibility")||(!n.contains("settings")&&!n.contains("dashboard"))||n.contains("detail")||n.contains("shortcut")||n.contains("button")||n.contains("setup"))continue;
    if(ai.permission!=null&&a.checkSelfPermission(ai.permission)!=0)continue;
    names.add("Alternativa · "+ai.name.substring(Math.max(ai.name.lastIndexOf('.'),ai.name.lastIndexOf('$'))+1));
    intents.add(new Intent().setClassName(pkg,ai.name));
   }
  }catch(Exception ignored){}
  names.add("Configurações do Android");intents.add(new Intent(Settings.ACTION_SETTINGS));
  names.add("Detalhes do HY Mini");intents.add(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+a.getPackageName())));
  names.add("Bluetooth do projetor");intents.add(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
  names.add("Opções do desenvolvedor");intents.add(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
  names.add("Diagnóstico");intents.add(null);
  AlertDialog menu=new AlertDialog.Builder(a).setTitle(Control.active==null?"Ativar controle":"Controle ativo").setItems(names.toArray(new String[0]),null).setNegativeButton("Fechar",null).show();
  menu.getListView().setOnItemClickListener((parent,v,i,id)->{
   Intent intent=intents.get(i);
   if(intent==null){new AlertDialog.Builder(a).setMessage(report(a)).setPositiveButton("OK",null).show();return;}
   try{
    a.startActivity(intent);
    menu.setTitle("Se não abriu, tente outra opção");
   }catch(Exception e){menu.setTitle("Opção indisponível neste sistema");}
  });
 }
}
