package io.github.extremestonegg.cobbleverse;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Allow-listed libretro options only. No save path, firmware or executable is configurable here. */
final class CoreOptions {
    enum Engine {
        GBA("mGBA","mgba_","mgba/video.properties"),
        DS("DeSmuME","desmume_","ds/video.properties"),
        CTR("Azahar","citra_","3ds/video.properties");
        final String title,prefix,file;
        Engine(String title,String prefix,String file){this.title=title;this.prefix=prefix;this.file=file;}
    }
    record Choice(String key,String name,String help,String[] values,String[] labels,boolean boot){
        Choice {
            if(values.length==0 || values.length!=labels.length)throw new IllegalArgumentException(key);
        }
        Choice restart(){return new Choice(key,name,help,values,labels,true);}
    }
    static Choice option(String key,String name,String help,String values,String text){
        return new Choice(key,name,help,values.split("\\|"),text.split("\\|"),false);
    }
    static Choice toggle(String key,String name,String help,boolean on){
        return option(key,name,help,on?"enabled|disabled":"disabled|enabled",on?"Ligado|Desligado":"Desligado|Ligado");
    }
    private static final Choice[] GBA={
        option("color_correction","Correção de cor","Simula as cores da tela original no mGBA. É independente do filtro da tela do Minecraft.",
                "OFF|GBA|GBC|Auto","Desligada|GBA|GBC|Automática"),
        option("interframe_blending","Mistura de quadros","Ajuda em transparências que piscam. A simulação LCD pode deixar rastros.",
                "OFF|mix|mix_smart|lcd_ghosting|lcd_ghosting_fast","Desligada|Média|Adaptativa|LCD|LCD leve"),
        toggle("audio_low_pass_filter","Filtro de áudio","Reduz frequências agudas do jogo. A intensidade fica na próxima opção.",false),
        option("audio_low_pass_range","Filtro de áudio • nível","Ajusta a intensidade do filtro de áudio quando ele está ligado.",
                "60|65|70|75|80|85|90|95|5|10|15|20|25|30|35|40|45|50|55","60%|65%|70%|75%|80%|85%|90%|95%|5%|10%|15%|20%|25%|30%|35%|40%|45%|50%|55%"),
        option("idle_optimization","CPU em espera","A otimização pula ciclos ociosos. Mantenha o modo padrão se o jogo apresentar lentidão ou falhas.",
                "Remove Known|Detect and Remove|Don't Remove","Padrão|Detectar|Desligada").restart(),
        option("solar_sensor_level","Sensor solar","Simula luz em cartuchos que usam esse sensor. Não afeta jogos sem esse recurso.",
                "0|1|2|3|4|5|6|7|8|9|10","0|1|2|3|4|5|6|7|8|9|10")
    };
    private static final Choice[] DS={
        option("gfx_texture_scaling","Texturas xBRZ","Aumenta as texturas 3D antes da exibição. A escala de resolução é um ajuste separado.",
                "1|2|4","Original|2×|4×"),
        toggle("gfx_highres_interpolate_color","Interpolação 3D","Suaviza as cores do renderizador Soft3D em resolução acima de 100%.",false),
        toggle("gfx_texture_deposterize","Suavizar gradientes","Reduz faixas de cor em texturas. Pode aumentar o custo de renderização.",false),
        toggle("gfx_edgemark","Contornos 3D","Aplica os contornos escolhidos pelo jogo nos modelos 3D.",true),
        toggle("gfx_linehack","Correção de linhas","Correção do Soft3D para linhas finas. Compare os modos em cenários com pixels piscando.",true),
        toggle("gfx_txthack","Correção de textura","Usa o tratamento alternativo de coordenadas do Soft3D.",false),
        option("num_cores","Núcleos da CPU","Mais núcleos podem acelerar o 3D. Reduza se o Minecraft ficar lento.",
                "2|3|4|1","2|3|4|1"),
        option("cpu_mode","Execução da CPU","JIT prioriza desempenho. O interpretador é uma alternativa lenta para diagnóstico.",
                "jit|interpreter","JIT|Interpretador").restart(),
        option("jit_block_size","Bloco JIT","O perfil original usa 100 instruções por bloco. Teste 12 se houver falhas.",
                "100|1|4|8|12|16|24|32|48|64|80","100|1|4|8|12|16|24|32|48|64|80").restart(),
        toggle("advanced_timing","Temporização precisa","Simula os tempos do barramento do DS. Desligar pode mudar o comportamento de jogos.",true),
        toggle("load_to_memory","Carregar ROM na RAM","Reduz leituras do disco. Exige memória extra equivalente ao tamanho do jogo.",false).restart(),
        option("firmware_language","Idioma do sistema","Define o idioma do DS para jogos que consultam o firmware.",
                "Auto|English|Spanish|French|German|Italian|Japanese","Automático|Inglês|Espanhol|Francês|Alemão|Italiano|Japonês").restart(),
        option("pointer_stylus_pressure","Pressão da caneta","Ajusta a pressão enviada a jogos que distinguem a intensidade do toque.",
                "50|60|70|80|90|100|10|20|30|40","50%|60%|70%|80%|90%|100%|10%|20%|30%|40%"),
        option("pointer_colour","Cor da caneta","Cor do indicador do próprio DeSmuME. A mira do Minecraft permanece separada.",
                "white|black|red|blue|yellow","Branco|Preto|Vermelho|Azul|Amarelo")
    };
    private final Engine engine;
    private final Choice[] rows;
    private final int[] indices;
    private CoreOptions(Engine engine){
        this.engine=engine;
        rows=switch(engine){case GBA->GBA;case DS->DS;case CTR->CtrOptions.ROWS;};
        indices=new int[rows.length];
    }
    int size(){return rows.length;}
    Choice row(int n){return rows[n];}
    String text(int n){return rows[n].labels[indices[n]];}
    void next(int n,int step){indices[n]=Math.floorMod(indices[n]+step,rows[n].values.length);}
    void reset(){Arrays.fill(indices,0);}
    Map<String,String> variables(){return variables(false);}
    Map<String,String> variables(boolean live){
        var result=new LinkedHashMap<String,String>();
        for(int i=0;i<rows.length;i++){
            if(!live||!rows[i].boot)result.put(engine.prefix+rows[i].key,rows[i].values[indices[i]]);
        }
        return result;
    }
    boolean differs(CoreOptions other){return !Arrays.equals(indices,other.indices);}
    boolean needsRestart(CoreOptions other){
        for(int i=0;i<rows.length;i++)if(rows[i].boot&&indices[i]!=other.indices[i])return true;
        return false;
    }
    static CoreOptions load(Path root,Engine engine){
        var result=new CoreOptions(engine);
        Path f=root.resolve(engine.file);
        if(Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS))try(var in=Files.newInputStream(f,LinkOption.NOFOLLOW_LINKS)){
            if(Files.size(f)>16384)return result;
            var p=new Properties();p.load(in);
            for(int i=0;i<result.size();i++){
                var row=result.rows[i];
                String v=p.getProperty(row.key);
                if(engine==Engine.CTR&&row.key.equals("texture_filter")&&"xBRZ".equals(v))v="xBRZ freescale";
                result.indices[i]=Math.max(0,Arrays.asList(row.values).indexOf(v));
            }
        }catch(IOException|IllegalArgumentException ignored){}
        return result;
    }
    void write(Path root)throws IOException{
        Path file=root.resolve(engine.file),dir=Files.createDirectories(file.getParent());
        if(!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS))throw new IOException("Pasta de ajustes inválida.");
        var tmp=Files.createTempFile(dir,"video-",".tmp");
        try{
            var p=new Properties();
            for(int i=0;i<rows.length;i++)p.setProperty(rows[i].key,rows[i].values[indices[i]]);
            try(var out=Files.newOutputStream(tmp)){p.store(out,"Dex Games / "+engine.title);}
            Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }finally{Files.deleteIfExists(tmp);}
    }
}
