package io.github.extremestonegg.cobbleverse;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

/** Offline, local QA only. Run each trial in a fresh process with a copied campaign. */
final class CtrVideoProbe {
    static void screenshot(CtrCore core,Path file)throws Exception{
        int w=400*core.scale,h=480*core.scale;
        var img=new BufferedImage(w,h,BufferedImage.TYPE_USHORT_565_RGB);
        img.getRaster().setDataElements(0,0,w,h,core.pixels);
        ImageIO.write(img,"png",file.toFile());
        int[] lit=new int[2];
        for(int i=0;i<core.pixels.length;i++)if(core.pixels[i]!=0)lit[i/(w*h/2)]++;
        System.out.println(file.getFileName()+" "+w+"x"+h+" nonzero "+Arrays.toString(lit));
        if(lit[0]<1000||lit[1]<1000)throw new AssertionError("LCD did not render");
    }
    static void measure(CtrCore core,int count,String title){
        long[] elapsed=new long[count];
        int changed=0,pcm=0,over=0,longFrame=0;
        for(int k=0;k<count;k++){
            long start=System.nanoTime();
            core.step(0,-1,true);
            long dt=System.nanoTime()-start;
            elapsed[k]=dt;
            if(core.rendered)changed++;
            if(dt>16_666_667)over++;
            if(dt>50_000_000)longFrame++;
            pcm+=core.bytes;
        }
        Arrays.sort(elapsed);
        System.out.printf(Locale.ROOT,"%s n=%d changed=%d audio=%d median=%.2f p95=%.2f p99=%.2f max=%.2f above16ms=%d above50ms=%d%n",
            title,count,changed,pcm,elapsed[count/2]/1e6,elapsed[(int)(count*.95)]/1e6,
            elapsed[(int)(count*.99)]/1e6,elapsed[count-1]/1e6,over,longFrame);
        if(pcm==0||changed==0)throw new AssertionError("Missing sound or video");
    }
    public static void main(String[] args)throws Exception{
        Path root=Path.of(args[0]).toRealPath();
        var game=CtrGame.valueOf(args[1]);
        Path folder=root.resolve(game.name()).toRealPath();
        if(!Files.isRegularFile(root.resolve(".dexgames-disposable"),LinkOption.NOFOLLOW_LINKS)||
                !folder.getParent().equals(root)||!Files.isRegularFile(folder.resolve("updated.cv")))
            throw new IllegalStateException("Use a disposable resumed campaign");
        boolean expected=args[3].equals("Vulkan");
        long begin=System.nanoTime();
        try(var core=new CtrCore(root,folder,game,args[2]);var port=new CtrRoster(root,game)){
            if(core.usesVulkan()!=expected)throw new AssertionError("Unexpected renderer");
            System.out.printf(Locale.ROOT,"startup=%.2f ms%n",(System.nanoTime()-begin)/1e6);
            measure(core,90,"startup");
            measure(core,Integer.parseInt(args[4]),"scene");
            screenshot(core,root.resolve("scene.png"));
            var before=port.read();
            System.out.println("party="+(before==null?"unavailable":before.party()[0]));
            if(game==CtrGame.OMEGA&&(before==null||before.party()[0]!=6))throw new AssertionError("Party");
            if(args.length>5&&args[5].equals("resize")){
                for(int scale:new int[]{2,3,1}){
                    var options=CtrOptions.load(root);
                    for(int i=0;i<options.size();i++)
                        if(options.row(i).key().equals("resolution_factor"))options.next(i,1);
                    options.write(root);
                    core.configure(root);
                    measure(core,45,"resize");
                    if(core.scale!=scale)throw new AssertionError("Scale");
                    screenshot(core,root.resolve("resize"+scale+".png"));
                }
                for(int i=0;i<70;i++)core.step(i<6?512:0,-1,true);
                screenshot(core,root.resolve("menu.png"));
                core.checkpoint();
            }
        }
        System.out.println("Clean shutdown");
    }
}
