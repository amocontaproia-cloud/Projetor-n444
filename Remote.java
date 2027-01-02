package dev.lusecurity.hymini;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.*;

class Remote {
 Main a; LinearLayout panel;
 int dp(int n){return a.dp(n);}
 LinearLayout line(LinearLayout parent,int h){
  LinearLayout r=new LinearLayout(a);r.setGravity(17);parent.addView(r,-1,dp(h));return r;
 }
 GradientDrawable glass(int bg,int radius){
  GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{bg,bg-0x000e0e0e});
  g.setCornerRadius(dp(radius));g.setStroke(dp(1),0x30ffffff);return g;
 }
 void item(LinearLayout r,String op,String label,String text){
  if(op.isEmpty()){r.addView(new Space(a),new LinearLayout.LayoutParams(0,1,1));return;}
  TextView b=new TextView(a);
  b.setGravity(17);b.setContentDescription(label);b.setFocusable(true);
  b.setTextSize(op.equals("ok")?22:14);b.setTypeface(Typeface.DEFAULT_BOLD);
  b.setTextColor(op.equals("ok")?0xff16161a:op.contains("netflix")?0xffff5460:op.contains("prime")?0xff8bd7ff:0xffffffff);
  if(text!=null)b.setText(text);
  else{
   int id=a.getResources().getIdentifier("i_"+(op.equals("+")?"plus":op.equals("-")?"minus":op),"drawable",a.getPackageName());
   ImageView image=new ImageView(a);image.setImageResource(id);image.setScaleType(ImageView.ScaleType.CENTER);
   FrameLayout group=new FrameLayout(a);group.addView(image,-1,-1);
   style(group,r,op,label);return;
  }
  style(b,r,op,label);
 }
 void style(View b,LinearLayout r,String op,String label){
  b.setFocusable(true);b.setContentDescription(label);
  StateListDrawable d=new StateListDrawable();
  d.addState(new int[]{android.R.attr.state_pressed},glass(0xdd985554,23));
  d.addState(new int[]{android.R.attr.state_focused},glass(0xcc786969,23));
  d.addState(new int[]{},glass(op.equals("ok")?0xfff7f4ef:0xb4454549,op.equals("ok")?80:22));
  b.setBackground(d);b.setOnClickListener(v->{
   v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
   switch(op){
    case "options":a.phoneMenu();break;
    case "keyboard":type();break;
    case "power":a.confirm("Enviar Energia? Com ADB o projetor pode entrar em espera e perder a conexão.",()->a.command(op));break;
    default:a.command(op);
   }
  });
  LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(0,-1,1);l.setMargins(dp(4),dp(4),dp(4),dp(4));r.addView(b,l);
 }
 void add(LinearLayout r,String op,String name){item(r,op,name,null);}
 void type(){
  EditText input=new EditText(a);input.setHint("Digite aqui");input.setMaxLines(4);
  input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1500)});
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Teclado remoto")
   .setMessage("Selecione o campo no projetor. Enviar substitui o texto desse campo.")
   .setView(input).setNegativeButton("Cancelar",null).setPositiveButton("Enviar",(d,i)->a.command("text:"+input.getText())).create();
  input.requestFocus();dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);dialog.show();
 }
 Remote(Main main){
  a=main;
  FrameLayout root=new FrameLayout(a);root.setBackgroundColor(0xff1d1d21);
  int wallpaper=a.getResources().getIdentifier("rabbit","drawable",a.getPackageName());
  if(wallpaper!=0){
   ImageView img=new ImageView(a);img.setScaleType(ImageView.ScaleType.CENTER_CROP);
   img.setImageResource(wallpaper);root.addView(img,-1,-1);
  }
  View shade=new View(a);shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xcf000000,0x18000000,0x90000000}));root.addView(shade,-1,-1);
  ScrollView scroll=new ScrollView(a);scroll.setFillViewport(true);root.addView(scroll,-1,-1);
  LinearLayout base=new LinearLayout(a);base.setOrientation(1);base.setGravity(1);scroll.addView(base);
  int height=a.getResources().getConfiguration().screenHeightDp;
  int pad=Math.max(8,(a.getResources().getConfiguration().screenWidthDp-424)/2);
  base.setPadding(dp(pad),dp(8),dp(pad),dp(8));
  LinearLayout top=line(base,58);
  a.status=new TextView(a);a.status.setTextSize(15);a.status.setTextColor(Color.WHITE);a.status.setGravity(16);a.status.setPadding(dp(8),0,0,0);
  top.addView(a.status,new LinearLayout.LayoutParams(0,-1,3.6f));
  add(top,"power","Energia");add(top,"options","Opções");
  base.addView(new Space(a),new LinearLayout.LayoutParams(-1,dp(12),1));
  panel=new LinearLayout(a);panel.setOrientation(1);panel.setBackground(glass(0xad29292e,32));panel.setPadding(dp(9),dp(9),dp(9),dp(9));base.addView(panel,-1,-2);
  int h=Math.max(57,Math.min(78,(height-310)/6));
  LinearLayout middle=line(panel,h*3);
  LinearLayout nav=new LinearLayout(a);nav.setOrientation(1);middle.addView(nav,new LinearLayout.LayoutParams(0,-1,3.3f));
  LinearLayout r=line(nav,h);add(r,"","");add(r,"up","Cima");add(r,"","");
  r=line(nav,h);add(r,"left","Esquerda");item(r,"ok","OK","OK");add(r,"right","Direita");
  r=line(nav,h);add(r,"","");add(r,"down","Baixo");add(r,"","");
  LinearLayout vol=new LinearLayout(a);vol.setOrientation(1);middle.addView(vol,new LinearLayout.LayoutParams(0,-1,1));
  add(line(vol,h),"+","Aumentar volume");add(line(vol,h),"mute","Mudo");add(line(vol,h),"-","Diminuir volume");
  r=line(panel,58);add(r,"home","Início");add(r,"back","Voltar");add(r,"keyboard","Teclado");add(r,"menu","Menu");
  r=line(panel,58);add(r,"prev","Anterior");add(r,"play","Reproduzir ou pausar");add(r,"next","Próximo");add(r,"apps","Aplicativos");
  r=line(panel,56);item(r,"app:youtube","YouTube","YouTube");item(r,"app:netflix","Netflix","NETFLIX");item(r,"app:prime","Prime Video","prime");add(r,"settings","Ajustes");
  a.setContentView(root);
  a.live.attach(root);
 }
 static void list(Main a,String response){
  ArrayList<String> labels=new ArrayList<>(),packages=new ArrayList<>();
  for(String line:response.split("\n")){
   String[] entry=line.split("\t",2);
   if(entry.length==2){labels.add(entry[1]);packages.add(entry[0]);}
  }
  if(labels.isEmpty()){a.message("Nenhum app disponível");return;}
  new AlertDialog.Builder(a).setTitle("Aplicativos").setItems(labels.toArray(new String[0]),(d,i)->a.command("app:"+packages.get(i))).show();
 }
}
