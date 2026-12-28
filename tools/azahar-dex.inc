// SPDX-License-Identifier: GPL-2.0-or-later
// Include at the end of Azahar's citra_libretro.cpp. This entry point is called
// synchronously between frames. It never exposes an address or touches a save file.
#ifdef ENABLE_VULKAN
// libretro's context_reset is void, and failed loads otherwise present empty frames forever.
// Keep C++ exceptions on this side of the JNA boundary.
extern "C" __declspec(dllexport) int dex_vk_start() {
    if (!emu_instance || Settings::values.graphics_api.GetValue()!=Settings::GraphicsAPI::Vulkan)
        return 0;
    try {
        context_reset();
        return emu_instance->game_loaded ? 1 : 0;
    } catch (...) {
        return 0;
    }
}
#endif
namespace {
struct DexLayout {
    u32 game, trainer, party, boxes;
    u8 version;
    u32 party_owner, object_tag;
};
constexpr DexLayout dex_layouts[] = {
    {0x055d00, 0x08c79c3c, 0x08c79db8, 0x08c861c8, 24, 0x08c67080, 0x0059bed8},
    {0x055e00, 0x08c79c3c, 0x08c79db8, 0x08c861c8, 25, 0x08c67080, 0x0059bed8},
    {0x11c400, 0x08c81340, 0x08c814bc, 0x08c9e134, 27, 0x08c6e774, 0x005de89c},
    {0x11c500, 0x08c81340, 0x08c814bc, 0x08c9e134, 26, 0x08c6e774, 0x005de89c},
    {0x164800, 0x330d67d0, 0x330d689c, 0x330d9838, 30, 0x34183c70, 0x0061a5e4},
    {0x175e00, 0x330d67d0, 0x330d689c, 0x330d9838, 31, 0x34183c70, 0x0061a5e4},
    {0x1b5000, 0x33012818, 0x330128e4, 0x33015ab0, 32, 0x33f6d6f4, 0x00649374},
    {0x1b5100, 0x33012818, 0x330128e4, 0x33015ab0, 33, 0x33f6d6f4, 0x00649374},
};
}
extern "C" __declspec(dllexport) int dex_party(u64 title, u8* out, const u8* expected,
                                              const u8* proposed, u32 length) {
    auto& system = Core::System::GetInstance();
    if (!system.IsPoweredOn() || !out || (title >> 32) != 0x00040000) return 0;
    auto process = system.Kernel().GetCurrentProcess();
    if (!process || !process->codeset || process->codeset->program_id != title) return 0;
    const auto& vm = process->vm_manager;
    auto valid = [&](u32 address, u32 size) {
        const auto region = vm.FindVMA(address);
        if (region == vm.vma_map.end()) return false;
        const auto& v = region->second;
        return v.type == Kernel::VMAType::BackingMemory && v.backing_memory &&
            v.permissions == Kernel::VMAPermission::ReadWrite && address >= v.base &&
            static_cast<u64>(address) + size <= static_cast<u64>(v.base) + v.size;
    };
    for (const auto& d : dex_layouts) {
        if (d.game != static_cast<u32>(title)) continue;
        constexpr u32 head = 96, count = head + 6 * 260, box = count + 1;
        const u32 bytes = (d.version < 30 ? 31 : 32) * 30 * 232;
        auto& mem = system.Memory();
        // The contiguous team in the save block is a serialization buffer. Only use it
        // as read-only evidence when upgrading a 0.0.23 checkpoint.
        if (length == box - head && !proposed && !expected && valid(d.party, length)) {
            mem.ReadBlock(*process, d.party, out, length);
            return 1;
        }
        if (length != box + bytes || !valid(d.trainer, head) || !valid(d.boxes, bytes) ||
            !valid(d.party_owner, 4)) return 0;
        // The field team contains six PokeParam references. Resolve each reference
        // afresh, including after an in-game reorder. Never rewrite pointers or padding.
        auto word = [&](u32 at) {
            u32 value{};
            mem.ReadBlock(*process, at, &value, sizeof(value));
            return value;
        };
        const u32 party = word(d.party_owner);
        if (!valid(party, 28) || (party & 3)) return 0;
        u32 base[6]{}, tail[6]{};
        for (u32 i = 0; i < 6; ++i) {
            const u32 obj = word(party + i * 4);
            if (!valid(obj, 16) || word(obj) != d.object_tag) return 0;
            base[i] = word(obj + 4);
            tail[i] = word(obj + 8);
            const u32 wrap = word(obj + 12);
            if (!valid(base[i], 232) || !valid(tail[i], 28) || !valid(wrap, 16) ||
                word(wrap) != d.object_tag + 40 || word(wrap + 4) != tail[i] ||
                word(wrap + 8) != base[i] || word(wrap + 12) != 1) return 0;
            for (u32 j=0; j<i; ++j)
                if (base[i] == base[j] || tail[i] == tail[j]) return 0;
        }
        auto snapshot = [&]() {
            mem.ReadBlock(*process, d.trainer, out, head);
            for (u32 i = 0; i < 6; ++i) {
                mem.ReadBlock(*process, base[i], out + head + 260*i, 232);
                mem.ReadBlock(*process, tail[i], out + head + 260*i + 232, 28);
            }
            mem.ReadBlock(*process, party + 24, out + count, 1);
            mem.ReadBlock(*process, d.boxes, out + box, bytes);
        };
        snapshot();
        const u32 name = d.version < 30 ? 72 : 56;
        if (out[4] != d.version || out[5] > 1 || out[count] < 1 || out[count] > 6 ||
            !(out[name] || out[name+1])) return 0;
        if (!proposed && !expected) return 1;
        if (!expected || !proposed || proposed[count] < 1 || proposed[count] > 6 ||
            std::memcmp(expected, out, length) || std::memcmp(out, proposed, head)) return 0;
        // Preserve all padding and unused bytes outside records, including battle flags.
        auto apply = [&](u32 address, u32 start, u32 end, u32 stride) {
            for (u32 i = start; i < end; i += stride)
                if (std::memcmp(out+i, proposed+i, stride))
                    mem.WriteBlock(*process, address + i - start, proposed+i, stride);
        };
        apply(d.boxes, box, length, 232);
        auto write_party = [&](const u8* data) {
            for (u32 i=0; i<6; ++i) {
                const u32 at = head + 260*i;
                if (!std::memcmp(out+at, data+at, 260)) continue;
                mem.WriteBlock(*process, base[i], data+at, 232);
                mem.WriteBlock(*process, tail[i], data+at+232, 28);
            }
            if (out[count] != data[count])
                mem.WriteBlock(*process, party + 24, data + count, 1);
        };
        write_party(proposed);
        snapshot();
        if (!std::memcmp(out, proposed, length)) return 1;
        // No emulated CPU can run here, so a failed verification can be rolled back.
        mem.WriteBlock(*process, d.boxes, expected + box, bytes);
        write_party(expected);
        return -1;
    }
    return 0;
}

