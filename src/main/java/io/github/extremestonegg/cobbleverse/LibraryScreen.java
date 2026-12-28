package io.github.extremestonegg.cobbleverse;

import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.*;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReferenceArray;
import static io.github.extremestonegg.cobbleverse.RomLibrary.*;

final class LibraryScreen extends Screen {
    private static final int BACK=0xff101923, PANEL=0xff202e3f,LINE=0xff3f5366,
            WHITE=0xffeef6ff, MUTED=0xffafc2d4, MINT=0xff83e6c1, CORAL=0xffff927e, AMBER=0xffffce76;
    private static final GameProfile[] GAMES=GameProfile.CARTRIDGES.toArray(GameProfile[]::new);
    private static final AtomicBoolean IMPORTING=new AtomicBoolean();
    private final Screen parent;
    private final RomLibrary library;
    private final AtomicReferenceArray<Entry> entries=new AtomicReferenceArray<>(GAMES.length);
    private volatile String message="";
    private volatile boolean error,working;
    private boolean scanned;
    private int left,top,w,rowHeight,offset,rows;
    private boolean draggingBar;
    private Tile[] rowButtons;
    private LibraryScreen(Screen parent,Path root){
        super(Text.literal("Dex Games • Meus jogos"));
        this.parent=parent;library=new RomLibrary(root);
        for(var g:GAMES)entries.set(g.ordinal(),new Entry(State.CHECKING,"Conferindo a biblioteca…",0));
    }
    static void register(Path root){
        ScreenEvents.AFTER_INIT.register((mc,screen,width,height)->{
            boolean home=screen instanceof TitleScreen;
            if(!home && !(screen instanceof GameMenuScreen pause && pause.shouldShowMenu()))return;
            var buttons=Screens.getButtons(screen);
            var target=Text.translatable(home?"menu.singleplayer":"menu.returnToGame").getString();
            int x=width/2+104,y=height/4+(home?48:8);
            for(var b:buttons)if(target.equals(b.getMessage().getString())){x=b.getX()+b.getWidth()+4;y=b.getY();break;}
            int[][] choices={{x,y},{width/2-124,y},{width-25,height-48},{5,5}};
            for(int[] a:choices){
                if(a[0]<0 || a[0]+20>width)continue;
                if(buttons.stream().noneMatch(b->b.visible && b.getX()<a[0]+20 && b.getX()+b.getWidth()>a[0]
                        && b.getY()<a[1]+20 && b.getY()+b.getHeight()>a[1])){
                    x=a[0];y=a[1];break;
                }
            }
            var launch=new Tile(x,y,20,20,"Importar jogos",b->mc.setScreen(new LibraryScreen(screen,root))){
                public void renderWidget(DrawContext c,int mx,int my,float delta){
                    boolean hot=isSelected();
                    panel(c,getX(),getY(),20,20,hot?MINT:0xff73899d,hot?0xff284e51:BACK);
                    cart(c,getX()+4,getY()+3,MINT,true);
                }
            };
            launch.setTooltip(Tooltip.of(Text.literal("Dex Games • Importar jogos")));
            buttons.add(launch);
        });
    }
    private abstract static class Tile extends ButtonWidget{
        Tile(int x,int y,int w,int h,String title,PressAction press){
            super(x,y,w,h,Text.literal(title),press,DEFAULT_NARRATION_SUPPLIER);
        }
    }
    private static void panel(DrawContext c,int x,int y,int w,int h,int edge,int inside){
        c.fill(x+1,y,x+w-1,y+h,edge);c.fill(x,y+1,x+w,y+h-1,edge);
        c.fill(x+1,y+1,x+w-1,y+h-1,inside);
    }
    private static void cart(DrawContext c,int x,int y,int ink,boolean arrow){
        c.fill(x+1,y,x+10,y+14,ink);c.fill(x,y+1,x+12,y+13,ink);c.fill(x+2,y+1,x+10,y+10,BACK);
        c.fill(x+10,y,x+12,y+3,BACK);
        for(int i=0;i<4;i++)c.fill(x+2+i*2,y+11,x+3+i*2,y+14,BACK);
        if(arrow){
            for(int i=0;i<3;i++)c.fill(x+5-i,y+2+i,x+7+i,y+3+i,ink);
            c.fill(x+5,y+5,x+7,y+8,ink);
        }else c.fill(x+3,y+3,x+9,y+8,ink);
    }
    private void scroll(int amount){
        int old=offset;
        offset=Math.clamp(offset+amount,0,GAMES.length-rows);
        if(old!=offset){
            setFocused(null);
            for(int i=0;i<rows;i++)rowButtons[i].setMessage(Text.literal("Escolher ROM de "+GAMES[offset+i].title()));
        }
    }
    @Override public boolean mouseScrolled(double x,double y,double h,double v){
        if(v==0)return false;
        scroll(v>0?-1:1);return true;
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        switch(key){
            case 264->scroll(1);case 265->scroll(-1);
            case 266->scroll(-rows);case 267->scroll(rows);
            case 268->scroll(-GAMES.length);case 269->scroll(GAMES.length);
            default->{return super.keyPressed(key,scan,mods);}
        }
        return true;
    }
    private void thumb(double mouse){
        int height=rowHeight*rows-2;
        int size=height*rows/GAMES.length;
        int to=(int)Math.round((mouse-top-44-size/2.)*(GAMES.length-rows)/Math.max(1,height-size));
        scroll(to-offset);
    }
    @Override public boolean mouseClicked(double x,double y,int b){
        if(rows<GAMES.length && b==0 && x>=left+w-16 && x<left+w-5 && y>=top+44 && y<top+44+rowHeight*rows){
            draggingBar=true;thumb(y);return true;
        }
        return super.mouseClicked(x,y,b);
    }
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){
        if(draggingBar && b==0){thumb(y);return true;}
        return super.mouseDragged(x,y,b,dx,dy);
    }
    @Override public boolean mouseReleased(double x,double y,int b){
        draggingBar=false;return super.mouseReleased(x,y,b);
    }
    @Override protected void init(){
        rows=Math.min(GAMES.length,Math.clamp((height-109)/28,4,7));
        w=Math.min(372,width-12);rowHeight=Math.min(28,(height-106)/rows);
        left=(width-w)/2;top=(height-(103+rows*rowHeight))/2;
        offset=Math.min(offset,GAMES.length-rows);
        rowButtons=new Tile[rows];
        for(int i=0;i<rows;i++){
            int slot=i,y=top+44+i*rowHeight;
            rowButtons[i]=addDrawableChild(new Tile(left+9,y,w-18-(rows<GAMES.length?10:0),rowHeight-2,
                    "Escolher ROM de "+GAMES[offset+i].title(),b->choose(GAMES[offset+slot])){
                public void renderWidget(DrawContext c,int mx,int my,float delta){row(c,GAMES[offset+slot],getY(),isSelected());}
            });
        }
        int bottom=top+rows*rowHeight+74;
        addDrawableChild(new Tile(left+9,bottom,w-269,20,"Adicionar arquivos",b->choose(null)){
            public void renderWidget(DrawContext c,int mx,int my,float delta){
                panel(c,getX(),getY(),getWidth(),20,isSelected()?WHITE:MINT,working?LINE:isSelected()?0xffa5ffda:MINT);
                String label=working?"Lendo…":getWidth()<54?"+ ROM":"+ Arquivos";
                c.drawText(textRenderer,label,getX()+(getWidth()-textRenderer.getWidth(label))/2,getY()+6,working?WHITE:BACK,false);
            }
        });
        addDrawableChild(new Tile(left+w-255,bottom,42,20,"Pasta",b->start(null,null,true)){
            public void renderWidget(DrawContext c,int mx,int my,float delta){
                panel(c,getX(),getY(),42,20,isSelected()?WHITE:MINT,0xff244447);
                c.drawText(textRenderer,"Pasta",getX()+(42-textRenderer.getWidth("Pasta"))/2,getY()+6,MINT,false);
            }
        });
        addDrawableChild(new Tile(left+w-209,bottom,46,20,"3DS",b->client.setScreen(new Shelf(this))){
            public void renderWidget(DrawContext c,int mx,int my,float delta){
                panel(c,getX(),getY(),46,20,isSelected()?WHITE:MINT,0xff244447);
                c.drawText(textRenderer,"3DS",getX()+14,getY()+6,MINT,false);
            }
        });
        addDrawableChild(new Tile(left+w-158,bottom,72,20,"Motores",b->client.setScreen(new Options(this))){
            public void renderWidget(DrawContext c,int mx,int my,float delta){
                panel(c,getX(),getY(),72,20,isSelected()?WHITE:MINT,0xff244447);
                c.drawText(textRenderer,"Motores",getX()+(72-textRenderer.getWidth("Motores"))/2,getY()+6,MINT,false);
            }
        });
        addDrawableChild(new Tile(left+w-81,bottom,72,20,"Voltar",b->close()){
            public void renderWidget(DrawContext c,int mx,int my,float delta){
                panel(c,getX(),getY(),72,20,isSelected()?MINT:LINE,PANEL);
                c.drawText(textRenderer,"Voltar",getX()+(72-textRenderer.getWidth("Voltar"))/2,getY()+6,WHITE,false);
            }
        });
        if(!scanned){
            scanned=true;working=true;
            Thread.ofPlatform().daemon().name("CobbleGames-library").start(()->{
                try{
                    while(IMPORTING.get())java.util.concurrent.locks.LockSupport.parkNanos(80_000_000L);
                    for(var g:GAMES)entries.set(g.ordinal(),library.inspect(g));
                }
                finally{working=false;}
            });
        }
    }
    private static String edition(GameProfile g){
        return switch(g){
            case RUBY->"GBA  EN 1.1";
            case SAPPHIRE->"GBA  EN Rev 2";
            case FIRERED,LEAFGREEN->"GBA  PT-BR 1.1";
            case EMERALD->"GBA  PT-BR";
            case BLACK,WHITE,BLACK2,WHITE2,HEARTGOLD,SOULSILVER,PLATINUM->g.linked()?"DS   PT-BR":"DS   Teste";
            default->"3DS";
        };
    }
    private void row(DrawContext c,GameProfile g,int y,boolean hot){
        var e=entries.get(g.ordinal());
        int x=left+9,right=left+w-9-(rows<GAMES.length?10:0),h=rowHeight-2,cy=y+h/2;
        int tint=switch(e.state()){case READY->MINT;case INVALID->CORAL;case MISSING->AMBER;default->MUTED;};
        panel(c,x,y,right-x,h,hot?MINT:LINE,hot?0xff2d4256:PANEL);
        // The tick denotes a supported profile. Local file state has a separate slot on the right.
        c.fill(x+6,cy,x+8,cy+2,MINT);c.fill(x+8,cy+2,x+10,cy+4,MINT);
        for(int i=0;i<6;i++)c.fill(x+10+i,cy+2-i,x+12+i,cy+4-i,MINT);
        c.drawText(textRenderer,g.title(),x+23,cy-4,WHITE,false);
        c.drawText(textRenderer,edition(g),x+90,cy-4,MUTED,false);
        int sx=right-21;
        String status=switch(e.state()){
            case EMPTY->"Selecionar";
            case READY->"Carregada";
            case INVALID->"Incompatível";
            case MISSING->"Falta motor";
            case CHECKING->e.percent()>0?e.percent()+"%":"Verificando";
        };
        c.drawText(textRenderer,status,sx-6-textRenderer.getWidth(status),cy-4,tint,false);
        panel(c,sx,cy-8,17,17,hot?MINT:tint,BACK);
        if(e.loaded())cart(c,sx+3,cy-7,tint,false);
        else if(e.state()==State.CHECKING){
            int amount=e.percent()==0?(int)((System.nanoTime()/80_000_000L)%13):e.percent()*13/100;
            c.fill(sx+2,cy+7-amount,sx+15,cy+7,MINT);
        }else if(e.state()==State.INVALID)c.drawText(textRenderer,"!",sx+8,cy-4,CORAL,false);
        else {c.fill(sx+4,cy,sx+13,cy+2,MINT);c.fill(sx+8,cy-4,sx+10,cy+5,MINT);}
    }
    @Override public void renderBackground(DrawContext c,int mx,int my,float delta){
        super.renderBackground(c,mx,my,delta);
        c.fill(0,0,width,height,0x9b09101a);
        panel(c,left,top,w,103+rows*rowHeight,LINE,BACK);
        cart(c,left+12,top+10,MINT,true);
        c.drawText(textRenderer,"§lMEUS JOGOS",left+31,top+12,WHITE,false);
        int n=0;
        for(var g:GAMES)if(entries.get(g.ordinal()).loaded())n++;
        String count=n+" / "+GAMES.length+" ROMs";
        c.drawText(textRenderer,count,left+w-11-textRenderer.getWidth(count),top+12,MINT,false);
        c.drawText(textRenderer,"Jogos compatíveis • Adicione um ou vários.",left+11,top+29,MUTED,false);
        if(rows<GAMES.length){
            int x=left+w-14,y=top+44,h=rows*rowHeight-2,size=h*rows/GAMES.length;
            int bar=y+offset*(h-size)/(GAMES.length-rows);
            c.fill(x,y,x+5,y+h,PANEL);
            c.fill(x,bar,x+5,bar+size,MINT);
            String range=(offset+1)+" – "+(offset+rows);
            c.drawText(textRenderer,range,left+w-11-textRenderer.getWidth(range),top+29,MUTED,false);
        }
        String detail=working?"Conferindo os arquivos neste PC…":message;
        int color=error?CORAL:MINT;
        if(mx>=left+9 && mx<left+w-9 && my>=top+44 && my<top+44+rows*rowHeight){
            Entry e=entries.get(offset+(my-top-44)/rowHeight);
            if(detail.isEmpty() || e.loaded() && !error && !working){
                detail=e.detail();color=e.state()==State.MISSING?AMBER:e.state()==State.INVALID?CORAL:MUTED;
            }
        }
        if(detail.isEmpty()){detail="Aceita .gba e .nds. Para .cci, .3ds e .cia, use 3DS.";color=MUTED;}
        int y=top+rows*rowHeight+48;
        for(var line:textRenderer.wrapLines(Text.literal(detail),w-24)){
            if(y>top+rows*rowHeight+60)break;
            c.drawText(textRenderer,line,left+11,y,color,false);y+=10;
        }
    }
    @Override public void close(){client.setScreen(parent);}
    @Override public void filesDragged(List<Path> paths){start(null,List.copyOf(paths),false);}
    private void choose(GameProfile game){start(game,null,false);}
    private void start(GameProfile game,List<Path> dropped,boolean folder){
        if(working || !IMPORTING.compareAndSet(false,true))return;
        working=true;error=false;message="";
        Thread.ofPlatform().daemon().name("CobbleGames-import").start(()->{
            try{
                List<Path> files=dropped;
                if(folder){
                    String chosen=TinyFileDialogs.tinyfd_selectFolderDialog("Escolher pasta de jogos GBA e DS","");
                    if(chosen==null||chosen.isBlank())return;
                    files=List.of(Path.of(chosen));
                }
                if(files!=null&&files.size()==1&&Files.isDirectory(files.getFirst(),LinkOption.NOFOLLOW_LINKS))
                    files=RomLibrary.fromDirectory(files.getFirst());
                if(files==null){
                    try(var stack=MemoryStack.stackPush()){
                        var filters=stack.pointers(stack.UTF8("*.gba"),stack.UTF8("*.nds"));
                        String result=TinyFileDialogs.tinyfd_openFileDialog("Dex Games - ROM local","",filters,
                                "Game Boy Advance / Nintendo DS",game==null);
                        if(result==null || result.isBlank())return;
                        files=Arrays.stream(result.split("\\|")).map(Path::of).toList();
                    }
                }
                if(files.size()>GAMES.length){error=true;message="Escolha até "+GAMES.length+" arquivos por vez.";return;}
                int good=0;
                String failure="";
                for(var path:files){
                    try{
                        var actual=game==null?RomLibrary.identify(path):game;
                        int i=actual.ordinal();
                        var old=entries.get(i);
                        try{
                            entries.set(i,new Entry(State.CHECKING,"Verificando…",1));
                            entries.set(i,library.install(path,actual,p->entries.set(i,new Entry(State.CHECKING,"Verificando…",p))));
                            good++;
                        }catch(IOException e){
                            entries.set(i,old.loaded()?old:new Entry(State.INVALID,e.getMessage(),0));
                            throw e;
                        }
                    }catch(IOException ex){failure=ex.getMessage();}
                }
                error=!failure.isEmpty();
                message=error?(good>0?good+" carregada(s). ":"")+failure:good==1?"ROM carregada. O original permanece intacto.":good+" ROMs carregadas neste PC.";
            }catch(IOException ex){error=true;message=ex.getMessage()==null?"Falha na leitura da pasta.":ex.getMessage();}
            catch(RuntimeException | LinkageError ex){
                error=true;message="Não foi possível abrir o seletor. Arraste os arquivos para a janela.";
                CobbleverseClient.LOG.warn("Importação local",ex);
            }finally{working=false;IMPORTING.set(false);}
        });
    }

    private static final class Shelf extends Screen{
        private final LibraryScreen parent;
        private int x,y,w;
        private volatile boolean busy,failed;
        private boolean engine;
        private volatile int found;
        private void refresh(){
            engine=EngineBundle.CTR.present()||Files.isRegularFile(parent.library.root.resolve("3ds/azahar_libretro.dll"),LinkOption.NOFOLLOW_LINKS)
                    ||Files.isRegularFile(CtrGame.linkLibrary(parent.library.root),LinkOption.NOFOLLOW_LINKS);
            int result=0;
            for(var g:CtrGame.values()){
                if(g.linked(parent.library.root))result|=1<<g.ordinal();
                if(CtrUpdate.present(parent.library.root,g))result|=1<<(g.ordinal()+16);
            }
            found=result;
        }
        private volatile String status="";
        Shelf(LibraryScreen parent){super(Text.literal("Dex Games • Cartuchos 3DS"));this.parent=parent;}
        public void close(){client.setScreen(parent);}
        private void folder(){
            if(!IMPORTING.compareAndSet(false,true))return;
            busy=true;failed=false;
            Thread.ofPlatform().daemon().name("Dex Games - pasta de cartuchos").start(()->{
                try{
                    String chosen=TinyFileDialogs.tinyfd_selectFolderDialog("Escolher pasta de cartuchos 3DS","");
                    if(chosen==null)return;
                    var files=CtrGame.fromDirectory(Path.of(chosen));
                    int n=0;
                    for(var f:files){
                        status="Verificando "+(n+1)+" de "+files.size()+"…";
                        CtrGame.add(parent.library.root,f);n++;
                    }
                    status=n+" arquivo(s) verificado(s). Mantenha a pasta dos jogos no mesmo lugar.";
                }catch(IOException|RuntimeException|LinkageError e){failed=true;status=e.getMessage()==null?"Falha na seleção da pasta.":e.getMessage();}
                finally{busy=false;IMPORTING.set(false);refresh();}
            });
        }
        private void choose(boolean patch,List<Path> dropped){choose(patch,dropped,null);}
        private void choose(boolean patch,List<Path> dropped,CtrGame expected){
            if(!IMPORTING.compareAndSet(false,true))return;
            busy=true;failed=false;status="";
            Thread.ofPlatform().daemon().name("Dex Games - importação 3DS").start(()->{
                try{
                    List<Path> files=dropped;
                    if(files==null){
                        try(var stack=MemoryStack.stackPush()){
                            String type=patch?"*.cia":"*.cci";
                            String picked=TinyFileDialogs.tinyfd_openFileDialog(patch?"Update 3DS":"Cartucho 3DS","",
                                    patch?stack.pointers(stack.UTF8(type)):stack.pointers(stack.UTF8("*.cci"),stack.UTF8("*.3ds")),patch?"Update .cia":"Jogo .cci ou .3ds",expected==null);
                            if(picked==null||picked.isBlank())return;
                            files=Arrays.stream(picked.split("\\|")).map(Path::of).toList();
                        }
                    }
                    if(files.size()==1&&Files.isDirectory(files.getFirst(),LinkOption.NOFOLLOW_LINKS))
                        files=CtrGame.fromDirectory(files.getFirst());
                    if(files.size()>16)throw new IOException("Escolha até 16 arquivos.");
                    int count=0;
                    for(Path file:files){
                        String suffix=file.getFileName().toString().toLowerCase(Locale.ROOT);
                        if(dropped==null && (patch?!suffix.endsWith(".cia"):!(suffix.endsWith(".cci")||suffix.endsWith(".3ds"))))throw new IOException("Extensão incorreta para esta opção.");
                        status="Verificando "+(count+1)+" de "+files.size()+"…";
                        RomLibrary.install3ds(parent.library.root,file,expected,patch);count++;
                    }
                    status=count+" arquivo(s) conferido(s). A atualização entra na próxima abertura da partida.";
                }catch(IOException ex){failed=true;status=ex.getMessage()==null?"Erro de leitura.":ex.getMessage();}
                catch(RuntimeException|LinkageError e){failed=true;status="Falha ao ler a seleção. Arraste os arquivos para a tela.";}
                finally{busy=false;IMPORTING.set(false);refresh();}
            });
        }
        public void filesDragged(List<Path> files){choose(false,List.copyOf(files));}
        private void button(int i,String label,ButtonWidget.PressAction press){
            int span=(w-30)/4;
            addDrawableChild(new Tile(x+9+i*(span+4),y+204,span,20,label,press){
                public void renderWidget(DrawContext c,int mx,int my,float d){
                    panel(c,getX(),getY(),getWidth(),20,isSelected()?WHITE:MINT,i==3?PANEL:0xff244447);
                    c.drawText(textRenderer,label,getX()+(getWidth()-textRenderer.getWidth(label))/2,getY()+6,WHITE,false);
                }
            });
        }
        protected void init(){
            refresh();w=Math.min(390,width-12);x=(width-w)/2;y=(height-234)/2;
            for(var g:CtrGame.values()){
                int row=y+43+g.ordinal()*16;
                selector(g,row,false);
                selector(g,row,true);
            }
            button(0,"Jogo 3DS",b->choose(false,null));
            button(1,"Update .cia",b->choose(true,null));
            button(2,"Pasta",b->folder());
            button(3,"Voltar",b->close());
        }
        private void selector(CtrGame game,int row,boolean patch){
            int col=patch?x+w-92:x+w-178;
            String name=(patch?"Atualização de ":"Cartucho de ")+game.title;
            addDrawableChild(new Tile(col,row,82,15,name,b->choose(patch,null,game)){
                public void renderWidget(DrawContext c,int mx,int my,float d){
                    boolean ready=(found&(1<<(game.ordinal()+(patch?16:0))))!=0;
                    String label=patch?(ready?"v"+game.updateVersion:"+ Update"):(ready?"Jogo OK":"+ Jogo");
                    int tint=ready?MINT:AMBER;
                    panel(c,getX(),getY(),82,15,isSelected()?WHITE:LINE,isSelected()?0xff335761:BACK);
                    c.drawText(textRenderer,label,getX()+(82-textRenderer.getWidth(label))/2,getY()+3,tint,false);
                }
            });
        }
        public void renderBackground(DrawContext c,int mx,int my,float tick){
            super.renderBackground(c,mx,my,tick);
            c.fill(0,0,width,height,0x9b09101a);panel(c,x,y,w,234,LINE,BACK);
            c.drawText(textRenderer,"§lDEX3DS",x+11,y+11,WHITE,false);

            String note=EngineBundle.CTR.present()?"Azahar integrado":engine?"Azahar local":"Motor local ausente";
            c.drawText(textRenderer,note,x+w-11-textRenderer.getWidth(note),y+11,engine?MINT:AMBER,false);
            c.drawText(textRenderer,"Jogo .cci / .3ds e update .cia sem criptografia",x+11,y+28,MUTED,false);
            int n=0;
            for(var g:CtrGame.values()){
                int row=y+43+n++*16;
                c.fill(x+9,row,x+w-9,row+15,PANEL);
                c.drawText(textRenderer,g.title,x+14,row+3,WHITE,false);
            }
            String desc=!status.isEmpty()?status:busy?"Conferindo os arquivos…":"Selecione jogo e update por título ou importe uma pasta com a subpasta updates. A sincronização exige o update.";
            int sy=y+176;
            for(var line:textRenderer.wrapLines(Text.literal(desc),w-22)){
                if(sy>y+190)break;
                c.drawText(textRenderer,line,x+11,sy,failed?CORAL:MUTED,false);sy+=10;
            }
        }
    }

    private static final class Advanced extends Screen {
        private static final int ROWS=6;
        private final Options parent;
        private final CoreOptions.Engine engine;
        private final CoreOptions options;
        private CoreOptions saved;
        private String status="";
        private int x,y,w,page;
        private Tile apply,backward,forward;
        private final Tile[] minus=new Tile[ROWS],plus=new Tile[ROWS],value=new Tile[ROWS];
        private final Path root;
        Advanced(Options parent){
            super(Text.literal("Dex Games • Ajustes avançados"));
            this.parent=parent;
            engine=parent.ctr?CoreOptions.Engine.CTR:parent.ds?CoreOptions.Engine.DS:CoreOptions.Engine.GBA;
            root=parent.library.library.root;
            options=CoreOptions.load(root,engine);
            saved=CoreOptions.load(root,engine);
        }
        @Override public void close(){client.setScreen(parent);}
        private Tile button(int a,int b,int width,String name,Runnable action){
            return addDrawableChild(new Tile(a,b,width,18,name,z->action.run()){
                public void renderWidget(DrawContext c,int mx,int my,float d){
                    boolean over=isSelected()&&active;
                    int ink=!active?LINE:this==apply?BACK:WHITE;
                    panel(c,a,b,width,18,over?WHITE:active?MINT:LINE,
                          !active?PANEL:this==apply?MINT:over?0xff335761:PANEL);
                    String label=getMessage().getString();
                    c.drawText(textRenderer,label,a+(width-textRenderer.getWidth(label))/2,b+5,ink,false);
                }
            });
        }
        private int pages(){return (options.size()+ROWS-1)/ROWS;}
        private void scroll(int delta){
            int next=Math.clamp(page+delta,0,pages()-1);
            if(page!=next){page=next;setFocused(null);sync();}
        }
        private boolean supported(int i){
            if(engine!=CoreOptions.Engine.CTR)return true;
            return switch(options.row(i).key()){
                case "graphics_api","async_custom_loading"->video25;
                case "async_shader_compilation","async_presentation"->video25&&
                        "Vulkan".equals(options.variables().get("citra_graphics_api"));
                default->true;
            };
        }
        private boolean video25;
        private void change(int row,int delta){options.next(page*ROWS+row,delta);status="";sync();}
        private void sync(){
            backward.active=page>0;forward.active=page+1<pages();
            backward.visible=forward.visible=pages()>1;
            apply.active=options.differs(saved)||parent.dirty();
            for(int row=0;row<ROWS;row++){
                int i=page*ROWS+row;
                minus[row].visible=plus[row].visible=value[row].visible=i<options.size();
                if(i<options.size()){
                    boolean usable=supported(i);
                    minus[row].active=plus[row].active=value[row].active=usable;
                    String fallback=options.row(i).key().equals("graphics_api")?"OpenGL":"—";
                    value[row].setMessage(Text.literal(usable?options.text(i):fallback));
                }
            }
        }
        private void save(){
            try{
                boolean restart=options.needsRestart(saved);
                if(parent.dirty()){
                    parent.apply();
                    if(parent.failure!=null){status=parent.failure;return;}
                }
                options.write(root);saved=CoreOptions.load(root,engine);
                boolean running=false;
                var view=DsView.current;
                if(engine==CoreOptions.Engine.GBA)MgbaRuntime.refresh();
                else if(view!=null && view.session.live() && (view.session.ctr!=null)==(engine==CoreOptions.Engine.CTR)){
                    view.restartPending|=restart;
                    var bridge=view.session.bridge;
                    bridge.set(DsBridge.OPTIONS,bridge.get(DsBridge.OPTIONS)+1);running=true;
                }
                status=running && view.restartPending?"Salvo. O motor reinicia ao voltar ao mundo.":
                        restart?"Salvo. Ajustes com * entram na próxima abertura do motor.":
                        running?"Salvo e enviado ao motor ativo.":"Ajustes salvos.";
                sync();
            }catch(IOException e){status="Falha ao salvar. Verifique a pasta do motor.";}
        }
        @Override public boolean mouseScrolled(double mx,double my,double horizontal,double v){
            if(v==0)return false;
            scroll(v>0?-1:1);return true;
        }
        @Override public boolean keyPressed(int key,int scan,int mods){
            if(key==266 || key==267){scroll(key==266?-1:1);return true;}
            return super.keyPressed(key,scan,mods);
        }
        @Override protected void init(){
            video25=engine==CoreOptions.Engine.CTR&&(EngineBundle.CTR.present()||Files.isRegularFile(root.resolve("3ds/azahar_dex25.dll"),LinkOption.NOFOLLOW_LINKS));
            w=Math.min(390,width-12);x=(width-w)/2;y=(height-232)/2;
            backward=button(x+w-90,y+6,20,"<",()->scroll(-1));
            forward=button(x+w-32,y+6,20,">",()->scroll(1));
            for(int i=0;i<ROWS;i++){
                int row=i,b=y+30+i*23;
                minus[i]=button(x+w-144,b,20,"−",()->change(row,-1));
                value[i]=button(x+w-121,b,86,"",()->change(row,1));
                plus[i]=button(x+w-32,b,20,"+",()->change(row,1));
            }
            int span=(w-26)/3;
            button(x+9,y+205,span,"Restaurar",()->{options.reset();status="";sync();});
            button(x+13+span,y+205,span,"Voltar",this::close);
            apply=button(x+17+span*2,y+205,span,"Aplicar",this::save);
            sync();
        }
        @Override public void renderBackground(DrawContext c,int mx,int my,float d){
            super.renderBackground(c,mx,my,d);
            c.fill(0,0,width,height,0x9b09101a);
            panel(c,x,y,w,232,LINE,BACK);
            c.drawText(textRenderer,"§l"+engine.title+"  §r•  Avançado",x+12,y+11,MINT,false);
            if(pages()>1){
                String counter=(page+1)+" / "+pages();
                c.drawText(textRenderer,counter,x+w-51-textRenderer.getWidth(counter)/2,y+11,WHITE,false);
            }
            String guide=engine==CoreOptions.Engine.GBA?"Os ajustes com * entram na próxima abertura.":
                    "Opções com * reiniciam o motor ao voltar ao mundo.";
            for(int i=0;i<ROWS&&page*ROWS+i<options.size();i++){
                int index=page*ROWS+i,row=y+30+i*23;
                boolean over=mx>=x+10 && mx<x+w-10 && my>=row-1 && my<row+19;
                var option=options.row(index);
                if(over)guide=value[i].active?option.help():video25?"Selecione Vulkan para ativar este ajuste.":
                        "Este ajuste requer a versão 0.0.25 do motor 3DS.";
                c.fill(x+9,row-1,x+w-9,row+19,over?0xff294655:PANEL);
                String label=option.name()+(option.boot()?" *":"");
                c.drawText(textRenderer,textRenderer.trimToWidth(label,w-163),x+15,row+5,WHITE,false);
            }
            int line=y+170;
            if(!status.isEmpty()){
                c.drawText(textRenderer,textRenderer.trimToWidth(status,w-24),x+12,line,status.startsWith("Falha")?CORAL:MINT,false);
                line+=11;
            }else if(apply.active){
                c.drawText(textRenderer,"Alterações pendentes. Aplicar salva este motor.",x+12,line,AMBER,false);
                line+=11;
            }
            for(var s:textRenderer.wrapLines(Text.literal(guide),w-25)){
                if(line>y+194)break;
                c.drawText(textRenderer,s,x+12,line,MUTED,false);line+=10;
            }
        }
    }
    private static final class Options extends Screen {
        private final LibraryScreen library;
        private boolean ds,ctr;
        private int x,y,w;
        private String failure;
        private EngineSettings.Profile gameBoy=EngineSettings.gba,dualScreen=EngineSettings.ds,three=EngineSettings.ctr;
        private Tile apply,advanced;
        private final Tile[] minus=new Tile[4],plus=new Tile[4];
        private long appliedAt;
        private boolean dirty(){return !gameBoy.equals(EngineSettings.gba) || !dualScreen.equals(EngineSettings.ds)||!three.equals(EngineSettings.ctr);}
        private void select(int which){
            ds=which==1;ctr=which==2;
            for(int i=0;i<4;i++){
                minus[i].setMessage(Text.literal("Diminuir "+name(i)));
                plus[i].setMessage(Text.literal("Aumentar "+name(i)));
            }
        }
        private void apply(){
            try{
                EngineSettings.apply(gameBoy,dualScreen,three);
                if(DsView.current!=null)DsView.current.configure();
                failure=null;
                appliedAt=System.nanoTime();
                apply.active=false;
            }catch(IOException ex){failure="Falha ao salvar os ajustes. Verifique a pasta do mod e tente de novo.";}
        }
        private String name(int i){
            return switch(i){
                case 0->"Volume";
                case 1->"Fluidez";
                case 2->ctr?"Analógico":ds?"Resolução 3D":"Escala de pixels";
                default->"Filtro";
            };
        }
        private static final String[] GUIDE={
                "Ajusta apenas o som deste aparelho.",
                "Acima da taxa do jogo, mistura quadros. Pode gerar rastros. Depende dos FPS do Minecraft.",
                "A tela 2D do GBA é nativa. Use 200% com Pixel para ampliar com Scale2x.",
                "Pixel, Suave, LCD, Quente e Cinza só afetam a imagem do jogo, sem alterar o Minecraft."};
        Options(LibraryScreen parent){super(Text.literal("Dex Games • Motores"));library=parent;}
        private EngineSettings.Profile current(){return ctr?three:ds?dualScreen:gameBoy;}
        private String value(int i){
            var p=current();
            return switch(i){
                case 0->p.volume()+"%";
                case 1->p.frames()==0?"Nativa":p.frames()<0?"Livre":p.frames()+" FPS";
                case 2->(ctr?p.stick():p.scale())+"%";
                default->switch(p.filter()){case PIXEL->"Pixel"; case SOFT->"Suave";case LCD->"LCD";case WARM->"Quente";case GRAY->"Cinza";};
            };
        }
        private static int next(int value,int amount,int... choices){
            for(int i=0;i<choices.length;i++)if(choices[i]==value)return choices[Math.floorMod(i+amount,choices.length)];
            return choices[0];
        }
        private void change(int i,int step){
            var p=current();
            int fps=p.frames(),volume=p.volume(),scale=p.scale(),stick=p.stick();
            var filter=p.filter();
            switch(i){
                case 0->volume=Math.clamp(volume+step*10,0,100);
                case 1->fps=next(fps,step,0,60,90,120,144,-1);
                case 2->{if(ctr)stick=next(stick,step,35,60,80,100);else scale=ds?next(scale,step,100,200,300):next(scale,step,100,200);}
                case 3->filter=EngineSettings.Filter.values()[Math.floorMod(filter.ordinal()+step,EngineSettings.Filter.values().length)];
                default->{fps=0;volume=100;scale=100;stick=100;filter=EngineSettings.Filter.PIXEL;}
            }
            var updated=new EngineSettings.Profile(fps,volume,scale,filter,stick);
            if(ctr)three=updated;else if(ds)dualScreen=updated;else gameBoy=updated;
            failure=null;appliedAt=0;
            apply.active=dirty();
        }
        private Tile button(int x,int y,int w,String label,int tab,ButtonWidget.PressAction action){
            Tile t=new Tile(x,y,w,20,label,action){
                public void renderWidget(DrawContext c,int mx,int my,float d){
                    boolean marked=active && (tab==4 || tab==(ctr?2:ds?1:0));
                    int ink=marked?BACK:!active?0xff8d9cad:WHITE;
                    panel(c,getX(),getY(),getWidth(),20,isSelected()?WHITE:marked?MINT:LINE,marked?MINT:isSelected()?0xff32495a:PANEL);
                    c.drawText(textRenderer,label,getX()+(getWidth()-textRenderer.getWidth(label))/2,getY()+6,ink,false);
                }
            };
            return addDrawableChild(t);
        }
        @Override protected void init(){
            w=Math.min(372,width-12);x=(width-w)/2;y=(height-234)/2;
            int span=(w-26)/3;
            button(x+9,y+30,span,"Game Boy",0,b->select(0));
            button(x+13+span,y+30,span,"DS",1,b->select(1));
            button(x+17+2*span,y+30,span,"3DS",2,b->select(2));
            for(int i=0;i<4;i++){
                int n=i,ty=y+59+i*26;
                minus[i]=button(x+w-145,ty,21,"−",3,b->change(n,-1));
                plus[i]=button(x+w-33,ty,21,"+",3,b->change(n,1));
            }
            advanced=button(x+w-150,y+5,82,"Avançado",3,b->client.setScreen(new Advanced(this)));
            select(ctr?2:ds?1:0);
            button(x+9,y+205,span,"Restaurar",3,b->change(4,0));
            button(x+13+span,y+205,span,"Meus jogos",3,b->close());
            apply=button(x+17+2*span,y+205,span,"Aplicar",4,b->apply());
            apply.active=dirty();
        }
        @Override public void renderBackground(DrawContext c,int mx,int my,float delta){
            super.renderBackground(c,mx,my,delta);
            c.fill(0,0,width,height,0x9b09101a);
            panel(c,x,y,w,234,LINE,BACK);
            cart(c,x+12,y+8,MINT,false);
            c.drawText(textRenderer,"§lMOTORES",x+31,y+11,WHITE,false);
            String device=ctr?"Dex3DS":ds?"DexDS":"DexBoy";
            c.drawText(textRenderer,device,x+w-11-textRenderer.getWidth(device),y+11,MINT,false);
            String guide=ctr?"Em Avançado, escolha Vulkan ou OpenGL e ajuste os shaders e a resolução interna. Alt + 1 mostra o renderizador em uso.":ds?"100% usa menos recursos. A resolução 3D não altera os sprites 2D.":"A escala e o filtro afetam apenas o jogo.";
            if(current().frames()!=0)guide="Interpolação de vídeo ativa. A taxa original do jogo e o som permanecem iguais.";
            for(int i=0;i<4;i++){
                int ty=y+59+i*26;
                boolean hover=mx>=x+9 && mx<x+w-9 && my>=ty-2 && my<ty+22;
                if(hover)guide=i==2 && ctr?"Ajusta o alcance do analógico pelo WASD. O direcional digital continua disponível.":i==2 && ds?"O cenário 3D é renderizado a "+(256*current().scale()/100)+" × "+(192*current().scale()/100)+". Aplicar reinicia só o vídeo.":GUIDE[i];
                panel(c,x+9,ty-2,w-18,24,hover?MINT:LINE,PANEL);
                c.drawText(textRenderer,name(i),x+17,ty+6,WHITE,false);
                String label=value(i);
                c.drawText(textRenderer,label,x+w-78-textRenderer.getWidth(label)/2,ty+6,MINT,false);
            }
            int lineY=y+166;
            if(failure==null && (dirty() || appliedAt!=0)){
                boolean waiting=DsView.current!=null && DsView.current.session.ctr==null && DsView.current.session.bridge.get(DsBridge.SCALE)!=EngineSettings.ds.scale()/100;
                String status=dirty()?"Aplicar salva os três aparelhos. Sair descarta as alterações.":
                        !waiting?"Ajustes aplicados.":System.nanoTime()-appliedAt<5_000_000_000L?
                        "Reiniciando vídeo do DS…":"O DS ainda não confirmou a nova resolução.";
                c.drawText(textRenderer,textRenderer.trimToWidth(status,w-24),x+12,lineY,dirty() || waiting?AMBER:MINT,false);
                lineY+=11;
            }
            for(var s:textRenderer.wrapLines(Text.literal(failure==null?guide:failure),w-24)){
                if(lineY>y+195)break;
                c.drawText(textRenderer,s,x+12,lineY,failure==null?MUTED:CORAL,false);
                lineY+=10;
            }
        }
        @Override public void close(){client.setScreen(library);}
    }
}
