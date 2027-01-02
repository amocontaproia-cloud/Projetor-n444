package dev.lusecurity.hymini;
final class Keys {
 static final byte[] descriptor=bytes(
  5,1,9,6,161,1,133,1,5,7,25,224,41,231,21,0,37,1,117,1,149,8,129,2,
  149,1,117,8,129,1,149,6,117,8,21,0,37,101,5,7,25,0,41,101,129,0,192,
  5,12,9,1,161,1,133,2,21,0,38,255,3,25,0,42,255,3,117,16,149,1,129,0,192);
 static byte[] bytes(int... ns){byte[] b=new byte[ns.length];for(int i=0;i<b.length;i++)b[i]=(byte)ns[i];return b;}
 static byte[] report(String op){
  switch(op){
   case "up":return key(82);case "down":return key(81);case "left":return key(80);case "right":return key(79);
   case "ok":return key(40);case "menu":return key(101);case "esc":return key(41);
   case "home":return bytes(35,2);case "back":return bytes(36,2);
   case "play":return bytes(205,0);case "next":return bytes(181,0);case "prev":return bytes(182,0);
   case "ff":return bytes(179,0);case "rew":return bytes(180,0);case "stop":return bytes(183,0);
   default:return null;
  }
 }
 static byte[] key(int usage){return bytes(0,0,usage,0,0,0,0,0);}
}
