package io.github.extremestonegg.cobbleverse;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Perfis de arquivos locais. A identificação não garante compatibilidade com um motor. */
public enum GameProfile {
    EMERALD("PKEMRPT.gba", "BPEE", 16L << 20,
            "801dbb13523385676d129c837165806f12dcac04080a2272b994613831d385d9"),
    RUBY("Ruby.gba", "AXVE", 16L << 20,
            "0d80909998a901c7edef5942068585bc855a85aec7e083aa6aeff84a5b2f8ec0"),
    SAPPHIRE("Sapphire.gba", "AXPE", 16L << 20,
            "02ca41513580a8b780989dee428df747b52a0b1a55bec617886b4059eb1152fb"),
    FIRERED("FireRed.gba","BPRE",16L << 20,
            "7365237493b5aa968dca8fe5b59d33ba1b594945fe009cfdeb752c866943ca21"),
    LEAFGREEN("LeafGreen.gba","BPGE",16L << 20,
            "45b859a9aeaaba2911809c2efb5e90f26447aa499e83067b2b6bc5b3cb69cddb"),
    BLACK("PK Preto PT-BR.nds", "IRBO", 256L << 20,
            "ad2873936b98701978d7fc06405d20adda0081efee4f5d2fbae62cfa193472e1"),
    WHITE("White.nds", "IRAO", 268435456L,
            "fb5f7beee276c44123794208295449ca016ff875b3f8b3d2761fe86b6bb08162"),
    BLACK2("Black2.nds", "IREO", 288226393L,
            "71eea949f5052213a2d708b4816ce65817c389f3b689e5d8c011b451ed071af2"),
    WHITE2("White2.nds", "IRDO", 293260377L,
            "63a52ee8c4765294b965160b3dab0b913c01b54b4fc188d8d906966cc9e1a44a"),
    PLATINUM("Platinum.nds", "CPUE", 134217728L,
            "7ac63dbf0c41620feb78567a4a9f32c5d71487ea0ef35e9c272cce1f8aced8dd"),
    HEARTGOLD("HeartGold.nds", "IPKE", 134217728L,
            "3c6e41fe038b616c425ca45ce5da74d8af77f71698a90db41982b5b82cbbadd3"),
    SOULSILVER("SoulSilver.nds", "IPGE", 134217728L,
            "eb00975e24ca654e9db8a967cd7b0dc2b5e5262d65db883722684e2824e4a0f4"),
    CTR_X(CtrGame.X),
    CTR_Y(CtrGame.Y),
    CTR_OMEGA(CtrGame.OMEGA),
    CTR_ALPHA(CtrGame.ALPHA),
    CTR_SUN(CtrGame.SUN),
    CTR_MOON(CtrGame.MOON),
    CTR_ULTRA_SUN(CtrGame.ULTRA_SUN),
    CTR_ULTRA_MOON(CtrGame.ULTRA_MOON);

    final CtrGame ctr;
    GameProfile(CtrGame g){
        ctr=g;code=g.titleId;fileName=g.name()+".cci";size=g.bytes;sha256=g.sha;
    }
    static final java.util.List<GameProfile> CARTRIDGES=java.util.Arrays.stream(values()).filter(g->g.ctr==null).toList();
    static GameProfile of(CtrGame g){return valueOf("CTR_"+g.name());}
    public final String fileName;
    public final String code;
    public final long size;
    public final String sha256;

    GameProfile(String fileName, String code, long size, String sha256) {
        ctr=null;
        this.fileName = fileName;
        this.code = code;
        this.size = size;
        this.sha256 = sha256;
    }

