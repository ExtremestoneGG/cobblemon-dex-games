package io.github.extremestonegg.cobbleverse;

import java.nio.file.Path;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.*;
import net.minecraft.client.gui.screen.ingame.*;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

/** An inventory tab keeps all twenty handles available without permanently occupying slots. */
final class BagClient {
    static void register(Path root){
        HandledScreens.register(Bags.TYPE,BagScreen::new);
        Bags.source=(p,game)->BagSessions.open(root,p.getUuid(),game);
        ScreenEvents.AFTER_INIT.register((mc,screen,w,h)->{
            if(!(screen instanceof InventoryScreen||screen instanceof CreativeInventoryScreen)
                    ||mc.getServer()==null||mc.player==null)return;
            int x=w/2+(screen instanceof CreativeInventoryScreen?101:91),y=h/2-75;
            var buttons=Screens.getButtons(screen);
            while(y<h-24&&occupied(buttons,x,y))y+=22;
            var button=new ButtonWidget(x,y,22,22,Text.literal("Mochilas"),b->{
                if(mc.player!=null&&mc.player.currentScreenHandler.getCursorStack().isEmpty())
                    mc.setScreen(new Shelf(root,screen));
            },text->text.get()){
                final ItemStack icon=new ItemStack(Bags.ITEMS.get(GameProfile.EMERALD));
                @Override public void renderWidget(DrawContext c,int mx,int my,float delta){
                    BagScreen.frame(c,getX(),getY(),22,22,isSelected()?0xffac7444:0xff654038);
                    c.drawItem(icon,getX()+3,getY()+3);
                }
            };
            button.setTooltip(Tooltip.of(Text.literal("Mochilas dos jogos")));
            buttons.add(button);
        });
    }
    private static boolean occupied(java.util.List<ClickableWidget> buttons,int x,int y){
        for(var b:buttons)if(b.visible&&x+22>b.getX()&&x<b.getX()+b.getWidth()&&y+22>b.getY()&&y<b.getY()+b.getHeight())return true;
        return false;
    }

    private static final class Shelf extends Screen {
        final Path root;
        final Screen previous;
        int tab,left,top;
        Shelf(Path root,Screen previous){
            super(Text.literal("Mochilas dos jogos"));this.root=root;this.previous=previous;
            var mc=MinecraftClient.getInstance();
            for(var g:GameProfile.values())if(CobbleverseClient.bagPort(g)!=null){tab=family(g);break;}
        }
        int family(GameProfile g){return g.ctr!=null?2:g.ds()?1:0;}
        @Override protected void init(){
            left=(width-274)/2;top=(height-196)/2;
            for(int i=0;i<3;i++){
                int which=i;
                addDrawableChild(new Tab(left+11+i*85,top+30,82,19,new String[]{"DexBoy","DexDS","Dex3DS"}[i],
                        b->{tab=which;clearAndInit();},null,which==tab,true));
            }
            int index=0;
            for(var g:GameProfile.values()){
                if(family(g)!=tab)continue;
                boolean available=client.player!=null&&BagSessions.started(root,client.player.getUuid(),g);
                var choice=new Tab(left+11+(index%2)*127,top+55+index/2*27,124,25,Bags.label(g),
                        b->select(g),g,false,available);
                choice.setTooltip(Tooltip.of(Text.literal(available?"Abrir mochila de "+Bags.label(g):"Inicie "+Bags.label(g)+" primeiro")));
                addDrawableChild(choice);
                index++;
            }
            addDrawableChild(new Tab(left+97,top+167,80,19,"Voltar",b->close(),null,false,true));
        }
        void select(GameProfile game){
            var server=client.getServer();
            if(server==null||client.player==null)return;
            var id=client.player.getUuid();
            client.setScreen(null);
            server.execute(()->{
                var p=server.getPlayerManager().getPlayer(id);
                if(p!=null)Bags.open(p,game);
            });
        }
        @Override public void close(){client.setScreen(previous);}
        @Override public boolean shouldPause(){return false;}
        @Override public void renderBackground(DrawContext c,int mx,int my,float delta){
            super.renderBackground(c,mx,my,delta);
            BagScreen.frame(c,left,top,274,196,0xff55333a);
            BagScreen.stitch(c,left+9,top+8,256);
            c.drawCenteredTextWithShadow(textRenderer,title,left+137,top+15,0xffffebc5);
        }
        private final class Tab extends ButtonWidget {
            final ItemStack icon;
            final boolean current,available;
            Tab(int x,int y,int w,int h,String text,PressAction press,GameProfile g,boolean current,boolean available){
                super(x,y,w,h,Text.literal(text),press,DEFAULT_NARRATION_SUPPLIER);
                this.current=current;this.available=available;active=available;
                icon=g==null?ItemStack.EMPTY:new ItemStack(Bags.ITEMS.get(g));
            }
            @Override public void renderWidget(DrawContext c,int mx,int my,float delta){
                int x=getX(),y=getY(),w=getWidth(),h=getHeight();
                BagScreen.frame(c,x,y,w,h,!available?0xff392932:isSelected()?0xffac6943:current?0xff905037:0xff704243);
                int col=available?0xffffebc5:0xffb99b94;
                if(icon.isEmpty())c.drawCenteredTextWithShadow(textRenderer,getMessage(),x+w/2,y+6,col);
                else{
                    c.drawItem(icon,x+5,y+4);
                    if(!available)c.fill(x+4,y+4,x+22,y+21,0x80392932);
                    c.drawText(textRenderer,getMessage(),x+26,y+9,col,false);
                }
                if(current)c.fill(x+4,y+h-3,x+w-4,y+h-2,0xffffca6d);
            }
        }
    }
}
