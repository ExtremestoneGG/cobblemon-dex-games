package io.github.extremestonegg.cobbleverse;

import java.nio.file.Path;
import java.util.*;
import net.minecraft.client.util.math.MatrixStack;
import static org.lwjgl.glfw.GLFW.*;

/** Single LCD. Game cards choose a cartridge, the two large buttons choose how to play. */
final class CampaignScreen extends DeviceMenu {
    private static final int PREV=10,NEXT=11,EXIT=12,FLOAT=13,HAND=14,HIDE=15,DEX=16,SCAN=17;
    private static final String[] SHELVES={"GBA","GB","GBC"};
    private static final String[][] LABELS={{"EMERALD","RUBY","SAPPHIRE","FIRERED","LEAFGREEN"},
            {"RED","BLUE","YELLOW","GREEN"},{"GOLD","SILVER","CRYSTAL"}};
    private final boolean retract;
    private int selected,page;
    CampaignScreen(Path root,UUID owner,GameProfile active,boolean retract){
        super(false,root,owner,active);
        this.retract=retract;
        selected=initial();
    }
    private int initial(){
        if(active!=null)return GameProfile.GBA.indexOf(active);
        for(int i=0;i<5;i++)if(installed.contains(GameProfile.GBA.get(i)))return i;
        return 0;
    }
    private GameProfile game(int index){return page==0?GameProfile.GBA.get(index):null;}
    void project(MatrixStack stack){update(stack,1);}
    @Override boolean swipe(int p){return p/256>=26 && p/256<85;}
    @Override void page(int delta){
        page=Math.floorMod(page+delta,SHELVES.length);selected=page==0?initial():0;
        ui.focus=ui.hover=-1;dirty=true;PortableSound.play("switch");
    }
    private void select(int i){
        selected=i;dirty=true;PortableSound.play("select");
    }
    @Override void home(){
        int ink=ui.ink,card=ui.card;
        ui.tile(7,6,14,14,ink);ui.fill(9,8,10,10,ui.paper);ui.fill(12,11,4,4,ink);
        ui.text("DEXBOY",27,6,ink,2);
        ui.arrow(PREV,117,4,22,19,false);ui.center(SHELVES[page],158,10,ink);
        ui.arrow(NEXT,177,4,22,19,true);ui.button(EXIT,209,4,25,19,"X",false);
        int count=LABELS[page].length;
        for(int i=0;i<count;i++){
            int x=120-23*count+46*i+2,y=27;
            var g=game(i);
            boolean ok=g!=null&&installed.contains(g);
            boolean hot=ui.hot(i)&&ok;
            if(ok)ui.target(i,x,y,42,41);
            // The hover border disappears on pointer exit. Only a small marker represents selection.
            ui.tile(x,y+1,42,39,hot?ink:ui.shade);
            ui.tile(x+(hot?2:0),y+(hot?2:0),hot?38:42,hot?35:38,ok?card:ui.paper);
            var art=ok?icons(g):null;
            if(art!=null)ui.sprite(art,DexIcons.cover(g),hot?1:0,x+5,y+2,1);
            else{
                ui.center(LABELS[page][i].substring(0,Math.min(4,LABELS[page][i].length())),x+21,y+10,ui.muted);
                ui.center(ok?"...":"-",x+21,y+22,ui.muted);
            }
            if(i==selected && ok)for(int j=0;j<3;j++)ui.fill(x+18+j,y+41+j,7-2*j,1,ink);
        }
        var g=game(selected);
        boolean ok=g!=null&&installed.contains(g);
        ui.text(LABELS[page][selected],9,75,ink);
        String status=!ok?"UNAVAILABLE":g==active?"PLAYING":saved.contains(g)?"RESUME":"NEW GAME";
        ui.text(status,231-status.length()*6,75,ui.muted);
        ui.button(ok?FLOAT:-1,7,87,110,23,"PROJECT",true);
        ui.button(ok?HAND:-1,123,87,110,23,"ON DEXBOY",false);
        ui.fill(7,114,226,1,ui.shade);
        if(canBrowse){
            ui.button(DEX,7,119,139,23,"POKEDEX "+active.title().toUpperCase(Locale.ROOT),true);
            ui.button(SCAN,152,119,81,23,"SCAN",false);
        }else ui.center(waiting(),120,127,ui.muted);
        ui.text("PARTY "+team+"/6",8,147,ink);
        if(retract)ui.button(HIDE,135,143,98,16,"HIDE SCREEN",false);
        else ui.text("ESC EXIT",183,147,ink);
    }
    @Override void homeAction(int key){
        if(key>=0&&key<5){select(key);return;}
        switch(key){
            case PREV->page(-1);
            case NEXT->page(1);
            case EXIT->close();
            case HIDE->CobbleverseClient.retract(client);
            case DEX->{PortableSound.play("select");browse(0);}
            case SCAN->DexScanner.start(client,active,icons(active));
            case FLOAT,HAND->{
                var cart=game(selected);
                if(cart==null||!installed.contains(cart))return;
                changing=key==HAND;
                PortableSound.play("confirmation");CobbleverseClient.playCampaign(client,cart,changing);
            }
        }
    }
    @Override void homeKey(int key){
        switch(key){
            case GLFW_KEY_Q,GLFW_KEY_PAGE_UP->page(-1);
            case GLFW_KEY_E,GLFW_KEY_PAGE_DOWN->page(1);
            case GLFW_KEY_LEFT,GLFW_KEY_RIGHT->{
                int n=LABELS[page].length;
                for(int i=1;i<=n;i++){
                    int slot=Math.floorMod(selected+(key==GLFW_KEY_LEFT?-i:i),n);
                    if(page==0&&installed.contains(game(slot))){select(slot);break;}
                }
            }
            case GLFW_KEY_ENTER,GLFW_KEY_KP_ENTER,GLFW_KEY_SPACE->homeAction(FLOAT);
            case GLFW_KEY_H->homeAction(HAND);
            case GLFW_KEY_S->{if(canBrowse)homeAction(SCAN);}
            case GLFW_KEY_DOWN->ui.tab(false);
            case GLFW_KEY_UP->ui.tab(true);
        }
    }
}