    static final java.util.List<GameProfile> GBA=java.util.List.of(EMERALD,RUBY,SAPPHIRE,FIRERED,LEAFGREEN);
    static final java.util.List<GameProfile> DS=java.util.List.of(BLACK,WHITE,BLACK2,WHITE2,PLATINUM,HEARTGOLD,SOULSILVER);
    boolean ds(){return fileName.endsWith(".nds");}
    boolean gen4(){return this==HEARTGOLD || this==SOULSILVER || this==PLATINUM;}
    int memberBytes(){return ctr!=null?260:gen4()?236:220;}
    int storedBytes(){return ctr!=null?232:136;}
    int boxCount(){return ctr!=null?(ctr.species==721?31:32):gen4()?18:24;}
    int partyBytes(){return 4+6*memberBytes();}
    int pcBytes(){return boxCount()*30*storedBytes();}
    boolean linked(){return !ds() || DS.contains(this);}
    String title(){return ctr!=null?ctr.title:this==EMERALD?"Emerald":this==BLACK?"Black":fileName.substring(0,fileName.length()-4);}
    boolean english(){return this==RUBY || this==SAPPHIRE;}
    boolean kanto(){return this==FIRERED || this==LEAFGREEN;}
    int gameId(){return switch(this){
        case SAPPHIRE->1; case RUBY->2; case EMERALD->3; case FIRERED->4; case LEAFGREEN->5;
        default->throw new IllegalStateException();
    };}
    int tint(){return switch(this){
        case RUBY->0xffff9e9e; case SAPPHIRE->0xff93c7ff; case FIRERED->0xffffb087;
        case WHITE->0xffe2f4ff;case BLACK2->0xff83ecff;case WHITE2->0xffffa78c;
        case HEARTGOLD->0xffffcd44;case SOULSILVER->0xffb5c7ff;case PLATINUM->0xfff56868;
        case BLACK->0xffc1bcff; case LEAFGREEN->0xffc1ef88; default->0xff8af5cb;
    };}
    record Layout(int stats,int learn,int national,int names,int moves,int xp){}
    // Offsets are specific to the exact local dump, including the two PT-BR layouts.
    Layout layout(){return switch(this){
        case EMERALD -> new Layout(0x3203cc,0x32937c,0x31dc80,0x3185c8,0x31c898,0x31f72c);
        case RUBY -> new Layout(0x1fec30,0x207be0,0x1fc52c,0x1f7184,0x1fb144,0x1fdf90);
        case SAPPHIRE -> new Layout(0x1febc0,0x207b70,0x1fc4bc,0x1f7114,0x1fb0d4,0x1fdf20);
        case FIRERED -> new Layout(0x2668ac,0x26f8dc,0x264114,0x257734,0x262d2c,0x265c0c);
        case LEAFGREEN -> new Layout(0x266888,0x26f8bc,0x2640f0,0x257710,0x262d08,0x265be8);
        default->throw new IllegalStateException();
    };}
    Path folder(Path root,java.util.UUID player){
        if(ctr!=null)return root.resolve("saves").resolve(player.toString()).resolve(name());
        if(ds())return DsCore.directory(root,player,this);
        Path base=root.resolve("saves").resolve(player.toString()).resolve(title().toLowerCase(java.util.Locale.ROOT))
                .resolve(sha256);
        // The two emulators' checkpoints are incompatible. Never open a legacy slot with mGBA.
        if(this==EMERALD && Files.exists(base.resolve("gen3-v2"),LinkOption.NOFOLLOW_LINKS))
            return base.resolve("gen3-v2");
        return base.resolve("mgba-v1");
    }
    boolean legacy(Path root,java.util.UUID player){
        return this==EMERALD && folder(root,player).endsWith("gen3-v2");
    }
    public Path verify(Path romsDir) throws IOException {
        return inspect(romsDir).path();
    }

    public String describe(Path romsDir) throws IOException {
        return inspect(romsDir).description();
    }

    private record Inspection(Path path, String description) {}

