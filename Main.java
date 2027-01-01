package dev.lusecurity.hymini;
import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.drawable.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;
public class Main extends Activity {
 final int blue=0xffb1d7ff, dark=0xff101720, white=0xfff3f6ff;
 SharedPreferences p;
 LinearLayout body;
 TextView status,code,info;
 EditText ip,pin;
 boolean wide,tv;
 String address="",identity="";
 ExecutorService work=Executors.newSingleThreadExecutor();
 Handler timer=new Handler(Looper.getMainLooper());
 int screen,version;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 public void onCreate(Bundle b){
  super.onCreate(b);p=getSharedPreferences("hy",0);
  Configuration c=getResources().getConfiguration();
  wide=c.screenWidthDp>=600;
  tv=(c.uiMode&15)==4||!getPackageManager().hasSystemFeature("android.hardware.touchscreen");
  getWindow().setStatusBarColor(dark);getWindow().setNavigationBarColor(dark);
  if(p.getBoolean("host",false))host();
  else if(p.getBoolean("phone",false))phone();
  else choose();
 }
 void page(int n,String title){
  version++;screen=n;timer.removeCallbacksAndMessages(null);
  ScrollView sc=new ScrollView(this);sc.setFillViewport(true);
  sc.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff1a3047,dark,0xff0b1018}));
  body=new LinearLayout(this);body.setOrientation(1);body.setGravity(17);
  int pad=dp(Math.max(18,(getResources().getConfiguration().screenWidthDp-(wide?690:420))/2));
  body.setPadding(pad,dp(24),pad,dp(24));sc.addView(body);setContentView(sc);
  label("H Y    M I N I     /     "+(n==1?"PROJETOR":n==2?"CONTROLE":"LOCAL"),13,blue);
  label(title,wide?34:28,white);
  status=label("",16,0xffbcd0df);
 }
 TextView label(String s,int size,int color){
  TextView v=new TextView(this);v.setText(s);v.setTextColor(color);v.setTextSize(size);
  v.setGravity(17);v.setPadding(0,dp(6),0,dp(8));body.addView(v);return v;
 }
 LinearLayout row(){
  LinearLayout r=new LinearLayout(this);r.setGravity(17);body.addView(r,-1,-2);return r;
 }
 GradientDrawable shape(int color){
  GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(30));d.setColor(color);return d;
 }
 Button button(LinearLayout r,String title,boolean main,Runnable fn){
  Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(wide?18:15);
  b.setPadding(dp(6),dp(8),dp(6),dp(8));b.setMinHeight(dp(wide?62:55));
  StateListDrawable bg=new StateListDrawable();
  bg.addState(new int[]{android.R.attr.state_pressed},shape(0xff659dcc));
  bg.addState(new int[]{android.R.attr.state_focused},shape(white));
  bg.addState(new int[]{},shape(main?blue:0xff273849));b.setBackground(bg);
  b.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_focused},{}},new int[]{dark,main?dark:white}));
  b.setOnFocusChangeListener((v,f)->v.animate().scaleX(f?1.02f:1).scaleY(f?1.05f:1).setDuration(120).start());
  b.setOnClickListener(v->fn.run());
  LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(0,-2,1);l.setMargins(dp(5),dp(6),dp(5),dp(6));r.addView(b,l);return b;
 }
 void choose(){
  page(0,"Onde você está?");
  status.setText("Use a mesma rede Wi-Fi nos dois aparelhos.");
  LinearLayout r=row();
  Button h=button(r,"No projetor",tv,this::host);
  Button f=button(wide?r:row(),"No celular",!tv,this::phone);
  if(tv)h.requestFocus();
 }
 void host(){
  p.edit().putBoolean("host",true).putBoolean("phone",false).apply();
  page(1,"Conecte seu celular");
  if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0 && !p.getBoolean("asked",false)){
   p.edit().putBoolean("asked",true).apply();requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
  }
  try{startForegroundService(new Intent(this,Hub.class));}catch(Exception e){Hub.status="Início bloqueado pelo Android";}
  if(!p.contains("guest")&&Hub.code.isEmpty())Hub.generate();
  code=label("",wide?54:42,blue);info=label("",15,white);
  LinearLayout r=row();
  button(r,"Novo código",true,Hub::generate).requestFocus();
  button(r,"Ajustes",false,this::settings);
  r=row();button(r,"Desvincular",false,()->confirm("Remover o celular salvo?",()->{p.edit().remove("guest").apply();Hub.generate();}));
  button(r,"Desligar servidor",false,()->{
   p.edit().putBoolean("host",false).apply();stopService(new Intent(this,Hub.class));choose();
  });
  label("O servidor inicia com o Android enquanto este modo estiver ativo.",14,0xffaabbcc);
  tick();
 }
 void tick(){
  long sec=(Hub.until-SystemClock.elapsedRealtime())/1000;
  String c=Hub.code;
  status.setText(Hub.status+"   •   "+Hub.id.substring(0,Math.min(10,Hub.id.length())));
  code.setText(sec>0&&c.length()==6?c.substring(0,3)+"  "+c.substring(3):p.contains("guest")?"Celular salvo":"Gere um código");
  info.setText(sec>0?"Compare o identificador e digite o código em até "+sec+" s":Hub.memory(this));
  timer.postDelayed(this::tick,1000);
 }
 void settings(){
  String[] names={"Opções do desenvolvedor","Configurações do Android","Wi-Fi","Aplicativos","Sobre o dispositivo","Memória e endereço IP"};
  String[] actions={Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,Settings.ACTION_SETTINGS,Settings.ACTION_WIFI_SETTINGS,Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS,Settings.ACTION_DEVICE_INFO_SETTINGS};
  new AlertDialog.Builder(this).setTitle("Neste aparelho").setItems(names,(d,i)->{
   if(i==5){String s=Hub.memory(this);try{for(java.net.InterfaceAddress a:Link.lanes())s+="\n"+a.getAddress().getHostAddress();}catch(Exception ignored){}
    new AlertDialog.Builder(this).setMessage(s).setPositiveButton("OK",null).show();return;}
   try{startActivity(new Intent(actions[i]));}catch(Exception e){Toast.makeText(this,"Menu indisponível neste sistema",1).show();}
  }).show();
 }
 void confirm(String title,Runnable action){
  new AlertDialog.Builder(this).setMessage(title).setNegativeButton("Cancelar",null).setPositiveButton("Confirmar",(d,i)->action.run()).show();
 }
 EditText field(String hint,int type){
  EditText e=new EditText(this);e.setHint(hint);e.setSingleLine();e.setGravity(17);e.setInputType(type);e.setTextSize(19);body.addView(e,-1,dp(60));return e;
 }
 void phone(){
  p.edit().putBoolean("phone",true).apply();
  boolean saved=p.contains("token");
  page(2,saved?"Seu projetor":"Encontrar projetor");
  if(!saved){
   label("Confira se o identificador acima é o mesmo da projeção antes de digitar o código.",15,white);
   pin=field("Código de 6 dígitos",2);
   button(row(),"Conectar",true,()->{
    String c=pin.getText().toString();
    if(!c.matches("[0-9]{6}")||identity.isEmpty()){status.setText("Encontre o projetor e confira o código");return;}
    send("pair",c);
   });
  }else{
   LinearLayout r=row();key(r,"Anterior","prev");button(r,"Play / Pausa",true,()->command("play"));key(r,"Próximo","next");
   r=row();key(r,"Vol −","-");key(r,"Mudo","mute");key(r,"Vol +","+");
   button(row(),"Memória disponível",false,()->command("ram"));
  }
  ip=field("IP opcional",1);
  LinearLayout r=row();button(r,"Buscar",false,()->search(ip.getText().toString().trim()));
  if(saved)button(r,"Esquecer",false,()->confirm("Apagar o vínculo deste celular?",()->{
   p.edit().remove("token").remove("id").remove("ip").apply();identity=address="";phone();
  }));
  button(row(),"Trocar modo",false,()->{p.edit().putBoolean("phone",false).apply();choose();});
  if(saved){identity=p.getString("id","");address=p.getString("ip","");command("ping");}
  else search("");
 }
 void key(LinearLayout r,String title,String op){button(r,title,false,()->command(op));}
 void search(String manual){
  int v=++version;status.setText("Procurando na rede…");identity=address="";
  String saved=p.getString("id","");
  work.execute(()->{
   try{
    String[] found=Link.find(saved,manual);
    runOnUiThread(()->{if(v!=version)return;address=found[0];identity=found[1];
     if(saved.isEmpty())status.setText("Identificador   "+identity.substring(0,10));
     else send("ping",p.getString("token",""));
    });
   }catch(Exception e){runOnUiThread(()->{if(v==version)status.setText("Confira a rede ou digite o IP e toque em Buscar");});}
  });
 }
 void command(String op){if(address.isEmpty())search("");else send(op,p.getString("token",""));}
 void send(String op,String auth){
  int v=version;String dest=address,expected=identity;
  work.execute(()->{
   try{
    String result=Link.request(dest,expected,auth,op);
    runOnUiThread(()->{
     if(v!=version)return;
     if(op.equals("pair")&&result.matches("[A-F0-9]{64}")){
      p.edit().putString("token",result).putString("id",expected).putString("ip",dest).apply();phone();
     }else{status.setText(result);if(op.equals("ping"))p.edit().putString("ip",dest).apply();}
    });
   }catch(Exception e){runOnUiThread(()->{if(v!=version)return;
    if(!op.equals("pair")&&dest.equals(p.getString("ip",""))){p.edit().remove("ip").apply();search("");}
    else status.setText("Sem resposta. Toque em Buscar.");
   });}
  });
 }
 protected void onDestroy(){version++;timer.removeCallbacksAndMessages(null);work.shutdownNow();super.onDestroy();}
}
