package io.github.extremestonegg.cobbleverse;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import java.util.Locale;
import static io.github.extremestonegg.cobbleverse.BagHandler.*;

final class BagScreen extends HandledScreen<BagHandler> {
    private final ItemStack icon;
    private final Identifier texture;
    private static final int INK=0xff271d29,CREAM=0xffffebc5,GOLD=0xffffc569;
    BagScreen(BagHandler handler,PlayerInventory inv,Text title){
        super(handler,inv,title);
        backgroundWidth=192;backgroundHeight=196;
        icon=new ItemStack(Bags.ITEMS.get(handler.game));
        texture=Identifier.of("cobblegames","textures/gui/bag/"+handler.game.name().toLowerCase(Locale.ROOT)+".png");
    }
    static void frame(DrawContext c,int x,int y,int w,int h,int color){
        c.fill(x+2,y,x+w-2,y+h,INK);c.fill(x,y+2,x+w,y+h-2,INK);
        c.fill(x+1,y+1,x+w-1,y+h-1,color);
        c.fill(x+2,y+1,x+w-2,y+2,0x4cfff3c8);c.fill(x+1,y+2,x+2,y+h-2,0x33fff3c8);
        c.fill(x+2,y+h-3,x+w-2,y+h-1,0x440c021c);c.fill(x+w-2,y+2,x+w-1,y+h-2,0x440c021c);
    }
    static void stitch(DrawContext c,int x,int y,int width){
        for(int i=0;i<width-2;i+=5)c.fill(x+i,y,x+i+3,y+1,0xffd49960);
    }
    @Override protected boolean isClickOutsideBounds(double mx,double my,int x,int y,int button){
        // The handle and side pockets are part of the bag, not a drop target.
        return mx<x-23||mx>=x+215||my<y-18||my>=y+backgroundHeight;
    }
    @Override protected void drawBackground(DrawContext c,float tick,int mx,int my){
        c.drawTexture(texture,x-32,y-32,0,0,256,256);
        c.drawItem(icon,x+13,y+11);
        if(handler.pages.get()<=1)return;
        for(int i=0;i<2;i++){
            int a=x+144+19*i,b=y+11;
            boolean active=enabled(i),over=inside(mx,my,i);
            frame(c,a,b,16,15,active&&over?0xffba7c42:0xff57363b);
            for(int j=0;j<4;j++){
                int row=b+(i==0?5+j:9-j);
                c.fill(a+7-j,row,a+9+j,row+1,active?GOLD:0xff956e62);
            }
        }
    }
    boolean enabled(int i){return handler.state.get()!=BUSY&&(i==0?handler.page.get()>0:handler.page.get()+1<handler.pages.get());}
    boolean inside(double mx,double my,int i){
        int l=x+144+19*i;
        return handler.pages.get()>1&&mx>=l&&mx<l+16&&my>=y+11&&my<y+26;
    }
    boolean navigate(int i){
        if(enabled(i)&&client.interactionManager!=null)client.interactionManager.clickButton(handler.syncId,i);
        return true;
    }
    @Override public boolean mouseClicked(double mx,double my,int b){
        if(b==0)for(int i=0;i<2;i++)if(inside(mx,my,i))return navigate(i);
        return super.mouseClicked(mx,my,b);
    }
    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy){
        if(dy!=0&&mx>=x&&mx<x+192&&my>=y&&my<y+100)return navigate(dy<0?1:0);
        return super.mouseScrolled(mx,my,dx,dy);
    }
    @Override protected void drawForeground(DrawContext c,int mx,int my){
        c.drawText(textRenderer,Bags.label(handler.game),33,15,CREAM,true);
        if(handler.pages.get()>1){
            String count=(handler.page.get()+1)+"/"+handler.pages.get();
            c.drawText(textRenderer,count,141-textRenderer.getWidth(count),15,GOLD,false);
        }
        int status=handler.state.get();
        if(status==READY||status==EMPTY)return;
        String line=switch(status){
            case LOADING->"Abrindo mochila"+".".repeat((int)(System.currentTimeMillis()/300%4));
            case MAP->"Volte ao mapa do jogo";
            case BUSY->"Guardando alterações…";
            case FULL->"Sem espaço para a pilha";
            case UNKNOWN->"Item sem equivalente";
            case REFUSED->"Confira o espaço na mochila";
            case OFFLINE->"Mochila indisponível";
            default->"";
        };
        int half=textRenderer.getWidth(line)/2+6;
        frame(c,96-half,91,2*half,16,0xff422931);
        c.drawCenteredTextWithShadow(textRenderer,line,96,95,GOLD);
    }
    @Override public void render(DrawContext c,int mx,int my,float tick){
        super.render(c,mx,my,tick);
        drawMouseoverTooltip(c,mx,my);
        for(int i=0;i<2;i++)if(inside(mx,my,i))c.drawTooltip(textRenderer,Text.literal(i==0?"Página anterior":"Próxima página"),mx,my);
    }
}
