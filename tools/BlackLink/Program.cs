// SPDX-License-Identifier: GPL-3.0-or-later
using System.Text;
using PKHeX.Core;

// Local PK4/PK5 file-format adapter. Only boxed and party records and public game tables
// cross this pipe. The adapter has no access to any emulator or world through the protocol.
using var input = new BinaryReader(Console.OpenStandardInput());
using var output = new BinaryWriter(Console.OpenStandardOutput());
if(args.Length==2 && args[0]=="gba-bag"){
    GbaInventory.Run(input,output,args[1]);return;
}
if(args.Length==2 && args[0] is "inspect-3ds" or "inspect-live"){
    Read3ds(input,output,args[1],args[0]=="inspect-live");return;
}
var names = GameInfo.GetStrings("en");
var game=args.Length==0?"BLACK":args[0];
if(game.StartsWith("CTR_",StringComparison.Ordinal)){
    CtrAdapter(input,output,game[4..],names);return;
}
bool four=game is "HEARTGOLD" or "SOULSILVER" or "PLATINUM";
output.Write(four?0x34445043:0x35445043);
for (ushort i=1; i<=(four?493:649); i++) {
    PersonalInfo s=game switch {
        "HEARTGOLD" or "SOULSILVER"=>PersonalTable.HGSS[i],
        "PLATINUM"=>PersonalTable.Pt[i],
        "BLACK2" or "WHITE2"=>PersonalTable.B2W2[i],
        _=>PersonalTable.BW[i]
    };
    output.Write(s.Gender);
    output.Write(s.EXPGrowth);
    output.Write((byte)s.Type1);
    output.Write((byte)s.Type2);
    output.Write((byte)s.HP);
    output.Write((byte)s.ATK);
    output.Write((byte)s.DEF);
    output.Write((byte)s.SPE);
    output.Write((byte)s.SPA);
    output.Write((byte)s.SPD);
    output.Write((byte)s.GetAbilityAtIndex(0));
    output.Write((byte)s.GetAbilityAtIndex(1));
    output.Write((byte)(four?0:s.GetAbilityAtIndex(2)));
    var learn = game switch {
        "HEARTGOLD" or "SOULSILVER"=>LearnSource4HGSS.Instance.GetLearnset(i,0),
        "PLATINUM"=>LearnSource4Pt.Instance.GetLearnset(i,0),
        "BLACK2" or "WHITE2"=>LearnSource5B2W2.Instance.GetLearnset(i,0),
        _=>LearnSource5BW.Instance.GetLearnset(i,0)
    };
    var moves = learn.GetAllMoves();
    var levels = learn.GetAllLevels();
    output.Write(checked((byte)moves.Length));
    for (int j=0; j<moves.Length; j++) {
        output.Write(moves[j]);
        output.Write(levels[j]);
    }
}
for(byte g=0;g<6;g++)
    for(byte i=1;i<=100;i++) output.Write(Experience.GetEXP(i,g));
for(ushort i=1;i<=(four?467:559);i++) output.Write(MoveInfo.GetPP(four?EntityContext.Gen4:EntityContext.Gen5,i));
for(int i=1;i<=164;i++) output.Write(names.Ability[i]);
for(int i=1;i<=638;i++) output.Write(names.Item[i]);
output.Flush();
if(four){GenerationFour(input,output);return;}
var buffer = new byte[220];
while(true) {
    int op = input.BaseStream.ReadByte();
    if(op<0)break;
    int size = (op&1)!=0 ? 220 : 136;
    if(op>3)throw new InvalidDataException();
    var raw = input.ReadBytes(op<2 ? size : 220);
    if(raw.Length!=(op<2 ? size : 220))break;
    try {
        if(op<2) {
            var p=new PK5(raw);
            if(!p.Valid || p.Sanity!=0 || p.Species>649)throw new InvalidDataException();
            p.WriteDecryptedDataParty(buffer);
        } else {
            var p=new PK5();
            raw.CopyTo(p.Data);
            if(p.Species>649 || p.IsEgg || p.Form!=0 || p.Sanity!=0)throw new InvalidDataException();
            if(p.Species!=0) {
                if(!p.IsNicknamed && p.Nickname.Length==0)
                    p.Nickname=SpeciesName.GetSpeciesNameGeneration(p.Species, p.Language, 5);
                if(size==220) {
                    int hp=p.Stat_HPCurrent,condition=p.Status_Condition;
                    p.ResetPartyStats();
                    p.Stat_HPCurrent=Math.Min(hp,p.Stat_HPMax);
                    p.Status_Condition=condition;
                }
            }
            if(size==220)p.WriteEncryptedDataParty(buffer);
            else p.WriteEncryptedDataStored(buffer);
            var check=new PK5(buffer.AsSpan(0,size).ToArray());
            if(!check.Valid || check.Species!=p.Species || check.PID!=p.PID)throw new InvalidDataException();
        }
        output.Write((byte)1);
        output.Write(buffer,0,op<2 ? 220 : size);
    } catch(Exception e) when(e is InvalidDataException or ArgumentException or IndexOutOfRangeException) {
        output.Write((byte)0);
    }
    output.Flush();
}

