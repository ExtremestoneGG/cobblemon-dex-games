package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

/** Read once alongside the cover, from the exact local cartridge validated by DexIcons. */
record DsMove(int type,int category,int power,int accuracy,int pp,int effect,int chance) {
    static DsMove[] read(FileChannel f,GameProfile game)throws IOException {
        int archive=switch(game){
            case PLATINUM->445;
            case HEARTGOLD,SOULSILVER->140;
            case BLACK,WHITE->263;
            case BLACK2,WHITE2->368;
            default->throw new IOException("Cartucho incompatível");
        };
        boolean iv=game.gen4();
        int count=iv?467:559;
        var fat=DexIcons.block(f,72,8);
        if(fat.getInt(4)<8*(archive+1))throw new IOException("Arquivo de golpes ausente");
        var entry=DexIcons.block(f,fat.getInt(0)+8*archive,8);
        var b=DexIcons.block(f,entry.getInt(0),entry.getInt(4)-entry.getInt(0));
        if(b.limit()<28+8*(count+1)||b.getInt(0)!=0x4352414e||b.getShort(24)<=count)
            throw new IOException("Catálogo de golpes inválido");
        int names=16+b.getInt(20);
        if(names<28+8*(count+1)||names>b.limit()-8)throw new IOException("Índice de golpes inválido");
        int data=names+b.getInt(names+4)+8;
        if(data<names+16||data>=b.limit())throw new IOException("Dados de golpes ausentes");
        var out=new DsMove[count+1];
        for(int id=1;id<=count;id++){
            int pos=28+8*id,start=b.getInt(pos),end=b.getInt(pos+4);
            if(start<0||end<start||end>b.limit()-data||end-start!=(iv?16:36))
                throw new IOException("Registro de golpe inválido "+id);
            out[id]=decode(b,data+start,iv);
        }
        return out;
    }
    private static DsMove decode(ByteBuffer b,int i,boolean iv)throws IOException{
        int type=b.get(i+(iv?4:0))&255;
        if(iv)type=type==9?17:type>9?type-1:type; // Curse had no ordinary type in Gen IV.
        int kind=b.get(i+2)&255;
        if(kind>2||type>17)throw new IOException("Categoria de golpe incompatível");
        if(!iv)kind=(kind+2)%3;
        int effect=b.getShort(i+(iv?0:16))&65535;
        int chance=b.get(i+(iv?7:10))&255;
        if(!iv && (effect==31||effect==158))chance=b.get(i+15)&255;
        int accuracy=b.get(i+(iv?5:4))&255;
        return new DsMove(type,kind,b.get(i+3)&255,accuracy==101?0:accuracy,
                b.get(i+(iv?6:5))&255,effect,chance);
    }
    String note(){
        String verb=switch(effect){
            case 2->"ENVENENAR";
            case 4->"QUEIMAR";
            case 5->"CONGELAR";
            case 6->"PARALISAR";
            case 31,158->"FAZER O ALVO HESITAR";
            default->null;
        };
        if(verb!=null && chance>0 && chance<=100)return chance+"% DE CHANCE DE "+verb+(effect==31||effect==158?".":" O ALVO.");
        return switch(effect){
            case 0->"CAUSA DANO DIRETO AO ALVO.";
            case 1->"FAZ O ALVO DORMIR.";
            case 3->"RECUPERA PV COM PARTE DO DANO CAUSADO.";
            case 18->"REDUZ O ATAQUE DO ALVO.";
            case 33->"ENVENENA O ALVO. O DANO AUMENTA A CADA TURNO.";
            case 50->"AUMENTA MUITO O ATAQUE DO USUARIO.";
            case 66->"ENVENENA O ALVO.";
            case 67->"PARALISA O ALVO.";
            default->null;
        };
    }
}
