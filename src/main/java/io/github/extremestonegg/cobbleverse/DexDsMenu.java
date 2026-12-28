package io.github.extremestonegg.cobbleverse;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.*;
import static org.lwjgl.glfw.GLFW.*;

/** Top LCD is the clock. Lower LCD is a carousel with a fixed action area. */
final class DexDsMenu extends DeviceMenu {
    private static final int PREV=1,NEXT=2,FLOAT=3,HAND=4,DEX=5,SCAN=6,HELP=7,EXIT=8,HIDE=9;
    private final Map<GameProfile,DsShelf.Art> covers=new EnumMap<>(GameProfile.class);
    private int index;
    private boolean help;
    DexDsMenu(Path root,UUID owner,GameProfile last){
        super(true,root,owner,DsView.current==null?null:DsView.current.session.profile);
        index=Math.max(0,GameProfile.DS.indexOf(active==null?last:active));
        if(!installed.contains(game())&&!installed.isEmpty())index=GameProfile.DS.indexOf(installed.iterator().next());
    }
    private GameProfile game(){return GameProfile.DS.get(index);}
    @Override boolean swipe(int p){return !help&&p/256<279;}
    @Override void page(int delta){
        if(help)return;
        index=Math.floorMod(index+delta,GameProfile.DS.size());
        ui.hover=ui.focus=-1;dirty=true;PortableSound.play("switch");
    }
    @Override boolean backHome(){
        if(!help)return false;
        help=false;reset();return true;
    }
    @Override void home(){
        DexDsLcd.banner(team,LocalDateTime.now());
        int ink=ui.ink;
        if(help){
            ui.tile(8,199,240,146,ui.card);
            ui.text("CONTROLS",18,208,ink,2);
            String[] lines={"WASD  MOVE        E/Q  X/Y","C/X   A/B         1/3  L/R","ENTER START   TAB SELECT IN HAND",
                    "LEFT TOUCH    MIDDLE A    RIGHT B","WHEEL ZOOM       SHIFT+WHEEL ANGLE","Z 2X   P POKEDEX   ESC BACK"};
            for(int i=0;i<lines.length;i++)ui.text(lines[i],18,235+17*i,ink);
            ui.button(HELP,8,351,240,26,"BACK",true);return;
        }
        var g=game();
        boolean ok=installed.contains(g);
        ui.arrow(PREV,7,212,24,37,false);ui.arrow(NEXT,225,212,24,37,true);
        var loaded=ok?icons(g):null;
        var art=loaded==null?null:covers.computeIfAbsent(g,k->DsShelf.Art.fit(loaded,DexIcons.cover(k)));
        DsShelf.card(ui,g,art,!ok?"NO CARTRIDGE":g==active?"PLAYING":saved.contains(g)?"RESUME":"NEW GAME",index);
        ui.button(ok?FLOAT:-1,7,281,118,29,"PROJECT",true);
        ui.button(ok?HAND:-1,131,281,118,29,"ON DEXDS",false);
        if(canBrowse){
            ui.button(DEX,7,314,155,29,"POKEDEX "+active.title().toUpperCase(Locale.ROOT),true);
            ui.button(SCAN,168,314,81,29,"SCAN",false);
        }else ui.center(waiting(),128,324,ui.muted);
        boolean visible=DsView.current!=null && DsView.current.visible();
        ui.button(HELP,7,351,visible?88:118,25,"CONTROLS",false);
        if(visible)ui.button(HIDE,100,351,85,25,"HIDE",false);
        ui.button(EXIT,visible?190:131,351,visible?59:118,25,"EXIT",false);
    }
    @Override void homeAction(int key){
        if(key>=DsShelf.FIRST_DOT && key<DsShelf.FIRST_DOT+GameProfile.DS.size()){
            page(key-DsShelf.FIRST_DOT-index);return;
        }
        switch(key){
            case PREV->page(-1);
            case NEXT->page(1);
            case FLOAT,HAND->{
                if(!installed.contains(game()))return;
                PortableSound.play("confirmation");
                CobbleverseClient.openDs(client,key==HAND,game());
            }
            case DEX->{PortableSound.play("select");browse(0);}
            case SCAN->DexScanner.start(client,active,icons(active));
            case HELP->{PortableSound.play(help?"back":"select");help=!help;reset();}
            case EXIT->close();
            case HIDE->{if(DsView.current!=null)DsView.current.retract();close();}
        }
    }
    @Override void homeKey(int key){
        switch(key){
            case GLFW_KEY_LEFT,GLFW_KEY_Q,GLFW_KEY_PAGE_UP->page(-1);
            case GLFW_KEY_RIGHT,GLFW_KEY_E,GLFW_KEY_PAGE_DOWN->page(1);
            case GLFW_KEY_ENTER,GLFW_KEY_KP_ENTER,GLFW_KEY_SPACE->homeAction(help?HELP:FLOAT);
            case GLFW_KEY_H->{if(!help)homeAction(HAND);}
            case GLFW_KEY_S->{if(canBrowse&&!help)homeAction(SCAN);}
            case GLFW_KEY_DOWN->ui.tab(false);
            case GLFW_KEY_UP->ui.tab(true);
        }
    }
}
