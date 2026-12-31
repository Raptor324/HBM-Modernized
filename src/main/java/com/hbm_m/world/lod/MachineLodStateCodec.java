package com.hbm_m.world.lod;

import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Compact, version-independent serializer/parser for {@link BlockState} strings used in
 * 256x256 LOD region palettes (e.g. {@code "hbm_m:machine_chemplant[facing=north,frame=false]"}).
 *
 * <p>Preserves all blockstate properties ({@code facing}, {@code frame}, {@code lit}, etc.)
 * while staying backward-compatible with bare block IDs ({@code "hbm_m:machine_tower_large"}).</p>
 */
public final class MachineLodStateCodec {

    private MachineLodStateCodec() {}

    public static String encode(BlockState state) {
        if (state == null) return "";
        Block block = state.getBlock();
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(block);
        if (key == null) return "";
        String base = key.toString();
        var properties = state.getProperties();
        if (properties.isEmpty()) {
            return base;
        }
        // Sort by property name for canonical palette deduplication (compatible across 1.20.1, 1.21.1, and 26.3)
        TreeMap<String, String> sorted = new TreeMap<>();
        for (Property<?> prop : properties) {
            sorted.put(prop.getName(), propertyValueName(prop, state.getValue(prop)));
        }
        StringBuilder sb = new StringBuilder(base.length() + sorted.size() * 16);
        sb.append(base).append('[');
        boolean first = true;
        for (Map.Entry<String, String> e : sorted.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        sb.append(']');
        return sb.toString();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String propertyValueName(Property property, Comparable value) {
        return property.getName(value);
    }

    @Nullable
    public static BlockState decode(String spec) {
        if (spec == null || spec.isEmpty()) return null;
        int bracket = spec.indexOf('[');
        String blockPart = bracket >= 0 ? spec.substring(0, bracket) : spec;
        ResourceLocation rl = ResourceLocation.tryParse(blockPart);
        if (rl == null) return null;

        Block block;
        //? if < 1.21.1 {
        block = BuiltInRegistries.BLOCK.get(rl);
        //?} else {
        /*block = BuiltInRegistries.BLOCK.getOptional(rl).orElse(Blocks.AIR);
        *///?}
        if (block == null || block == Blocks.AIR) return null;

        BlockState state = block.defaultBlockState();
        if (bracket < 0) return state;

        int end = spec.lastIndexOf(']');
        if (end <= bracket + 1) return state;

        StateDefinition<Block, BlockState> def = block.getStateDefinition();
        String props = spec.substring(bracket + 1, end);
        int start = 0;
        while (start < props.length()) {
            int comma = props.indexOf(',', start);
            String pair = comma >= 0 ? props.substring(start, comma) : props.substring(start);
            start = comma >= 0 ? comma + 1 : props.length();
            int eq = pair.indexOf('=');
            if (eq <= 0 || eq >= pair.length() - 1) continue;
            String pName = pair.substring(0, eq).trim();
            String pVal = pair.substring(eq + 1).trim();
            Property<?> prop = def.getProperty(pName);
            if (prop != null) {
                state = applyProperty(state, prop, pVal);
            }
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState applyProperty(BlockState state, Property<T> prop, String valStr) {
        Optional<T> parsed = prop.getValue(valStr);
        return parsed.map(t -> state.setValue(prop, t)).orElse(state);
    }
}