// The first 220 bytes expose shared fields. The trailing PK4 is an unmodified
// template for ribbons, nickname padding, encounter data and party-only fields.
static void GenerationFour(BinaryReader input,BinaryWriter output) {
    const int shared=220, full=236;
    var buffer=new byte[shared+full];
    while(true){
        int op=input.BaseStream.ReadByte();
        if(op<0)return;
        if(op>3)throw new InvalidDataException();
        int size=(op&1)==0?136:full;
        int count=op<2?size:buffer.Length;
        var raw=input.ReadBytes(count);
        if(raw.Length!=count)return;
        try{
            if(op<2){
                var p=new PK4(raw);
                if(!p.Valid || p.Sanity!=0 || p.Species>493)throw new InvalidDataException();
                p.WriteDecryptedDataParty(buffer.AsSpan(shared));
                buffer.AsSpan(shared,shared).CopyTo(buffer);
                buffer[65]=(byte)p.Nature;
                buffer[131]=p.Ball;
                var nick=buffer.AsSpan(72,22);
                nick.Clear();
                if(p.IsNicknamed)Encoding.Unicode.GetBytes(p.Nickname,nick);
                var status=(uint)p.Status_Condition;
                buffer[136]=(byte)((status&7)!=0?2:(status&128)!=0?6:(status&8)!=0?1:
                    (status&16)!=0?3:(status&32)!=0?4:(status&64)!=0?5:0);
            } else {
                var p=new PK4();
                raw.AsSpan(shared).CopyTo(p.Data);
                bool fresh=p.Species==0;
                ushort previous=p.Species;
                bool wasNamed=p.IsNicknamed;
                string old=p.Nickname;
                int priorStatus=p.Status_Condition;
                raw.AsSpan(0,4).CopyTo(p.Data);
                raw.AsSpan(8,56).CopyTo(p.Data[8..]);
                p.Data[64]=raw[64];
                if(p.Species>493 || p.IsEgg || p.Form!=0 || p.Sanity!=0)throw new InvalidDataException();
                if(p.Species!=0){
                    if((byte)p.Nature!=raw[65])throw new InvalidDataException();
                    if(fresh){
                        p.Version=(GameVersion)raw[95];
                        raw.AsSpan(96,16).CopyTo(p.Data[96..]);
                        raw.AsSpan(123,3).CopyTo(p.Data[123..]);
                        p.Data[132]=raw[132];
                        p.MetLocation=3002;
                    }
                    if(p.IsNicknamed){
                        var name=Encoding.Unicode.GetString(raw,72,22).Split('\0','\uffff')[0];
                        if(name!=old)p.Nickname=name;
                    }else if(previous!=p.Species || wasNamed || old.Length==0)
                        p.Nickname=SpeciesName.GetSpeciesNameGeneration(p.Species,p.Language,4);
                    if(raw[131]!=p.Ball)p.Ball=raw[131];
                    if(size==full){
                        p.ResetPartyStats();
                        p.Stat_HPCurrent=Math.Min((int)BitConverter.ToUInt16(raw,142),p.Stat_HPMax);
                        p.Status_Condition=raw[136] switch{
                            0=>0,1=>8,2=>(priorStatus&7)==0?1:priorStatus,3=>16,4=>32,5=>64,
                            6=>(priorStatus&128)!=0?priorStatus:128,_=>throw new InvalidDataException()
                        };
                    }
                }
                if(size==full)p.WriteEncryptedDataParty(buffer);
                else p.WriteEncryptedDataStored(buffer);
                var check=new PK4(buffer.AsSpan(0,size).ToArray());
                if(!check.Valid || check.Species!=p.Species || check.PID!=p.PID)throw new InvalidDataException();
            }
            output.Write((byte)1);
            output.Write(buffer,0,op<2?buffer.Length:size);
        } catch(Exception e) when(e is InvalidDataException or ArgumentException or IndexOutOfRangeException){
            output.Write((byte)0);
        }
        output.Flush();
    }
}

