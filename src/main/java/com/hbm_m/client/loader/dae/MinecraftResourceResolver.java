package com.hbm_m.client.loader.dae;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.IOException;
import java.io.InputStream;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
/** Opens resources from the client resource manager. */
@OnlyIn(Dist.CLIENT)
public final class MinecraftResourceResolver {

    private MinecraftResourceResolver() { }

    public static InputStream open(ResourceLocation resource) throws IOException {
        try {
            Resource res = Minecraft.getInstance().getResourceManager().getResourceOrThrow(resource);
            return res.open();
        } catch(IOException e) {
            ResourceLocation daePath = resource.withSuffix(".dae");
            if(!daePath.equals(resource)) {
                var dae = Minecraft.getInstance().getResourceManager().getResource(daePath);
                if(dae.isPresent()) return dae.get().open();
            }
            // 26.x: Bei FMLClientSetup ist der Ressourcen-Manager noch leer; dann direkt aus dem Mod-Jar lesen.
            InputStream fromJar = openFromClasspath(resource);
            if(fromJar == null && !daePath.equals(resource)) fromJar = openFromClasspath(daePath);
            if(fromJar != null) return fromJar;
            throw e;
        }
    }

    private static InputStream openFromClasspath(ResourceLocation resource) {
        return MinecraftResourceResolver.class.getResourceAsStream(
                "/assets/" + resource.getNamespace() + "/" + resource.getPath());
    }
}
