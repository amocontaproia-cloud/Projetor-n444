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
 LocalNetwork localNetwork;
 final LiveKeyboard live = new LiveKeyboard(this);
 final AdbMode adb = new AdbMode(this);
 SharedPreferences p;
 LinearLayout body;
 TextView status,code,info;
 EditText pin;
 Button connect;
 boolean busy;
 String manual="";
 TextView heading;
 boolean wide,tv;
 String address="",identity="";
 String exportText;
 final ThreadPoolExecutor work=new ThreadPoolExecutor(1,1,15,TimeUnit.SECONDS,
    new ArrayBlockingQueue<>(32),r->new Thread(r,"HY-Local"),(r,e)->{
      if(!e.isShutdown())message("Aguarde o projetor responder");
    });
 boolean visible(){return foreground==this&&!isFinishing()&&!isDestroyed();}
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(request==CrashLog.EXPORT){
   String copy=exportText;exportText=null;
   if(result==RESULT_OK&&data!=null)CrashLog.save(this,data.getData(),copy);
  }
 }
 Handler timer=new Handler(Looper.getMainLooper());
 int screen,version;
 boolean searching,waiting,confirmed;
 Discovery finder;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 public void onCreate(Bundle b){
  super.onCreate(b);localNetwork=new LocalNetwork(this);p=getSharedPreferences("hy",0);Hub.migrate(p);
  Configuration c=getResources().getConfiguration();
  wide=c.screenWidthDp>=600;
  tv=(c.uiMode&15)==4||!getPackageManager().hasSystemFeature("android.hardware.touchscreen");
  getWindow().setStatusBarColor(dark);getWindow().setNavigationBarColor(dark);
  work.allowCoreThreadTimeOut(true);
  live.restore(getLastNonConfigurationInstance());
  if(p.getBoolean("host",false))host();
  else if(p.getBoolean("phone",false))phone();
  else if(tv)host();
  else phone();
 }
 void page(int n,String title){
  localNetwork.stop();
  live.reset();
  adb.reset();
  if(n!=2||!p.contains("token"))live.detach();
  if(n!=2&&keyboard!=null){keyboard.close();keyboard=null;}
  if(finder!=null)finder.stopped=true;
  work.getQueue().clear();
  searching=waiting=confirmed=false;
  version++;screen=n;timer.removeCallbacksAndMessages(null);
  busy=false;connect=null;pin=null;
  if(n==2&&p.contains("token")){
   body=null;heading=null;code=null;info=null;
   return; // Remote owns the entire window. Never inflate a throwaway pairing page.
  }
  ScrollView sc=new ScrollView(this);sc.setFillViewport(true);
  sc.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff101720,dark,0xff101720}));
  body=new LinearLayout(this);body.setOrientation(1);body.setGravity(17);
  int pad=dp(Math.max(18,(getResources().getConfiguration().screenWidthDp-(wide?480:380))/2));
  body.setPadding(pad,dp(24),pad,dp(24));sc.addView(body);setContentView(sc);
  heading=label(title,n==1?22:27,white);
  status=label("",16,0xffbcd0df);status.setVisibility(View.GONE);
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
  GradientDrawable focus=shape(0xff21364c);focus.setStroke(dp(2),blue);
  bg.addState(new int[]{android.R.attr.state_focused},focus);
  bg.addState(new int[]{},shape(main?blue:0xff213043));b.setBackground(bg);
  b.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_focused},{}},new int[]{white,main?dark:white}));
  b.setOnFocusChangeListener((v,f)->v.animate().scaleX(f?1.02f:1).scaleY(f?1.05f:1).setDuration(120).start());
  b.setOnClickListener(v->fn.run());
  LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(0,-2,1);l.setMargins(dp(5),dp(6),dp(5),dp(6));r.addView(b,l);return b;
 }
 void choose(){
  AdbService.stop(this);
  page(0,"Onde você está?");
  message("Use a mesma rede Wi-Fi nos dois aparelhos.");
  LinearLayout r=row();
  Button h=button(r,"No projetor",tv,this::host);
  Button f=button(wide?r:row(),"No celular",!tv,this::phone);
  if(tv)h.requestFocus();
 }
 void host(){
  AdbService.stop(this);
  p.edit().putBoolean("host",true).putBoolean("phone",false).apply();
  page(1,"Código de conexão");
  if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0 && !p.getBoolean("asked",false)){
   p.edit().putBoolean("asked",true).apply();requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
  }
  try{if(!Hub.ready)startService(new Intent(this,Hub.class));}catch(Exception e){Hub.status="Início bloqueado pelo Android";}
  if(!p.contains("guest")&&Hub.until<=SystemClock.elapsedRealtime())Hub.generate();
  code=label("",wide?88:56,white);
  code.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));
  code.setSingleLine();code.setAutoSizeTextTypeUniformWithConfiguration(20,wide?88:56,2,2);
  code.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(wide?135:98)));
  info=label("",16,0xffafc5df);
  LinearLayout actions=row();
  button(actions,"Ativar controle",true,()->confirm("Ative HY Mini Controle em Acessibilidade neste projetor. O serviço pode ler a janela ativa e executar os comandos do celular pareado. Não envia o conteúdo dos campos ao celular.",()->{
   Access.show(this);
  })).requestFocus();
  button(actions,"Teclado",false,()->KeyboardSetup.show(this));
  button(actions,"Opções",false,this::hostMenu);
  tick();
 }
 void message(String text){if(status==null||isDestroyed()||isFinishing())return;status.setVisibility(View.VISIBLE);status.setText(text);}
 Button optionsButton(String name,Runnable fn){
  LinearLayout r=row();r.setPadding(0,dp(15),0,0);
  Button b=button(r,name,false,fn);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(170),dp(48));
  b.setLayoutParams(lp);b.setTextSize(16);return b;
 }
 void hostMenu(){
  new AlertDialog.Builder(this).setItems(new String[]{"Novo código","Ver endereço IP","Ajustes do Android","Desvincular celular","Desligar servidor","Diagnóstico"},(d,i)->{
   if(i==5)CrashLog.show(this);
   if(i==0){Hub.generate();tick();}
   if(i==1)showIp();
   if(i==2)settings();
   if(i==3)confirm("Remover o celular salvo?",()->{p.edit().remove("guest").apply();Hub.generate();tick();});
   if(i==4){p.edit().putBoolean("host",false).apply();stopService(new Intent(this,Hub.class));choose();}
  }).show();
 }
 void showIp(){
  int epoch=version;
  work.execute(()->{
  String value="";
  try{
   android.net.ConnectivityManager cm=getSystemService(android.net.ConnectivityManager.class);
   android.net.LinkProperties props=cm.getLinkProperties(cm.getActiveNetwork());
   if(props!=null)for(android.net.LinkAddress a:props.getLinkAddresses())
    if(a.getAddress() instanceof java.net.Inet4Address && a.getAddress().isSiteLocalAddress())value+=a.getAddress().getHostAddress()+"\n";
  }catch(Exception ignored){}
  if(value.isEmpty())try{for(java.net.InterfaceAddress a:Link.lanes())value+=a.getAddress().getHostAddress()+"\n";}catch(Exception ignored){}
  String result=value.isEmpty()?"Confira a conexão Wi-Fi":value.trim();
  runOnUiThread(()->{if(visible()&&epoch==version)new AlertDialog.Builder(this).setTitle("IP do projetor").setMessage(result).setPositiveButton("OK",null).show();});
  });
 }
 private final Runnable countdown=this::tick;
 void tick(){
  timer.removeCallbacks(countdown);
  if(screen!=1||isFinishing()||isDestroyed())return;
  long sec=(Hub.until-SystemClock.elapsedRealtime())/1000;
  String c=Hub.code;
  boolean active=sec>0&&c.length()==6;
  String id=Link.shortId(Hub.id);
  heading.setText(active?"Código de conexão":"HY Mini");
  code.setText(!Hub.ready?"…":active?c.substring(0,3)+" "+c.substring(3):p.contains("guest")?"Celular salvo":"Expirado");
  info.setText(!Hub.ready?Hub.status:active?"ID  "+id+"     ·     "+String.format(java.util.Locale.US,"%d:%02d",sec/60,sec%60):p.contains("guest")?(Control.active==null?"Ative o controle para navegar":"Controle ativo"):"Em Opções, escolha Novo código");
  if(Hub.ready&&!Hub.status.isEmpty())message(Hub.status);else status.setVisibility(View.GONE);
  if(visible())timer.postDelayed(countdown,Hub.ready?(active?2000:5000):500);
 }
 void settings(){
  String[] names={"Opções do desenvolvedor","Configurações do Android","Wi-Fi","Aplicativos","Sobre o dispositivo","Memória e endereço IP"};
  String[] actions={Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,Settings.ACTION_SETTINGS,Settings.ACTION_WIFI_SETTINGS,Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS,Settings.ACTION_DEVICE_INFO_SETTINGS};
  new AlertDialog.Builder(this).setTitle("Neste aparelho").setItems(names,(d,i)->{
   if(i==5){message(Hub.memory(this));showIp();return;}
   try{startActivity(new Intent(actions[i]));}catch(Exception e){Toast.makeText(this,"Menu indisponível neste sistema",1).show();}
  }).show();
 }
 void confirm(String title,Runnable action){
  new AlertDialog.Builder(this).setMessage(title).setNegativeButton("Cancelar",null).setPositiveButton("Confirmar",(d,i)->action.run()).show();
 }
 void phone(){
  p.edit().putBoolean("phone",true).apply();
  boolean saved=p.contains("token");
  page(2,saved?"Seu projetor":"Conectar ao projetor");
  if(!saved){
   address=identity=manual="";
   pin=new EditText(this);pin.setHint("000000");pin.setTextSize(34);pin.setGravity(17);
   pin.setSingleLine();pin.setInputType(2);pin.setLetterSpacing(.16f);pin.setTextColor(white);pin.setHintTextColor(0xff748594);
   pin.setBackground(shape(0xff1a2533));pin.setContentDescription("Código de seis dígitos");
   pin.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(6)});
   pin.setImeOptions(6);pin.setOnEditorActionListener((v,a,e)->{if(a==6){pair();return true;}return false;});
   LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(-1,dp(84));l.setMargins(dp(5),dp(20),dp(5),dp(10));body.addView(pin,l);
   connect=button(row(),"Conectar",true,this::pair);
   body.removeView(status);body.addView(status);
   message("Digite o código que aparece na projeção.");
   optionsButton("Opções",this::phoneMenu);
   search("",false);
  }else{
   new Remote(this);
   if(visible())AdbService.start(this,false,0);
   localNetwork.start();
   search("",false);
  }
 }
 void phoneMenu(){
  boolean saved=p.contains("token");
  java.util.LinkedHashMap<String,Runnable> actions = new java.util.LinkedHashMap<>();
  if(!saved)actions.put("No projetor",this::host);
  if(saved){
   actions.put("Internet ADB", adb::settings);
   actions.put("Teclado do projetor",()->InputChoice.menu(this));
   actions.put("Teclado Bluetooth", this::bluetooth);
   actions.put("Diagnóstico do projetor", () -> command("report"));
   actions.put("Memória disponível", () -> command("ram"));
  }
  actions.put("Diagnóstico",()->CrashLog.show(this));
  actions.put("Conectar por IP", this::manualDialog);
  actions.put("Buscar novamente", () -> search("",false));
  if(saved)actions.put("Trocar modo", () -> {
   p.edit().putBoolean("phone",false).apply();
   choose();
  });
  if(saved){
   actions.put("Recentes", () -> command("recent"));
   actions.put("Configurações rápidas", () -> command("quick"));
   actions.put("Wi-Fi", () -> command("wifi"));
   actions.put("Opções de desenvolvedor", () -> command("dev"));
   actions.put("Retroceder", () -> command("rew"));
   actions.put("Avançar", () -> command("ff"));
   actions.put("Parar mídia", () -> command("stop"));
   actions.put("Notificações", () -> command("notice"));
   actions.put("Voltar via Esc", () -> {
    if(!adb.handle("esc") && (keyboard==null || !keyboard.send("esc")))
     message("Conecte o teclado Bluetooth ou o ADB");
   });
   actions.put("Esquecer projetor", this::forget);
  }
  String[] labels = actions.keySet().toArray(new String[0]);
  new AlertDialog.Builder(this).setItems(labels, (d,i) -> actions.get(labels[i]).run()).show();
 }
 void forget(){
  confirm("Apagar o vínculo deste celular?",()->{
   live.clearDraft();
   p.edit().remove(InputChoice.AUTO).apply();
   adb.forget();
   p.edit().remove("token").remove("id").remove("ip").apply();phone();
  });
 }
 void manualDialog(){
  EditText field=new EditText(this);field.setHint("192.168.0.10");field.setSingleLine();field.setGravity(17);
  field.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789."));
  field.setText(manual);
  new AlertDialog.Builder(this).setTitle("IP do projetor").setMessage("No projetor, abra Opções e escolha Ver endereço IP.")
   .setView(field).setNegativeButton("Cancelar",null).setPositiveButton("Buscar",(d,i)->{
    String value=field.getText().toString().trim();
    if(value.isEmpty()){message("Digite o IP do projetor em Opções.");return;}
    search(value,false);
   }).show();
 }
 void state(boolean working,String title){
  busy=working;
  if(connect!=null){connect.setEnabled(!working);connect.setText(working?title:"Conectar");}
 }
 void pair(){
  if(busy||!visible()||pin==null||p.contains("token"))return;
  getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(pin.getWindowToken(),0);
  String c=pin.getText().toString();
  if(!c.matches("[0-9]{6}")){pin.setError("Digite os seis números");message("Faltam números no código."+(identity.isEmpty()?"":"  ·  ID "+identity.substring(0,10)));return;}
  if(searching){waiting=true;state(true,"Buscando…");return;}
  if(identity.isEmpty()){search(manual,true);return;}
  if(!confirmed){
   int v=version;
   new AlertDialog.Builder(this).setTitle("ID  "+Link.shortId(identity))
    .setMessage("É o mesmo ID da projeção?").setNegativeButton("Cancelar",null)
    .setPositiveButton("Sim, conectar",(d,i)->{if(v==version){confirmed=true;pair();}}).show();
   return;
  }
  send("pair",c);
 }
 void key(LinearLayout r,String title,String op){button(r,title,false,()->command(op));}
 // Wi-Fi callbacks may arrive even while the paired peer remains reachable.
 void checkLocalNetwork(){
  if(searching||!visible())return;
  if(address.isEmpty()||identity.isEmpty()){search("",false);return;}
  final int v=version;
  String dest=address, expected=identity, auth=p.getString("token","");
  work.execute(()->{
   try{
    if(Link.request(dest,expected,auth,"ping").startsWith("Conectado"))return;
   }catch(Exception ignored){}
   runOnUiThread(()->{if(v==version&&screen==2&&!searching)search("",false);});
  });
 }
 void search(String ip,boolean pairing){
  live.reset();
  adb.reset();
  if(finder!=null)finder.stopped=true;
  work.getQueue().clear();
  Discovery find=new Discovery(this);finder=find;
  int v=++version;manual=ip;address=identity="";
  searching=true;waiting=pairing;confirmed=false;
  state(pairing,"Buscando…");message(ip.isEmpty()?"Procurando no Wi-Fi…":"Verificando o endereço…");
  String saved=p.getString("id",""),last=p.getString("ip","");
  work.execute(()->{
   try{
    String[] found=find.find(saved,ip,last);
    runOnUiThread(()->{
     if(v!=version||isFinishing()||isDestroyed())return;
     searching=false;address=found[0];identity=found[1];state(false,"");
     if(!saved.isEmpty()){send("ping",p.getString("token",""));return;}
     message("Projetor encontrado   ·   ID "+Link.shortId(identity));
     if(waiting){waiting=false;if(visible())pair();}
    });
   }catch(Exception e){runOnUiThread(()->{
    if(v!=version||isFinishing()||isDestroyed())return;searching=waiting=false;state(false,"");message(reason(e));
   });}
  });
 }
 String reason(Exception e){
  if(e instanceof IllegalArgumentException||e instanceof java.net.UnknownHostException)return "IP inválido. Confira os quatro números.";
  if(e instanceof Link.Failure && e.getMessage()!=null && e.getMessage().startsWith("Rede"))return "Sem resposta. Confira o IP, Wi-Fi e isolamento de clientes.";
  if(e instanceof Link.Failure)return e.getMessage();
  if(e instanceof javax.net.ssl.SSLException)return "TLS · "+Link.detail(e);
  if(e instanceof java.net.SocketTimeoutException)return "Tempo esgotado. Confira o Wi-Fi e se o projetor está ligado.";
  if(e instanceof java.net.ConnectException)return "Conexão recusada. Abra o HY Mini no projetor.";
  return "Falha de rede ("+e.getClass().getSimpleName()+"). Tente Conectar por IP em Opções.";
 }
 Keyboard keyboard;
 static volatile Main foreground;
 @Override public void onBackPressed(){if(!live.back())super.onBackPressed();}
 @Override public Object onRetainNonConfigurationInstance(){return live.retain();}
 protected void onResume(){
  super.onResume();foreground=this;
  if(screen==1)tick();
  if(screen==2&&p.contains("token")){
   String known=p.getString("ip","");
   if(!searching&&(address.isEmpty()||(!known.isEmpty()&&!known.equals(address))))search("",false);
   live.resume();
   if(AdbService.enabled(p)){
    AdbService.start(this,false,0);
    AdbService.autoSelect(this);
    if(AdbService.status().startsWith("ADB ativo"))message(AdbService.status());
   }
  }
 }
 protected void onPause(){timer.removeCallbacks(countdown);live.pause();if(foreground==this)foreground=null;super.onPause();}
 void bluetooth(){
  if(Build.VERSION.SDK_INT<28){message("O celular precisa de Android 9 ou superior");return;}
  if(keyboard==null)keyboard=new Keyboard(this);
  keyboard.menu();
 }
 public void onRequestPermissionsResult(int r,String[] keys,int[] results){
  super.onRequestPermissionsResult(r,keys,results);
  if(r==31){
   if(results.length==2&&results[0]==0&&results[1]==0)bluetooth();
   else message("Permita Dispositivos próximos para usar o Bluetooth");
  }
 }
 void command(String op){
  if(!visible())return;
  if(adb.handle(op))return;
  if(keyboard!=null&&keyboard.send(op))return;
  if(searching){message("Buscando o projetor…");return;}if(address.isEmpty())search("",false);else send(op,p.getString("token",""));}
 void send(String op,String auth){
  int v=version;String dest=address,expected=identity;
  long sentAt=SystemClock.elapsedRealtime();
  boolean pairing=op.equals("pair");
  if(pairing){state(true,"Conectando…");message("Verificando o código…");}
  else if(op.equals("ping"))message("Conectando…");
  work.execute(()->{
   try{
    if(!pairing && SystemClock.elapsedRealtime()-sentAt>6000)return;
    String result=Link.request(dest,expected,auth,op);
    runOnUiThread(()->{
     if(v!=version||isFinishing()||isDestroyed())return;state(false,"");
     if(pairing&&result.matches("[A-F0-9]{64}")){
      p.edit().putString("token",result).putString("id",expected).putString("ip",dest).apply();phone();
     }else{
      if(!visible()&&(op.equals("report")||result.startsWith("LIST")||result.equals("Pareie novamente")))return;
      if(op.equals("report"))new AlertDialog.Builder(this).setTitle("Projetor").setMessage(result).setPositiveButton("OK",null).show();
      else if(result.startsWith("LIST"))Remote.list(this,result);
      else if(!result.equals("OK"))message(result.startsWith("Conectado")?"HY300 · Conectado":result);
      if(pairing){pin.setText("");pin.setError(result);message(result+"  ·  ID "+expected.substring(0,10));}
      if(result.equals("Pareie novamente"))forget();
      if(op.equals("ping")&&result.startsWith("Conectado")){
       p.edit().putString("ip",dest).apply();
       if(expected.equals(p.getString("id",""))){adb.verified(dest);live.verified(dest);if(AdbService.enabled(p)&&AdbService.status().startsWith("ADB ativo"))message(AdbService.status());}
      }
     }
    });
   }catch(Exception e){runOnUiThread(()->{
    if(v!=version||isFinishing()||isDestroyed())return;state(false,"");
    if(!pairing&&!op.equals("ping")&&manual.isEmpty()&&dest.equals(p.getString("ip",""))){p.edit().remove("ip").apply();search("",false);}
    else{message(reason(e));if(pairing){address=identity="";confirmed=false;}}
   });}
  });
 }
 protected void onDestroy(){live.destroy();localNetwork.stop();adb.destroy();if(keyboard!=null)keyboard.close();if(finder!=null)finder.stopped=true;version++;timer.removeCallbacksAndMessages(null);work.shutdownNow();super.onDestroy();}
}