// Inspect a snapshot supplied over stdin. No filesystem access to the player's save.
static void Read3ds(BinaryReader input,BinaryWriter output,string game,bool live)
{
    var (version,len,max)=game switch {
        "X"=>(GameVersion.X,0x65600,721),
        "Y"=>(GameVersion.Y,0x65600,721),
        "OMEGA"=>(GameVersion.OR,0x76000,721),
        "ALPHA"=>(GameVersion.AS,0x76000,721),
        "SUN"=>(GameVersion.SN,0x6be00,802),
        "MOON"=>(GameVersion.MN,0x6be00,802),
        "ULTRA_SUN"=>(GameVersion.US,0x6cc00,807),
        "ULTRA_MOON"=>(GameVersion.UM,0x6cc00,807),
        _=>throw new InvalidDataException("Unsupported edition")
    };
    var size=input.ReadInt32();
    if(size!=0 && size!=len)throw new InvalidDataException("Tamanho do save");
    var bytes=input.ReadBytes(size);
    if(bytes.Length!=size)throw new EndOfStreamException();
    SaveFile? save=size==0?null:version switch {
        GameVersion.X or GameVersion.Y=>new SAV6XY(bytes),
        GameVersion.OR or GameVersion.AS=>new SAV6AO(bytes),
        GameVersion.SN or GameVersion.MN=>new SAV7SM(bytes),
        _=>new SAV7USUM(bytes)
    };
    if(save!=null && (!save.ChecksumsValid || save.Version!=version))
        throw new InvalidDataException("Incomplete game data or wrong edition");
    // Keep the capture flags from the read-only SD save. Read the current roster
    // before writing the catalog, so neither end of the pipe can block the other.
    int liveBoxes=max==721?31:32;
    var activeTeam=new List<PKM>();
    byte[] pc=[];
    if(live){
        int count=input.ReadInt32();
        if(count is <1 or >6)throw new InvalidDataException();
        for(int i=0;i<6;i++){
            var party=input.ReadBytes(260);
            if(party.Length!=260)throw new EndOfStreamException();
            if(i<count)activeTeam.Add(max==721?new PK6(party):new PK7(party));
        }
        pc=input.ReadBytes(liveBoxes*30*232);
        if(pc.Length!=liveBoxes*30*232)throw new EndOfStreamException();
    }
    var en=GameInfo.GetStrings("en");
    output.Write(0x32525443);
    output.Write((ushort)max);
    for(ushort i=1;i<=max;i++){
        output.Write(en.Species[i]);
        output.Write(save!=null && save.GetSeen(i));
        output.Write(save!=null && save.GetCaught(i));
        PersonalInfo pi=version switch{
            GameVersion.X or GameVersion.Y=>PersonalTable.XY[i],
            GameVersion.OR or GameVersion.AS=>PersonalTable.AO[i],
            GameVersion.SN or GameVersion.MN=>PersonalTable.SM[i],
            _=>PersonalTable.USUM[i]
        };
        output.Write((byte)pi.Type1);output.Write((byte)pi.Type2);
        output.Write((ushort)pi.Height);output.Write((ushort)pi.Weight);
        output.Write((byte)pi.HP);output.Write((byte)pi.ATK);output.Write((byte)pi.DEF);
        output.Write((byte)pi.SPA);output.Write((byte)pi.SPD);output.Write((byte)pi.SPE);
        Learnset learn=version switch{
            GameVersion.X or GameVersion.Y=>LearnSource6XY.Instance.GetLearnset(i,0),
            GameVersion.OR or GameVersion.AS=>LearnSource6AO.Instance.GetLearnset(i,0),
            GameVersion.SN or GameVersion.MN=>LearnSource7SM.Instance.GetLearnset(i,0),
            _=>LearnSource7USUM.Instance.GetLearnset(i,0)
        };
        var moves=learn.GetAllMoves();var levels=learn.GetAllLevels();
        output.Write(checked((byte)moves.Length));
        for(int j=0;j<moves.Length;j++){output.Write(levels[j]);output.Write(en.Move[moves[j]]);}
    }
    IEnumerable<PKM> partyData=live?activeTeam:save?.PartyData??Array.Empty<PKM>();
    output.Write((byte)(live?activeTeam.Count:save?.PartyCount??0));
    {
        foreach(var p in partyData){
            if(p.Species==0 || p.Species>max || !p.Valid)throw new InvalidDataException("Equipe incompleta");
            output.Write(p.Species);output.Write(p.CurrentLevel);
            output.Write((ushort)p.Stat_HPCurrent);output.Write((ushort)p.Stat_HPMax);
            output.Write(p.IsShiny);output.Write(p.IsEgg);
            output.Write(en.Natures[(int)p.Nature]);
            output.Write(en.Ability[p.Ability]);output.Write(en.Item[p.HeldItem]);
            output.Write(p.CurrentFriendship);
            foreach(var move in new ushort[]{p.Move1,p.Move2,p.Move3,p.Move4})
                output.Write(move==0?"":en.Move[move]);
        }
    }
    int pages=live?liveBoxes:save?.BoxCount??0;
    output.Write((byte)pages);
    for(int i=0;i<pages*30;i++){
        PKM p=live?(max==721?new PK6(pc.AsSpan(232*i,232).ToArray()):new PK7(pc.AsSpan(232*i,232).ToArray())):save!.GetBoxSlotAtIndex(i);
        if(p.Species>max||(p.Species!=0&&!p.Valid))throw new InvalidDataException("PC incompleto");
        output.Write(p.Species);
    }
    output.Flush();
}

