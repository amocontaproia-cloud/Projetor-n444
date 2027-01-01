package dev.lusecurity.hymini;
import android.content.*;
public class Boot extends BroadcastReceiver {
 public void onReceive(Context c,Intent i){
  if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) && c.getSharedPreferences("hy",0).getBoolean("host",false))
   try{c.startForegroundService(new Intent(c,Hub.class));}catch(RuntimeException ignored){}
 }
}