// Only the three non-story pockets below are exposed. The offsets refer to
// emulated save blocks, relative to the version-pinned trainer record above.
// No address, arbitrary payload, key item, TM or save file is accepted by the API.
#include <array>
#include "core/core_timing.h"
namespace {
struct DexPouch { u32 offset, slots; };
struct DexBagLayout {
    u32 distance, scene_distance;
    DexPouch pouch[3];
};
constexpr DexBagLayout dex_bag_layouts[] = {
    {0x126d8, 0x11ac4, {{0,289}, {0x968,51}, {0xa68,67}}},
    {0x126d0, 0x11ab4, {{0,305}, {0x970,54}, {0xa70,67}}},
    {0x00e9c, 0x0009c, {{0,430}, {0xb48,64}, {0xc48,72}}},
    {0x00ee4, 0x0009c, {{0,427}, {0xb74,60}, {0xc64,67}}},
};
// IDs common to the tested retail editions, limited by the original pocket
// catalogs. Balls unavailable in a particular generation stay unavailable there.
int DexPocket(u8 version, int id) {
    const bool six = version < 30;
    if ((id >= 1 && id <= 15 && id != 5) ||
        (!six && ((id >= 492 && id <= 498) || id == 851))) return 0;
    if ((id >= 17 && id <= 54) || id == 134 || id == 504 ||
        (id >= 565 && id <= (six ? 571 : 570)) || id == 591 || id == 645 ||
        id == 708 || id == 709 || (!six && id == 852) ||
        ((version == 26 || version == 27) && id >= 65 && id <= 67)) return 1;
    if ((id >= 149 && id <= 212 &&
         (six || (id != 164 && id != 166 && id != 167 && (id < 175 || id >= 184)))) ||
        (id >= 686 && id <= 688)) return 2;
    return -1;
}
struct DexInventory {
    u64 micros;
    u8 trainer[8], scene[24], lead[8], count, reserved[15];
    u32 slots[1008];
    s16 counts[1024];
};
static_assert(sizeof(DexInventory)==6144 && offsetof(DexInventory, slots)==64 &&
              offsetof(DexInventory, counts)==4096);
}
extern "C" __declspec(dllexport) int dex_bag(u64 title, DexInventory* out, u32 length,
    const DexInventory* expected, int id, int old_count, int delta) {
    auto& system = Core::System::GetInstance();
    if (!system.IsPoweredOn() || !out || length != sizeof(DexInventory) ||
        (title >> 32) != 0x00040000) return 0;
    auto process = system.Kernel().GetCurrentProcess();
    if (!process || !process->codeset || process->codeset->program_id != title) return 0;
    const auto& vm = process->vm_manager;
    auto valid = [&](u32 address, u32 size) {
        const auto region = vm.FindVMA(address);
        if (region == vm.vma_map.end()) return false;
        const auto& v = region->second;
        return v.type == Kernel::VMAType::BackingMemory && v.backing_memory &&
            v.permissions == Kernel::VMAPermission::ReadWrite && address >= v.base &&
            static_cast<u64>(address) + size <= static_cast<u64>(v.base) + v.size;
    };
    for (const auto& d : dex_layouts) {
        if (d.game != static_cast<u32>(title)) continue;
        const auto& layout = dex_bag_layouts[d.version < 26 ? 0 : d.version < 30 ? 1 :
                                             d.version < 32 ? 2 : 3];
        const bool six = d.version < 30;
        const u32 bag = d.trainer - layout.distance;
        const u32 scene = d.trainer - layout.scene_distance;
        const u32 shift = six ? 16 : 10, mask = (1u << shift)-1;
        if (!valid(d.trainer,96) || !valid(d.party_owner,4) || !valid(scene,24)) return 0;
        auto& mem = system.Memory();
        u32 field_party{}, leader{}, leader_data{};
        mem.ReadBlock(*process,d.party_owner,&field_party,4);
        if (!valid(field_party,28)) return 0;
        mem.ReadBlock(*process,field_party,&leader,4);
        if (!valid(leader,8)) return 0;
        u32 tag{};
        mem.ReadBlock(*process,leader,&tag,4);
        if (tag != d.object_tag) return 0;
        mem.ReadBlock(*process,leader+4,&leader_data,4);
        if (!valid(leader_data,8)) return 0;
        *out = {};
        u8 trainer[96];
        mem.ReadBlock(*process,d.trainer,trainer,sizeof(trainer));
        std::memcpy(out->trainer,trainer,8);
        mem.ReadBlock(*process,scene,out->scene,sizeof(out->scene));
        mem.ReadBlock(*process,leader_data,out->lead,sizeof(out->lead));
        mem.ReadBlock(*process,field_party+24,&out->count,1);
        const u32 name = six ? 72 : 56;
        const u8 language = trainer[six ? 45 : 53];
        const u32 mid = six ? 2 : 0;
        const u32 map = out->scene[mid] | (u32(out->scene[mid+1]) << 8);
        // Alola's first island uses map 0. An uninitialized location has no
        // area or coordinates. Both must be present and stable before accepting it.
        const bool first_area = !six && !map && (out->scene[2] || out->scene[3]) &&
            std::any_of(out->scene + 8, out->scene + 20, [](u8 b){ return b != 0; });
        if (trainer[4] != d.version || trainer[5] > 1 || !(trainer[name] || trainer[name+1]) ||
            language < 1 || language > 10 || out->count < 1 || out->count > 6 ||
            (!map && !first_area) || map > 4095 || (!out->lead[0] && !out->lead[1] && !out->lead[2] && !out->lead[3]))
            return 0;
        out->micros = static_cast<u64>(system.CoreTiming().GetGlobalTimeUs().count());
        for (int key=0; key<1024; ++key)
            out->counts[key] = DexPocket(d.version,key) >= 0 ? 0 : -1;
        for (int p=0; p<3; ++p) {
            const auto& pocket = layout.pouch[p];
            if (!valid(bag+pocket.offset,pocket.slots*4)) return 0;
            u32* slots = out->slots + pocket.offset/4;
            mem.ReadBlock(*process,bag+pocket.offset,slots,pocket.slots*4);
            for (u32 i=0; i<pocket.slots; ++i) {
                const u32 entry = slots[i];
                const u32 key = entry & mask, amount = (entry >> shift) & mask;
                if (key >= 1024 || amount > 999 || (key == 0 && amount != 0)) return 0;
                if (!key || !amount) continue;
                if (DexPocket(d.version,key) != p || out->counts[key] != 0)
                    out->counts[key] = -1; // Legacy duplicate or wrong pocket. Do not merge it.
                else out->counts[key] = static_cast<s16>(amount);
            }
        }
        if (!expected) return id == 0 ? 1 : 0;
        if (id < 1 || id >= 1024 || old_count < 0 || old_count > 999 ||
            out->counts[id] != old_count || delta == 0 || delta < -64 || delta > 64 || delta < -old_count ||
            delta > 999-old_count || expected->micros > out->micros ||
            out->micros-expected->micros > 5000000 ||
            std::memcmp(reinterpret_cast<const u8*>(out)+8, reinterpret_cast<const u8*>(expected)+8, length-8)) return 0;
        const int p = DexPocket(d.version,id);
        if (p < 0) return 0;
        const auto& pocket = layout.pouch[p];
        const u32 size = pocket.slots*4;
        const u32* prior = expected->slots + pocket.offset/4;
        u32* slots = out->slots + pocket.offset/4;
        u32 slot = pocket.slots, empty = pocket.slots;
        for (u32 i=0; i<pocket.slots; ++i) {
            const u32 value = slots[i];
            if ((value & mask) == static_cast<u32>(id)) {
                if (((value >> shift) & mask) == static_cast<u32>(old_count)) {slot=i;break;}
            }
            if (value == 0 && empty == pocket.slots) empty=i;
        }
        if (slot == pocket.slots && old_count == 0) slot=empty;
        if (slot == pocket.slots) return 0;
        const u32 next = static_cast<u32>(old_count + delta);
        if (!next) {
            if (!six && (slots[slot] & 0xbff00000u)) return 0; // Do not orphan a shortcut.
            for (u32 i=slot+1; i<pocket.slots; ++i) slots[i-1]=slots[i];
            slots[pocket.slots-1]=0;
        } else {
            const u32 flags = six ? 0 : slots[slot] & 0xfff00000u;
            slots[slot] = flags | (next << shift) | static_cast<u32>(id);
        }
        // Only one stack changes. Compact within this pocket on removal, and
        // restore the untouched snapshot if the emulated memory rejects the edit.
        const u32 base=bag+pocket.offset;
        const u32 bytes=next ? 4 : size-slot*4;
        mem.WriteBlock(*process,base+slot*4,slots+slot,bytes);
        std::array<u32,430> confirmed{};
        mem.ReadBlock(*process,base,confirmed.data(),size);
        if (std::memcmp(confirmed.data(),slots,size)) {
            mem.WriteBlock(*process,base,prior,size);
            mem.ReadBlock(*process,base,confirmed.data(),size);
            return std::memcmp(confirmed.data(),prior,size) ? -2 : -1;
        }
        out->counts[id]=static_cast<s16>(next);
        return 1;
    }
    return 0;
}
