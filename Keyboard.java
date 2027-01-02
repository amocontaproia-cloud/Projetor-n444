package dev.lusecurity.hymini;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.os.*;
import java.util.*;

final class Keyboard implements BluetoothProfile.ServiceListener {
 final Main a;
 BluetoothAdapter adapter;
 BluetoothHidDevice hid;
 BluetoothDevice target;
 boolean registered,closed,requested;
 Keyboard(Main a){this.a=a;}
 void say(String s){if(!closed&&!a.isDestroyed())a.message(s);}
 void menu(){
  try{
   if(Build.VERSION.SDK_INT>=31&&(a.checkSelfPermission("android.permission.BLUETOOTH_CONNECT")!=0||a.checkSelfPermission("android.permission.BLUETOOTH_ADVERTISE")!=0)){
    a.requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT","android.permission.BLUETOOTH_ADVERTISE"},31);return;
   }
   adapter=BluetoothAdapter.getDefaultAdapter();
   if(adapter==null){say("Bluetooth ausente");return;}
   if(!adapter.isEnabled()){a.startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));return;}
   if(registered){devices();return;}
   if(hid!=null){requested=true;register();return;}
   say("Iniciando teclado Bluetooth…");
   requested=true;
   if(!adapter.getProfileProxy(a,this,BluetoothProfile.HID_DEVICE))say("Modo teclado indisponível");
   else new Handler(Looper.getMainLooper()).postDelayed(()->{if(!registered)say("Perfil de teclado indisponível. Tente a acessibilidade.");},8000);
  }catch(Exception e){say("Bluetooth indisponível. Confira as permissões.");}
 }
 public void onServiceConnected(int profile,BluetoothProfile service){
  if(closed){adapter.closeProfileProxy(profile,service);return;}
  hid=(BluetoothHidDevice)service;register();
 }
 public void onServiceDisconnected(int p){registered=false;hid=null;target=null;say("Bluetooth desconectado");}
 void register(){
  try{
   BluetoothHidDeviceAppSdpSettings settings=new BluetoothHidDeviceAppSdpSettings("HY Mini","Controle remoto","HY Mini",BluetoothHidDevice.SUBCLASS1_KEYBOARD,Keys.descriptor);
   if(!hid.registerApp(settings,null,null,a.getMainExecutor(),new BluetoothHidDevice.Callback(){
    public void onAppStatusChanged(BluetoothDevice d,boolean ok){
     if(closed)return;registered=ok;
     if(!ok){target=null;say("Teclado inativo. Reabra o modo Bluetooth.");}
     else if(requested){requested=false;devices();}
    }
    public void onConnectionStateChanged(BluetoothDevice d,int state){
     if(closed)return;
     if(state==BluetoothProfile.STATE_CONNECTED){
      if(d.equals(target))say("Teclado conectado · "+d.getName());
      else say("Em Bluetooth, selecione o projetor pareado");
     }
     if(d.equals(target)&&state==BluetoothProfile.STATE_DISCONNECTED){target=null;say("Teclado desconectado");}
    }
   }))say("O Android recusou o modo teclado");
  }catch(Exception e){say("Falha ao registrar o teclado");}
 }
 void devices(){
  if(closed||a.isFinishing()||a.isDestroyed())return;
  try{
   ArrayList<BluetoothDevice> list=new ArrayList<>(adapter.getBondedDevices());
   ArrayList<String> names=new ArrayList<>();names.add("Tornar celular visível por 120 segundos");
   for(BluetoothDevice d:list)names.add("Conectar · "+(d.getName()==null?d.getAddress():d.getName()));
   names.add("Desativar teclado Bluetooth");
   new AlertDialog.Builder(a).setTitle("Escolha o projetor pareado").setItems(names.toArray(new String[0]),(dlg,i)->{
    try{
     if(i==0){
      a.startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION,120));
      say("Pareie no projetor e volte aqui para selecioná-lo");return;
     }
     if(i>list.size()){close();a.keyboard=null;a.message("Controle por Wi-Fi");return;}
     target=list.get(i-1);
     if(hid.getConnectionState(target)==2)say("Teclado conectado · "+target.getName());
     else if(hid.connect(target))say("Conectando ao projetor…");
     else{target=null;say("Conexão não aceita pelo aparelho");}
    }catch(Exception e){target=null;say("Reabra o modo Bluetooth");}
   }).show();
  }catch(Exception e){say("Confira a permissão de dispositivos próximos");}
 }
 boolean send(String op){
  byte[] b=Keys.report(op);
  if(target==null||b==null||!registered||closed)return false;
  try{
   int id=b.length==8?1:2;
   if(!hid.sendReport(target,id,b))return false;
   if(!hid.sendReport(target,id,new byte[b.length])){hid.disconnect(target);target=null;say("Reconecte o teclado");}
   return true;
  }catch(Exception e){target=null;return false;}
 }
 void close(){
  closed=true;
  if(hid!=null)try{
   if(target!=null)hid.disconnect(target);
   if(registered)hid.unregisterApp();
   adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE,hid);
  }catch(Exception ignored){}
  target=null;
 }
}