// PK6/PK7. The first 220 bytes are the shared transfer fields. Always carry the
// original native record too, so unshared fields survive a box or party edit.
static void CtrAdapter(BinaryReader input,BinaryWriter output,string game,GameStrings names)
{
    bool xy=game is "X" or "Y", or=game is "OMEGA" or "ALPHA", sm=game is "SUN" or "MOON";
    bool six=xy||or;
    int max=six?721:sm?802:807;
    output.Write(six?0x36445043:0x37445043);
    for(ushort i=1;i<=max;i++){
        PersonalInfo a=xy?PersonalTable.XY[i]:or?PersonalTable.AO[i]:sm?PersonalTable.SM[i]:PersonalTable.USUM[i];
        output.Write(a.Gender);output.Write(a.EXPGrowth);
        foreach(int v in new int[]{a.Type1,a.Type2,a.HP,a.ATK,a.DEF,a.SPE,a.SPA,a.SPD,
                a.GetAbilityAtIndex(0),a.GetAbilityAtIndex(1),a.GetAbilityAtIndex(2)})output.Write((byte)v);
        var learn=xy?LearnSource6XY.Instance.GetLearnset(i,0):or?LearnSource6AO.Instance.GetLearnset(i,0):
                sm?LearnSource7SM.Instance.GetLearnset(i,0):LearnSource7USUM.Instance.GetLearnset(i,0);
        var moves=learn.GetAllMoves();var levels=learn.GetAllLevels();
        output.Write(checked((byte)moves.Length));
        for(int j=0;j<moves.Length;j++){output.Write(moves[j]);output.Write(levels[j]);}
    }
    for(byte g=0;g<6;g++)for(byte i=1;i<=100;i++)output.Write(Experience.GetEXP(i,g));
    for(ushort i=1;i<=(xy?617:or?621:sm?719:728);i++)output.Write(MoveInfo.GetPP(six?EntityContext.Gen6:EntityContext.Gen7,i));
    for(int i=1;i<=233;i++)output.Write(names.Ability[i]);
    for(int i=1;i<=959;i++)output.Write(names.Item[i]);
    output.Flush();
    static void CopyPK(PKM src,PKM dst){
        dst.PID=src.PID;dst.ID32=src.ID32;dst.Species=src.Species;dst.EXP=src.EXP;
        dst.Nature=src.Nature;dst.Gender=src.Gender;dst.Ball=src.Ball;
        dst.Ability=src.Ability;dst.HeldItem=src.HeldItem;dst.CurrentFriendship=src.CurrentFriendship;
        dst.IV_HP=src.IV_HP;dst.IV_ATK=src.IV_ATK;dst.IV_DEF=src.IV_DEF;dst.IV_SPE=src.IV_SPE;
        dst.IV_SPA=src.IV_SPA;dst.IV_SPD=src.IV_SPD;
        dst.EV_HP=src.EV_HP;dst.EV_ATK=src.EV_ATK;dst.EV_DEF=src.EV_DEF;dst.EV_SPE=src.EV_SPE;
        dst.EV_SPA=src.EV_SPA;dst.EV_SPD=src.EV_SPD;
        dst.Move1=src.Move1;dst.Move2=src.Move2;dst.Move3=src.Move3;dst.Move4=src.Move4;
        dst.Move1_PP=src.Move1_PP;dst.Move2_PP=src.Move2_PP;dst.Move3_PP=src.Move3_PP;dst.Move4_PP=src.Move4_PP;
        dst.Move1_PPUps=src.Move1_PPUps;dst.Move2_PPUps=src.Move2_PPUps;
        dst.Move3_PPUps=src.Move3_PPUps;dst.Move4_PPUps=src.Move4_PPUps;
    }
    while(true){
        int op=input.BaseStream.ReadByte();
        if(op<0)return;
        if(op>3)throw new InvalidDataException();
        bool party=(op&1)==1;
        int size=party?260:232, amount=op<2?size:480;
        var data=input.ReadBytes(amount);
        if(data.Length!=amount)return;
        try{
            var shared=new PK5();
            var buf=new byte[480];
            if(op<2){
                PKM src=six?new PK6(data):new PK7(data);
                if(!src.Valid||src.Species>max||src.IsEgg||BitConverter.ToUInt16(src.Data[4..])!=0)throw new InvalidDataException();
                src.WriteDecryptedDataParty(buf.AsSpan(220));
                CopyPK(src,shared);
                shared.Stat_HPCurrent=src.Stat_HPCurrent;shared.Stat_HPMax=src.Stat_HPMax;
                shared.Stat_Level=src.Stat_Level;
                shared.IsNicknamed=src.IsNicknamed;
                shared.Status_Condition=src.Status_Condition;
                shared.WriteDecryptedDataParty(buf);
                // Retain native PID/OT/EC; store UTF-16 without passing through a Gen 5 charset.
                if(src.IsNicknamed)Encoding.Unicode.GetBytes(src.Nickname,buf.AsSpan(72,24));
                buf[22]=0;
                buf[67]=src.Form;buf[68]=(byte)(src.IsShiny?1:0);
                BitConverter.TryWriteBytes(buf.AsSpan(152),src.EncryptionConstant);
            }else{
                PKM dst=six?new PK6():new PK7();
                data.AsSpan(220).CopyTo(dst.Data);
                bool fresh=dst.Species==0;
                data.AsSpan(0,220).CopyTo(shared.Data);
                ushort old=dst.Species;
                if(shared.IsEgg||shared.Species>max||BitConverter.ToUInt16(dst.Data[4..])!=0)throw new InvalidDataException();
                if(shared.Species!=0){
                    if(fresh){
                        dst.EncryptionConstant=BitConverter.ToUInt32(data,152);
                        dst.OriginalTrainerName=Encoding.Unicode.GetString(data,96,16).Split('\0','\uffff')[0];
                        dst.OriginalTrainerGender=(byte)(data[132]>>7);
                        dst.MetLevel=(byte)(data[132]&127);
                        dst.Language=data[23];dst.Version=(GameVersion)data[95];
                        dst.MetDate=DateOnly.FromDateTime(DateTime.Today);
                        dst.MetLocation=30002;
                    }
                    if(!fresh&&dst.Form!=0&&old!=shared.Species)throw new InvalidDataException();
                    int oldAbility=dst.Ability;
                    CopyPK(shared,dst);
                    if(oldAbility!=dst.Ability||old!=dst.Species){
                        int idx=dst.PersonalInfo.GetIndexOfAbility(dst.Ability);
                        if(idx<0)throw new InvalidDataException();
                        dst.AbilityNumber=1<<idx;
                    }
                    if(shared.IsNicknamed){
                        string nick=Encoding.Unicode.GetString(data,72,24).Split('\0','\uffff')[0];
                        if(nick!=dst.Nickname)dst.Nickname=nick;
                    }else if(old!=dst.Species||dst.IsNicknamed)
                        dst.Nickname=SpeciesName.GetSpeciesNameGeneration(dst.Species,dst.Language,(byte)(six?6:7));
                    dst.IsNicknamed=shared.IsNicknamed;
                    if(party){
                        dst.ResetPartyStats();dst.Stat_HPCurrent=Math.Min(shared.Stat_HPCurrent,dst.Stat_HPMax);
                        dst.Status_Condition=shared.Status_Condition;
                    }
                    if(dst.IsShiny!=(data[68]==1))throw new InvalidDataException();
                    if(party)dst.WriteEncryptedDataParty(buf);else dst.WriteEncryptedDataStored(buf);
                    var check=buf.AsSpan(0,size).ToArray();
                    PKM test=six?new PK6(check):new PK7(check);
                    if(!test.Valid||test.EncryptionConstant!=dst.EncryptionConstant||test.PID!=dst.PID||
                            test.Species!=dst.Species||test.ID32!=dst.ID32)throw new InvalidDataException();
                }
            }
            output.Write((byte)1);output.Write(buf,0,op<2?480:size);
        }catch(Exception e) when(e is InvalidDataException or ArgumentException or IndexOutOfRangeException){
            output.Write((byte)0);
        }
        output.Flush();
    }
}