    private Inspection inspect(Path romsDir) throws IOException {
        Path file = romsDir.toAbsolutePath().normalize().resolve(fileName);
        for (Path dir = file.getParent(); dir != null; dir = dir.getParent()) {
            if (!Files.isDirectory(dir, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Pasta de ROMs ausente ou vinculada por link");
            }
        }
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
                || !fileName.equals(file.toRealPath(LinkOption.NOFOLLOW_LINKS).getFileName().toString())) {
            throw new IOException("Arquivo ausente, com nome diferente ou vinculado por link. Esperado " + fileName);
        }
        try (FileChannel input = FileChannel.open(file, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            if (input.size() != size) throw new IOException("Tamanho incorreto para " + fileName);
            ByteBuffer header = readBlock(input, 0, 512);
            String found = new String(header.array(), !ds() ? 0xac : 0x0c, 4, StandardCharsets.US_ASCII);
            if (!code.equals(found)) throw new IOException("Código de cabeçalho diferente de " + code);
            int revision = Byte.toUnsignedInt(header.get(!ds() ? 0xbc : 0x1e));
            if (!sha256.equals(digest(input))) throw new IOException("SHA-256 fora do perfil de " + code);
            String details = ds() ? checkOverlays(input, header) : "";
            return new Inspection(file, code + (english()?" EN rev. ":" PT-BR rev. ") + revision + " | SHA-256 " + sha256.substring(0, 12) + details);
        }
    }

    private String digest(FileChannel input) throws IOException {
        MessageDigest hash;
        try {
            hash = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        ByteBuffer buffer = ByteBuffer.allocate(128 * 1024);
        long count = 0;
        input.position(0);
        while (input.read(buffer) != -1) {
            count += buffer.position();
            if (count > size) throw new IOException("A ROM mudou durante a leitura");
            hash.update(buffer.flip());
            buffer.clear();
        }
        return HexFormat.of().formatHex(hash.digest());
    }

    // As tabelas são lidas somente depois da validação do hash do perfil.
    private String checkOverlays(FileChannel input, ByteBuffer header) throws IOException {
        int fatBytes = header.getInt(0x4c);
        int arm9Bytes = header.getInt(0x54);
        int overlays=switch(this){case BLACK,WHITE->237;case BLACK2,WHITE2->344;case PLATINUM->122;case HEARTGOLD,SOULSILVER->129;default->0;};
        if (fatBytes <= 0 || fatBytes % 8 != 0 || fatBytes > 65536 * 8
                || arm9Bytes != overlays * 32 || header.getInt(0x5c) != 0) {
            throw new IOException("Tamanhos de FAT ou tabelas de overlays incompatíveis com "+title());
        }
        ByteBuffer fat = readBlock(input, header.getInt(0x48), fatBytes);
        ByteBuffer table = readBlock(input, header.getInt(0x50), arm9Bytes);
        for (int offset = 0; offset < arm9Bytes; offset += 32) {
            int id = table.getInt(offset + 0x18);
            if (id < 0 || id >= fatBytes / 8) throw new IOException("Overlay ARM9 ausente na FAT");
            int start = fat.getInt(id * 8);
            int end = fat.getInt(id * 8 + 4);
            int flags = table.getInt(offset + 0x1c);
            int length = (flags & 0x01000000) != 0 ? flags & 0x00ffffff : table.getInt(offset + 8);
            if (start < 0 || end <= start || end > size || end - start != length) {
                throw new IOException("Overlay ARM9 inválido no índice " + offset / 32);
            }
        }
        return " | " + arm9Bytes / 32 + " overlays ARM9 | " + fatBytes / 8 + " entradas FAT";
    }

    private static ByteBuffer readBlock(FileChannel input, int offset, int length) throws IOException {
        if (offset < 0 || (long) offset + length > input.size()) throw new IOException("Bloco fora da ROM");
        ByteBuffer block = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);
        input.position(offset);
        while (block.hasRemaining()) {
            if (input.read(block) == -1) throw new EOFException("ROM truncada");
        }
        return block.flip();
    }
}
