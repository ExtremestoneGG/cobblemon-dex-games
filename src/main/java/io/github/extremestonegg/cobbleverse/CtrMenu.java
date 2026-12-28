package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.*;
import static org.lwjgl.glfw.GLFW.*;

/** A separate, horizontally scrollable shelf for the two 3DS LCDs. */
final class CtrMenu extends DeviceMenu {
    private static final int WHITE=0xffffff,INK=0x404955,TEXT=0x626e79,AQUA=0x13c8ae;
    private static final int COL=63,ROWS=2,COUNT=CtrGame.values().length;
    private static final int MAX=Math.max(0,((COUNT+ROWS-1)/ROWS-3)*COL);
    private static final String[] SHORT={"X","Y","OR","AS","S","M","US","UM"};
    private static final int[] COLORS={0x288adc,0xd94760,0xcf4340,0x196caf,0xf59c16,0x565ab1,0xe27518,0x7555bd};
    private final EnumSet<CtrGame> games=EnumSet.noneOf(CtrGame.class);
    private final EnumSet<CtrGame> updates=EnumSet.noneOf(CtrGame.class);
    private final int[][] icons=new int[COUNT][];
    private CtrGame game;
    private boolean help,scanning;
    private CtrGuide guide;
    private java.util.concurrent.CompletableFuture<CtrNotebook> pending;
    private int phase;
    void showBook(CtrNotebook book,int species){
        guide=new CtrGuide(book,ui,client.player.isCreative(),species);reset();
    }
    void access(boolean scan){
        if(pending!=null||!games.contains(game))return;
        var link=CobbleverseClient.dexLink(GameProfile.of(game));
        pending=CtrNotebook.request(root,client.player.getUuid(),game,link==null?null:link.verifiedRoster());
        scanning=scan;phase=0;reset();
    }
    @Override public void tick(){
        super.tick();
        if(client.currentScreen!=this||pending==null)return;
        if(!pending.isDone()){if(++phase%4==0)dirty=true;return;}
        var book=pending.getNow(null);
        pending=null;reset();
        if(book==null){CampaignNotice.show("Could not read the save for "+game.title+". Please try again.");return;}
        if(scanning)CtrScanner.start(client,book);
        else showBook(book,0);
    }
    private int scroll;
    CtrMenu(Path root,UUID owner,CtrGame last){
        super(true,root,owner,null);
        for(var g:CtrGame.values())if(g.installed(root)){
            games.add(g);
            if(CtrUpdate.present(root,g))updates.add(g);
            try{icons[g.ordinal()]=readIcon(g.rom(root));}catch(IOException ignored){}
        }
        game=games.contains(last)||games.isEmpty()?last:games.iterator().next();
        reveal();
    }
    // The icon stays in RAM. Read only the public 48x48 SMDH icon in an approved local CCI.
    private static int[] readIcon(Path file)throws IOException{
        try(var f=new RandomAccessFile(file.toFile(),"r")){
            f.seek(0x120);long base=Integer.toUnsignedLong(Integer.reverseBytes(f.readInt()))*512;
            f.seek(base+0x1a0);long fs=base+Integer.toUnsignedLong(Integer.reverseBytes(f.readInt()))*512;
            for(int i=0;i<10;i++){
                f.seek(fs+i*16);
                if(f.readLong()!=0x69636f6e00000000L)continue;
                long pos=fs+512+Integer.toUnsignedLong(Integer.reverseBytes(f.readInt()));
                if(Integer.reverseBytes(f.readInt())<0x36c0)return null;
                f.seek(pos);if(f.readInt()!=0x534d4448)return null;
                f.seek(pos+0x24c0);
                byte[] b=new byte[4608];f.readFully(b);
                int[] icon=new int[2304];
                for(int i2=0;i2<icon.length;i2++){
                    int t=i2%64,x=i2/64%6*8+(t&1)+((t>>1)&2)+((t>>2)&4);
                    int y=i2/384*8+((t>>1)&1)+((t>>2)&2)+((t>>3)&4);
                    int v=(b[i2*2]&255)|((b[i2*2+1]&255)<<8);
                    icon[y*48+x]=((v>>11)*255/31<<16)|(((v>>5)&63)*255/63<<8)|(v&31)*255/31;
                }
                return icon;
            }
            return null;
        }
    }
    void portrait(net.minecraft.client.util.math.MatrixStack m){if(guide!=null)guide.draw(m);}
    boolean inGuide(){return guide!=null;}
    boolean swipe(int p){int y=p/256;return pending==null&&!help&&y>=218&&y<345;}
    void drag(int dx,int dy){if(guide!=null)guide.drag(dy);else drag(dx);}
    void drag(int dx){scroll=Math.clamp(scroll+dx,0,MAX);}
    void snap(){scroll=Math.clamp((scroll+COL/2)/COL*COL,0,MAX);}
    private void reveal(){
        int col=game.ordinal()/ROWS*COL;
        scroll=Math.clamp(scroll,Math.max(0,col-2*COL),Math.min(MAX,col));
    }
    private void select(int i){
        game=CtrGame.values()[Math.floorMod(i,COUNT)];reveal();reset();PortableSound.play("switch");
    }
    void page(int d){if(guide!=null)guide.move(d);else if(!help&&pending==null)select(game.ordinal()+d);}
    boolean backHome(){
        if(guide!=null&&guide.back()){reset();return true;}
        if(!help&&pending==null&&guide==null)return false;
        pending=null;guide=null;help=false;reset();return true;
    }
    private void round(int x,int y,int w,int h,int c){
        for(int i=0;i<5;i++){
            int cut=switch(i){case 0->5;case 1->3;case 2->2;default->1;};
            ui.fill(x+cut,y+i,w-cut*2,1,c);ui.fill(x+cut,y+h-1-i,w-cut*2,1,c);
        }
        ui.fill(x,y+5,w,h-10,c);
    }
    private void icon(int i,int x,int y,int size){
        int[] image=icons[i];
        if(image==null){
            ui.tile(x,y,size,size,0xd6dce2);
            ui.tile(x+1,y+1,size-2,size-2,0xeef1f5);
            int sc=size>48?3:2;
            ui.text(SHORT[i],x+size/2-3*SHORT[i].length()*sc,y+size/2-4*sc,TEXT,sc);
            ui.fill(x+size/4,y+size-6,size/2,2,COLORS[i]);return;
        }
        int sc=size/48;
        for(int j=0;j<48;j++){
            int margin=j==0||j==47?3:j==1||j==46?1:0;
            for(int k=margin;k<48-margin;k++)
                ui.fill(x+k*sc,y+j*sc,sc,sc,image[j*48+k]);
        }
    }
    private void brackets(int x,int y,int w,int h,int color){
        for(int i=0;i<4;i++){
            int a=(i&1)==0?x:x+w-3,b=i<2?y:y+h-3;
            ui.fill(a,i<2?b+2:b-9,3,10,color);
            ui.fill((i&1)==0?a+2:a-9,b,10,3,color);
        }
    }
    private void upper(){
        var now=LocalDateTime.now();
        ui.fill(-32,0,320,192,0xedeff3);
        for(int j=0;j<4;j++)for(int i=0;i<7;i++){
            int x=-31+46*i,y=4+j*46;
            round(x,y,41,40,0xe7ebef);round(x+1,y+1,39,38,0xf3f5f7);
        }
        ui.fill(-32,0,320,21,0xf8fafc);
        for(int k=0;k<4;k++)ui.fill(-24+4*k,13-k*3,3,3+k*3,0x2aafcb);
        ui.tile(-5,5,64,12,0x289ad7);ui.center("DEX3DS",27,8,WHITE);
        ui.text(String.format(Locale.ROOT,"%02d/%02d  %02d:%02d",now.getDayOfMonth(),now.getMonthValue(),now.getHour(),now.getMinute()),178,7,INK);
        ui.tile(255,6,21,10,TEXT);ui.fill(276,9,2,4,TEXT);ui.fill(257,8,17,6,0x33c4da);
        int i=game.ordinal();
        round(74,30,108,106,0xcbd1d8);round(74,27,108,106,WHITE);
        icon(i,80,32,96);
        String name=game.title.toUpperCase(Locale.ROOT);
        ui.text(name,128-name.length()*6,144,INK,2);
        ui.fill(-32,169,320,23,0xf9fafb);
        ui.center(!games.contains(game)?"NO CARTRIDGE":updates.contains(game)?"UPDATE  "+game.updateVersion:"LOCAL CARTRIDGE",128,177,TEXT);
    }
    private void key(int id,int x,int y,int w,int h,String label,int ink){
        ui.target(id,x,y,w,h);
        boolean hot=ui.hot(id);
        int top=y+(hot&&ui.down==id?1:0);
        ui.tile(x,y+2,w,h-1,0xabb5bf);
        ui.tile(x,top,w,h-1,hot?0xccfff1:WHITE);
        ui.fill(x+2,top+h-5,w-4,3,hot?AQUA:0xe2e7eb);
        ui.center(label,x+w/2,top+h/2-4,id<0?0xaab2bc:ink);
    }
    void home(){
        if(guide!=null){guide.paint();return;}
        upper();
        ui.fill(0,192,256,192,0xe8ebef);
        ui.fill(0,192,256,24,0xf9fbfc);
        if(pending!=null){
            ui.center("READING POKEDEX",128,264,INK);
            for(int i=0;i<4;i++)ui.tile(100+i*16,289,10,10,phase/4%4==i?AQUA:0xb5c7d3);
            key(9,8,350,240,26,"BACK",TEXT);return;
        }
        if(help){
            ui.center("CONTROLS",128,201,INK);
            String[] hint={"WASD   D-PAD AND ANALOG STICK","E  X     Q  Y     1  L     3  R","MOUSE   A / B   AND TOUCH BELOW","WHEEL  ZOOM    SHIFT   ANGLE","Z   2X SPEED        ESC   BACK","P   PARTY AND DEX    S   SCAN"};
            for(int i=0;i<hint.length;i++)ui.text(hint[i],15,228+i*19,INK);
            key(5,9,350,238,28,"BACK",TEXT);return;
        }
        boolean ok=games.contains(game);
        key(5,3,194,47,19,"HELP",0x198bb0);
        key(ok?30:-1,53,194,68,19,"POKEDEX",0x237faf);
        key(ok?31:-1,124,194,66,19,"SCAN",0x148573);
        key(6,193,194,60,19,"EXIT",TEXT);
        for(int i=0;i<COUNT;i++){
            int x=38+(i/ROWS)*COL-scroll,y=221+i%2*61;
            if(x< -23||x>223)continue;
            int action=10+i;
            ui.target(action,Math.max(23,x),y,Math.min(233,x+56)-Math.max(23,x),56);
            int dy=ui.down==action?2:0;
            round(x,y+2,55,55,0xbac2cb);round(x,y+dy,55,55,WHITE);
            icon(i,x+4,y+4+dy,48);
            if(i==game.ordinal()||ui.hot(action))brackets(x-2,y-2,60,60,ui.hot(action)?0x09bca2:0x38dab5);
        }
        ui.fill(0,216,24,127,0xe8ebef);ui.fill(232,216,24,127,0xe8ebef);
        for(int n=0;n<2;n++){
            int x=n==0?0:233;
            boolean yes=n==0?scroll>0:scroll<MAX;
            if(yes)ui.target(7+n,x,220,23,121);
            for(int j=-6;j<=6;j++)ui.fill(x+7+(n==0?Math.abs(j):6-Math.abs(j)),280+j,3,1,!yes?0xc4cbd1:ui.hot(7+n)?AQUA:TEXT);
        }
        ui.fill(38,344,180,3,0xc8cfd6);
        ui.fill(38+scroll*45/Math.max(1,MAX),344,135,3,0x77bfc0);
        key(ok?3:-1,5,352,119,27,"PROJECT",0x337da8);
        key(ok?4:-1,130,352,121,27,"ON DEX3DS",0x148573);
    }
    void homeAction(int key){
        if(pending!=null){if(key==9)back();return;}
        if(guide!=null){if(key==100)back();else{guide.press(key);reset();}return;}
        if(key==30||key==31){access(key==31);return;}
        if(key>=10){select(key-10);return;}
        if(key==7||key==8){drag(key==7?-COL:COL);snap();dirty=true;PortableSound.play("tick");return;}
        if((key==3||key==4)&&games.contains(game)){
            PortableSound.play("confirmation");CobbleverseClient.openCtr(client,key==4,game);
        }
        if(key==5){help=!help;reset();}
        if(key==6)close();
    }
    void homeKey(int key){
        if(pending!=null)return;
        if(guide!=null){if(guide.key(key))reset();return;}
        if(help){if(key==GLFW_KEY_ENTER||key==GLFW_KEY_SPACE)homeAction(5);return;}
        switch(key){
            case GLFW_KEY_P,GLFW_KEY_S->access(key==GLFW_KEY_S);
            case GLFW_KEY_LEFT,GLFW_KEY_Q->page(-2);
            case GLFW_KEY_RIGHT,GLFW_KEY_E->page(2);
            case GLFW_KEY_ENTER,GLFW_KEY_SPACE,GLFW_KEY_H->homeAction(4);
            case GLFW_KEY_DOWN,GLFW_KEY_UP->select(game.ordinal()^1);
        }
    }
}
