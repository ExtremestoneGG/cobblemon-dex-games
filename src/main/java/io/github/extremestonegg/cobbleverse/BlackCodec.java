package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;

/** One local PK5 adapter per session. No work on either render or integrated server thread. */
final class BlackCodec implements AutoCloseable {
    private final Process process;
    private final DataInputStream in;
    private final OutputStream out;
    final String[] abilities,items;
    final Map<String,Integer> itemIds=new HashMap<>();
    final GameProfile game;
    final int recordBytes;
    BlackCodec(Path root) throws IOException {this(root,GameProfile.BLACK);}
    BlackCodec(Path root,GameProfile game) throws IOException {
        if(!game.ds()&&game.ctr==null)throw new IOException("Cartucho incompatível.");
        this.game=game;
        abilities=new String[game.ctr==null?165:234];items=new String[game.ctr==null?639:960];
        recordBytes=game.ctr!=null?480:game.gen4()?456:220;
        var adapter=EngineBundle.BLACK.prepare(root);
        Files.createDirectories(root.resolve("ds/runtime"));
        var builder=new ProcessBuilder(adapter.toString(),game.name()).directory(adapter.getParent().toFile());
        builder.environment().put("DOTNET_BUNDLE_EXTRACT_BASE_DIR",adapter.getParent().resolve("runtime").toString());
        process=builder
                .redirectError(ProcessBuilder.Redirect.appendTo(root.resolve("ds/runtime/codec.log").toFile())).start();
        in=new DataInputStream(new BufferedInputStream(process.getInputStream()));
        out=new BufferedOutputStream(process.getOutputStream());
    }
    private String label() throws IOException {
        int n=in.readUnsignedByte();
        if(n>=128)throw new IOException("Nome fora do catálogo.");
        return Normalizer.normalize(new String(in.readNBytes(n),StandardCharsets.UTF_8),Normalizer.Form.NFD)
                .replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).replace("'","").replace("’","");
    }
    void catalog(EmeraldSave.Tables t)throws IOException{
        if(t.profile!=game || in.readInt()!=(game.ctr!=null?(game.ctr.species==721?0x43504436:0x43504437):game.gen4()?0x43504434:0x43504435))throw new IOException("Perfil de dados do DS incorreto.");
        for(int i=1;i<t.dex.length;i++){
            t.dex[i]=t.species[i]=i;
            t.gender[i]=in.readUnsignedByte();
            t.growth[i]=in.readUnsignedByte();
            for(int a=0;a<2;a++)t.types[i][a]=in.readUnsignedByte();
            for(int a=0;a<6;a++)t.base[i][a]=in.readUnsignedByte();
            for(int a=0;a<3;a++)t.abilities[i][a]=in.readUnsignedByte();
            int[] learn=t.learnsets[i]=new int[in.readUnsignedByte()];
            for(int j=0;j<learn.length;j++)learn[j]=(Short.toUnsignedInt(Short.reverseBytes(in.readShort())))|(in.readUnsignedByte()<<10);
        }
        for(int g=0;g<6;g++)for(int i=1;i<=100;i++)t.experience[g][i]=Integer.reverseBytes(in.readInt());
        for(int i=1;i<t.pp.length;i++)t.pp[i]=in.readUnsignedByte();
        for(int i=1;i<abilities.length;i++)abilities[i]=label().replaceAll("[^a-z0-9]","");
        for(int i=1;i<items.length;i++){
            String key=label().replaceAll("[^a-z0-9]+","_").replaceAll("_$","");
            // Ordinary held items only. Exclude mail, discs, key items and placeholders.
            if((game.gen4() && i>467) || i>=113 && i<=136 || i>=328 && i<=536 || (i>=565 && !(game.ctr!=null &&
                    (i>=639&&i<=640 || i>=644&&i<=650 || i>=656&&i<=685 || i>=686&&i<=688 ||
                    i>=752&&i<=770 || game.ctr.species>721 && i>=776&&i<=794))) || key.isEmpty())continue;
            items[i]=key;itemIds.put(key,i);
        }
        if(t.abilities[1][0]!=65 || t.growth[1]!=3 || t.pp[33]!=35 || !"overgrow".equals(abilities[65]))
            throw new IOException("Catálogo do DS incompatível.");
    }
    // The live 3DS PC uses a title-specific empty record with nonzero metadata.
    // Recognize it only after a successful native decode, then compare the entire record.
    private byte[] emptySlot;
    // While this campaign is open a duplicate from an imported save must never
    // take over the identity of the active member after an exchange with the PC.
    final Map<Integer,byte[]> reservedCopies=new HashMap<>();
    final Set<String> repeated=new HashSet<>();
    final Map<String,CampaignPokemon> stagedParty=new HashMap<>();
    boolean empty(byte[] bytes,int offset){
        return emptySlot!=null && Arrays.equals(bytes,offset,offset+232,emptySlot,0,232);
    }
    byte[] convert(byte[] src,boolean encode,boolean party)throws IOException{
        int size=party?game.memberBytes():game.storedBytes();
        if(src.length!=(encode?recordBytes:size))throw new IOException("Registro do DS incompleto.");
        if(game.ctr!=null && encode && !party && emptySlot!=null && Arrays.equals(src,new byte[recordBytes]))
            return emptySlot.clone();
        out.write((encode?2:0)+(party?1:0));out.write(src);out.flush();
        int result=in.read();
        if(result<0)throw new EOFException("Adaptador do DS encerrado.");
        if(result==0)throw new IOException("Registro do DS inválido. Equipe preservada.");
        byte[] data=new byte[encode?size:recordBytes];
        in.readFully(data);
        if(game.ctr!=null && !encode && !party && data[8]==0 && data[9]==0)emptySlot=src.clone();
        return data;
    }
    public void close(){
        try{out.close();in.close();}catch(IOException ignored){}
        process.destroy();
    }
}
