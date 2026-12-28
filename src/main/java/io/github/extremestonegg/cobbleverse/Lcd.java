package io.github.extremestonegg.cobbleverse;

import java.util.ArrayList;

/** LCD-pixel controls. Painting and picking use the very same rectangles. */
final class Lcd {
    record Hit(int key,int x,int y,int w,int h){}
    final ArrayList<Hit> controls=new ArrayList<>();
    final boolean ds;
    final int paper,ink,card,mint,shade,muted,width,base;
    int hover=-1,focus=-1,down=-1;
    Lcd(boolean ds){
        this.ds=ds;width=ds?256:240;base=ds?192:0;
        paper=ds?0xe6eff5:0x88dfc1;ink=ds?0x1b324d:0x103b46;
        card=ds?0xffffff:0xc1f8da;mint=ds?0xc7e3ff:0x9cf4ce;
        shade=ds?0x94b2c8:0x50aa94;muted=ds?0x41678c:0x2a705e;
    }
    void clear(){
        controls.clear();
        if(ds)DexDsLcd.begin();else DexboyLcd.begin();
    }
    void commit(){if(ds)DexDsLcd.commit();else DexboyLcd.commit();}
    void fill(int x,int y,int w,int h,int c){
        if(w<=0||h<=0)return;
        if(ds)DexDsLcd.rect(x,y,w,h,c);else DexboyLcd.fill(x,y,w,h,c);
    }
    void tile(int x,int y,int w,int h,int c){
        fill(x+2,y,w-4,h,c);fill(x,y+2,w,h-4,c);fill(x+1,y+1,w-2,h-2,c);
    }
    void text(String s,int x,int y,int c){text(s,x,y,c,1);}
    void text(String s,int x,int y,int c,int scale){
        if(ds)DexDsLcd.label(s,x,y,c,scale);else DexboyLcd.type(s,x,y,c,scale);
    }
    void center(String s,int x,int y,int c){text(s,x-3*s.length(),y,c);}
    boolean hot(int key){return key>=0&&(key==hover || key==focus);}
    int hit(int pos){
        if(pos<0)return -1;
        int x=pos&255,y=pos>>>8;
        for(int i=controls.size()-1;i>=0;i--){
            var b=controls.get(i);
            if(x>=b.x&&x<b.x+b.w&&y>=b.y&&y<b.y+b.h)return b.key;
        }
        return -1;
    }
    void target(int key,int x,int y,int w,int h){
        if(key>=0)controls.add(new Hit(key,x,y,w,h));
    }
    void tab(boolean reverse){
        if(controls.isEmpty())return;
        int ix=-1;
        for(int i=0;i<controls.size();i++)if(controls.get(i).key==focus)ix=i;
        focus=controls.get(Math.floorMod(ix<0?(reverse?-1:0):ix+(reverse?-1:1),controls.size())).key;
        hover=-1;
    }
    int button(int key,int x,int y,int w,int h,String title,boolean main){
        boolean hot=hot(key),held=down==key&&hot;
        target(key,x,y,w,h);
        int bg=key<0?paper:hot?(ds&&held?0x9ac8f5:mint):main?ink:card;
        int fg=key<0?muted:hot?ink:main?card:ink;
        tile(x,y+1,w,h-1,key<0?shade:ink);
        int top=y+(held?2:0);
        tile(x,top,w,h-2,hot?ink:main?ink:shade);
        tile(x+1,top+1,w-2,h-4,bg);
        if(hot){fill(x+3,top+3,2,h-8,ink);fill(x+w-5,top+3,2,h-8,ink);}
        center(title,x+w/2,top+(h-9)/2,fg);
        return fg;
    }
    void arrow(int key,int x,int y,int w,int h,boolean next){
        int fg=button(key,x,y,w,h,"",false);
        for(int i=-4;i<=4;i++)fill(x+w/2+(next?1:-1)*(2-Math.abs(i))-1,y+h/2-1+i,3,1,fg);
    }
    void sprite(DexIcons set,int id,int phase,int x,int y,int scale){
        if(set==null)return;
        for(int j=0;j<32;j++)for(int i=0;i<32;){
            int color=set.pixel(id,phase,i,j),end=i+1;
            while(end<32 && color==set.pixel(id,phase,end,j))end++;
            if(color>=0)fill(x+i*scale,y+j*scale,(end-i)*scale,scale,color);
            i=end;
        }
    }
    void portrait(BattleArt.Frame frame,int x,int y,int phase,boolean rare){
        int width=frame.size();
        // Leave the transparent padding out of the layout, but keep both
        // animation frames on a common grid. Never interpolate a source pixel.
        int l=width,r=-1,t=width,b=-1;
        byte[] pixels=frame.pixels();
        for(int i=0;i<pixels.length;i++)if(pixels[i]!=0){
            int px=i%width,py=i/width%width;
            l=Math.min(l,px);r=Math.max(r,px);t=Math.min(t,py);b=Math.max(b,py);
        }
        if(r<l)return;
        int scale=Math.min(3,(ds?96:64)/Math.max(r-l+1,b-t+1));
        x-=(l+r+1)*scale/2;y-=(t+b+1)*scale/2;
        for(int j=t;j<=b;j++)for(int i=l;i<=r;){
            int c=frame.at(i,j,phase,rare),end=i+1;
            while(end<width && c==frame.at(end,j,phase,rare))end++;
            if(c>=0)fill(x+i*scale,y+j*scale,(end-i)*scale,scale,c);
            i=end;
        }
    }
}
