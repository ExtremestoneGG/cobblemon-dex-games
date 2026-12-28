package io.github.extremestonegg.cobbleverse;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/** Kenney Interface Sounds. Navigation ticks are intentionally quiet and rate limited. */
final class PortableSound {
    private static long last;
    static void play(String name){
        boolean tick=name.equals("tick");
        long now=System.nanoTime();
        if(tick && now-last<100_000_000L)return;
        last=now;
        var sound=SoundEvent.of(Identifier.of("cobblegames","portable."+name));
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(sound,1f,tick?.11f:.34f));
    }
}
