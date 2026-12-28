package io.github.extremestonegg.cobbleverse;

import java.io.IOException;
import java.nio.channels.FileChannel;
import static io.github.extremestonegg.cobbleverse.DexIcons.block;

/** National entries of the selected, verified GBA revision, folded into the handheld font. */
final class GbaDex {
    private GbaDex(){}
    static String[] read(FileChannel f,GameProfile game)throws IOException{
        int at=switch(game){
            case EMERALD->0x56b5dc;case RUBY->0x3b18a4;case SAPPHIRE->0x3b1900;
            case FIRERED->0x46509c;case LEAFGREEN->0x464d8c;
            default->throw new IOException("Sem texto GBA para esta edição");
        };
        int stride=game==GameProfile.EMERALD?32:game==GameProfile.RUBY||game==GameProfile.SAPPHIRE?36:44;
        var table=block(f,at,386*stride);
        String[] entries=new String[387];
        for(int i=1;i<=386;i++){
            var text=new StringBuilder();
            for(int j=0;j<(stride==36?2:1);j++){
                int p=table.getInt((i-1)*stride+4+j*4)-0x08000000;
                var line=block(f,p,256);
                if(j!=0)text.append(' ');
                int v;
                while((v=line.get()&255)!=255){
                    char c=letter(v);
                    if(c!=' ' || !text.isEmpty() && text.charAt(text.length()-1)!=' ')text.append(c);
                }
            }
            entries[i]=text.toString().trim();
        }
        return entries;
    }
    private static char letter(int v){
        if(v>=187 && v<=238)return (char)('A'+(v-187)%26);
        if(v>=161 && v<=170)return (char)('0'+v-161);
        return switch(v){
            case 1,2,3,0x16,0x17,0x1d,0x68,0xf1,0xf4->'A';
            case 4,0x19->'C';case 5,6,7,0x1b,0x1c->'E';
            case 0x21,0x6f->'I';case 0x0e,0x23,0x24,0xf5->'O';case 0x27->'U';
            case 0xad->'.';case 0xab->'!';case 0xac->'?';case 0xb8,0x36->',';
            case 0xae->'-';case 0xba->'/';case 0xb4->'\'';case 0x5c->'(';case 0x5d->')';
            default->' ';
        };
    }
}
