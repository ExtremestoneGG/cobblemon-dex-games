// SPDX-License-Identifier: GPL-3.0-or-later
using PKHeX.Core;

// The host sends only the profile metadata block and the Items and Balls pockets.
// Save layout and quantities are interpreted by PKHeX.Core. No file paths or host memory.
internal static class GbaInventory
{
    private const int Candy = 68;
    // No Safari Ball, key items or special pockets. Keep the protocol in lockstep with GbaBag.
    private static readonly int[] Transferable = [1,2,3,4,..Enumerable.Range(6,33),Candy];

    internal static void Run(BinaryReader input, BinaryWriter output, string game)
    {
        SAV3 save = game switch {
            "EMERALD" => new SAV3E(false),
            "RUBY" or "SAPPHIRE" => new SAV3RS(false),
            "FIRERED" or "LEAFGREEN" => new SAV3FRLG(false),
            _ => throw new InvalidDataException("Unknown GBA profile")
        };
        int items = save is SAV3FRLG ? 0x310 : 0x560;
        int balls = save is SAV3FRLG ? 0x430 : save is SAV3RS ? 0x600 : 0x650;
        int itemBytes = save.Inventory.GetPouch(InventoryType.Items).Items.Length*4;
        int ballBytes = save.Inventory.GetPouch(InventoryType.Balls).Items.Length*4;
        output.Write(0x33474142); // BAG3
        output.Write(itemBytes); output.Write(ballBytes);
        output.Write(Transferable.Length);
        foreach (var item in Transferable) output.Write((byte)item);
        output.Flush();

        while (true) {
            int id = input.BaseStream.ReadByte();
            if (id < 0) return;
            int expected = input.ReadInt32(), delta = input.ReadInt32();
            if (save is not SAV3RS) input.BaseStream.ReadExactly(save.Small);
            var itemData = save.Large.Slice(items,itemBytes);
            var ballData = save.Large.Slice(balls,ballBytes);
            input.BaseStream.ReadExactly(itemData);
            input.BaseStream.ReadExactly(ballData);
            try {
                var bag = save.Inventory;
                var counts = Count(bag);
                if (id != 0) {
                    if (!Transferable.Contains(id) || counts[id]!=expected || delta==0)
                        throw new InvalidDataException();
                    long target = (long)expected + delta;
                    var type = id >= 13 ? InventoryType.Items : InventoryType.Balls;
                    var pocket = bag.GetPouch(type);
                    int limit = bag.GetMaxCount(type,id);
                    if (target<0 || (delta>0 && target>limit)) throw new InvalidDataException();
                    // Do not manufacture extra stacks of a single item. Preserve existing ones.
                    if (delta>0) {
                        var slot = pocket.Items.FirstOrDefault(s=>s.Index==id) ??
                            pocket.Items.FirstOrDefault(s=>s.Index==0) ?? throw new InvalidDataException();
                        slot.Index=id;
                        slot.Count+=delta;
                    } else {
                        int needed=-delta;
                        for (int i=pocket.Items.Length-1;i>=0 && needed>0;i--) {
                            var slot=pocket.Items[i];
                            if (slot.Index!=id) continue;
                            int taken=Math.Min(needed,slot.Count);
                            needed-=taken;
                            slot.Count-=taken;
                            if (slot.Count!=0) continue;
                            Array.Copy(pocket.Items,i+1,pocket.Items,i,pocket.Items.Length-i-1);
                            slot.Index=0;
                            pocket.Items[^1]=slot;
                        }
                        if (needed!=0) throw new InvalidDataException();
                    }
                    counts[id]=(int)target;
                    bag.CopyTo(save);
                    if (!counts.AsSpan().SequenceEqual(Count(save.Inventory))) throw new InvalidDataException();
                }
                output.Write((byte)1);
                foreach (var index in Transferable) output.Write(checked((ushort)counts[index]));
                if (id!=0) output.Write(id>=13?itemData:ballData);
            } catch (Exception e) when (e is InvalidDataException or ArgumentException or IndexOutOfRangeException) {
                output.Write((byte)0);
            }
            output.Flush();
        }
    }

    private static int[] Count(PlayerBag bag)
    {
        var counts = new int[1024];
        foreach (var pocket in bag.Pouches) {
            if (pocket.Type is not (InventoryType.Balls or InventoryType.Items)) continue;
            var legal = pocket.GetAllItems();
            foreach (var slot in pocket.Items) {
                if (slot.Index==0 && slot.Count==0) continue;
                if (slot.Index<=0 || slot.Index>=counts.Length || !legal.Contains((ushort)slot.Index)
                    || slot.Count<1 || slot.Count>pocket.MaxCount)
                    throw new InvalidDataException("Invalid item slot");
                counts[slot.Index]+=slot.Count;
            }
        }
        return counts;
    }
}
