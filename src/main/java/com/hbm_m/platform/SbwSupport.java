package com.hbm_m.platform;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/** Shared by the early mixin plugin and registration. Never load SBW or Minecraft classes here. */
public enum SbwSupport {
    ABSENT, INCOMPATIBLE, ENABLED;

    private static final String ROOT = "com/atsuishio/superbwarfare/";
    private static final SbwSupport CURRENT = detect();

    public static SbwSupport current() {
        return CURRENT;
    }

    private static SbwSupport detect() {
        //? if forge {
        var loading = net.minecraftforge.fml.loading.FMLLoader.getLoadingModList();
        //?} else {
        /*var loading = net.neoforged.fml.loading.FMLLoader.getLoadingModList();
        *///?}
        var info = loading == null ? null : loading.getModFileById("superbwarfare");
        if (info == null) return ABSENT;
        //? if >=26.1 {
        /*return INCOMPATIBLE;
        *///?} else {
        var file = info.getFile();
        try {
            // 0.8.9-final lacks both the JSON enum entry and the per-entity collision pass.
            var parts = read(file.findResource(ROOT + "tools/OBB$Part.class"));
            if (parts.fields.stream().noneMatch(f -> f.name.equals("COLLISION")
                    && (f.access & Opcodes.ACC_ENUM) != 0)) return INCOMPATIBLE;
            var motion = read(file.findResource(ROOT + "entity/vehicle/utils/VehicleMotionUtils.class"));
            if (!hasHandler(motion, "handleEntityObbCollision",
                    "(L" + ROOT + "entity/vehicle/base/VehicleEntity;Lnet/minecraft/world/entity/Entity;)V")) {
                return INCOMPATIBLE;
            }
            var crew = read(file.findResource(ROOT + "event/LivingEventHandler.class"));
            //? if forge {
            String attack = "(Lnet/minecraftforge/event/entity/living/LivingAttackEvent;)V";
            String hurt = "(Lnet/minecraftforge/event/entity/living/LivingHurtEvent;)V";
            //?} else {
            /*String attack = "(Lnet/neoforged/neoforge/event/entity/living/LivingIncomingDamageEvent;)V";
            String hurt = attack;
            *///?}
            return hasHandler(crew, "onEntityAttacked", attack) && hasHandler(crew, "handleVehicleHurt", hurt)
                    ? ENABLED : INCOMPATIBLE;
        } catch (IOException | IllegalArgumentException e) {
            System.getLogger(SbwSupport.class.getName()).log(System.Logger.Level.WARNING,
                    "Cannot inspect Superb Warfare vehicle API", e);
            return INCOMPATIBLE;
        }
        //?}
    }

    private static boolean hasHandler(ClassNode owner, String name, String descriptor) {
        return owner.methods.stream().anyMatch(m -> m.name.equals(name) && m.desc.equals(descriptor)
                && (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) == 0);
    }

    private static ClassNode read(Path path) throws IOException {
        var node = new ClassNode();
        try (var stream = Files.newInputStream(path)) {
            new ClassReader(stream).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return node;
    }
}
