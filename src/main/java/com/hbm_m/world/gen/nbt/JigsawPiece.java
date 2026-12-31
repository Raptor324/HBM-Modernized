package com.hbm_m.world.gen.nbt;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.world.level.block.Block;

/** 1:1 {@code com.hbm.world.gen.nbt.JigsawPiece}: ein baubares NBT-Teil samt Bau-Modifikatoren. */
public class JigsawPiece {

    // Translates a name into a piece (serialization)
    protected static final Map<String, JigsawPiece> jigsawMap = new HashMap<>();

    public final String name;
    public final NBTStructure structure;

    /** Replaces matching blocks with the result of a BlockSelector. */
    public Map<Block, BlockSelector> blockTable;

    /** Shifts each individual column onto the terrain (trenches, natural formations). */
    public boolean conformToTerrain = false;

    /** Aligns this piece as a whole to the terrain height without shifting individual columns (like village houses). */
    public boolean alignToTerrain = false;

    /** Height offset; -1 sinks the floor flush into the terrain. */
    public int heightOffset = 0;

    /** Fills air beneath the piece using the given selector. */
    public BlockSelector platform;

    /** Greater than 0: limits how often this piece may appear in a structure. */
    public int instanceLimit = 0;

    /** Set: generation continues beyond the limits until this piece exists at least once. */
    public boolean required = false;

    public JigsawPiece(String name, NBTStructure structure) {
        this(name, structure, 0);
    }

    public JigsawPiece(String name, NBTStructure structure, int heightOffset) {
        if (name == null) throw new IllegalStateException("A severe error has occurred in NBTStructure! A jigsaw piece has been registered without a valid name!");
        if (jigsawMap.containsKey(name)) throw new IllegalStateException("A severe error has occurred in NBTStructure! A jigsaw piece has been registered with the same name as another: " + name);

        this.name = name;
        this.structure = structure;
        jigsawMap.put(name, this);

        this.heightOffset = heightOffset;
    }

    public static JigsawPiece get(String name) {
        return jigsawMap.get(name);
    }
}
