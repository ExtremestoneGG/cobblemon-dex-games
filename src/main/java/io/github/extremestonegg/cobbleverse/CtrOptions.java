package io.github.extremestonegg.cobbleverse;

import java.nio.file.Path;
import static io.github.extremestonegg.cobbleverse.CoreOptions.*;

/** Azahar libretro 2127.1.1. Use the tokens read by ParseCoreOptions, not display labels. */
final class CtrOptions {
    static CoreOptions load(Path root){return CoreOptions.load(root,Engine.CTR);}
    static final Choice[] ROWS={
        option("graphics_api","Renderizador","Vulkan usa o motor 3DS 0.0.25. Se a GPU não iniciar, o motor tenta OpenGL. O Minecraft mantém o renderizador dele.","Vulkan|OpenGL","Vulkan|OpenGL").restart(),
        option("resolution_factor","Resolução interna","Renderiza as duas telas em 1×, 2× ou 3×. O 3D fica mais nítido. 1× consome menos GPU.","1|2|3","100%|200%|300%"),
        toggle("async_shader_compilation","Shaders assíncronos","Só no Vulkan. Compila durante a partida. Alguns efeitos podem aparecer com atraso ao entrar em uma área nova.",true).restart(),
        toggle("async_presentation","Apresentação assíncrona","Só no Vulkan. Prepara o próximo quadro em paralelo. Pode acrescentar um quadro de atraso aos controles.",true).restart(),
        toggle("async_custom_loading","Texturas assíncronas","Carrega pacotes de texturas personalizadas em segundo plano quando estão ativos.",true).restart(),
        option("texture_filter","Filtro de textura","Suaviza texturas em 3D. Os filtros mais complexos podem reduzir o desempenho.",
                "none|Bicubic|ScaleForce|xBRZ freescale|MMPX|Anime4K","Nenhum|Bicúbico|ScaleForce|xBRZ|MMPX|Anime4K"),
        option("texture_sampling","Amostragem","Original segue o jogo. Nearest mantém pixels nítidos e linear suaviza bordas.",
                "GameControlled|NearestNeighbor|Linear","Original|Nearest|Linear"),
        toggle("use_disk_shader_cache","Cache de shaders","Reutiliza shaders entre partidas para reduzir engasgos.",true).restart(),
        toggle("shaders_accurate_mul","Precisão de shaders","Deixe ligado para evitar artefatos em cenários 3D.",true),
        option("cpu_clock_percentage","Clock da CPU","100% é o clock do aparelho. Alterar a velocidade emulada pode afetar eventos do jogo.",
                "100|110|120|125|150|175|200|50|60|70|75|80|90","100%|110%|120%|125%|150%|175%|200%|50%|60%|70%|75%|80%|90%"),
        option("render_3d","Estereoscopia","O modo anáglifo usa óculos vermelho e ciano. Ajuste a profundidade na próxima opção.",
                "off|anaglyph|interlaced|reverse-interlaced","Desligado|Anáglifo|Intercalado|Invertido"),
        option("factor_3d","Profundidade 3D","Ajusta a distância entre as imagens dos olhos com estereoscopia ativa.",
                "0|10|20|30|40|50|60|70|80|90|100","0%|10%|20%|30%|40%|50%|60%|70%|80%|90%|100%"),
        option("analog_deadzone","Zona morta","Ignora movimentos pequenos. Uma zona morta alta pode bloquear passos leves do analógico.",
                "15|20|25|30|0|5|10","15%|20%|25%|30%|0%|5%|10%"),
        toggle("enable_touch_pointer_timeout","Ocultar ponteiro","Oculta o indicador de toque do motor após um período ocioso.",true),
        toggle("custom_textures","Texturas personalizadas","Ativa pacotes locais do Azahar. Não altera o cartucho nem instala arquivos.",false).restart(),
        option("language_value","Idioma do sistema","Preferência do console para títulos que seguem o idioma do sistema. Traduções podem exigir inglês.",
                "English|Portuguese|Spanish|French|German|Italian|Japanese|Dutch|Russian|Korean|Simplified Chinese|Traditional Chinese",
                "Inglês|Português|Espanhol|Francês|Alemão|Italiano|Japonês|Holandês|Russo|Coreano|Chinês simpl.|Chinês trad.").restart(),
        option("region_value","Região do sistema","Automática segue o cartucho. Use uma região fixa apenas se o título exigir.",
                "Auto|USA|Europe|Japan|Australia|China|Korea|Taiwan","Automática|EUA|Europa|Japão|Austrália|China|Coreia|Taiwan").restart(),
        option("input_type","Entrada de microfone","Somente sinal simulado. O mod não acessa o microfone do computador.",
                "none|static_noise","Silêncio|Ruído").restart()
    };
}
