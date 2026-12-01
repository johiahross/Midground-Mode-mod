package com.midground.midgroundmode.registry;

import com.midground.midgroundmode.MidgroundMode;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, MidgroundMode.MODID);

    public static final DeferredHolder<SoundEvent, SoundEvent> SCANNER_OPEN = register("matter_scanner_open");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCANNER_SCAN = register("matter_scanner_scan");
    public static final DeferredHolder<SoundEvent, SoundEvent> WAYFINDER_ACTIVATE = register("wayfinder_activate");

    private ModSounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> register(String path) {
        return SOUNDS.register(path, () ->
                SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(MidgroundMode.MODID, path)));
    }
}
