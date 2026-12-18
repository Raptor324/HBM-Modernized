package com.hbm_m.client.render.shader;

import com.hbm_m.platform.RenderHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;

import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.BitSet;
import net.minecraft.world.level.chunk.LevelChunkSection;
import com.hbm_m.explosion.SectionGenerationAccess;

/** Read-only snapshot for the lamp shader. No changes to chunk meshes or lightmaps. */
final class HeadlampMaterials {
    private static final Direction[] SIDES = Direction.values();
    private BlockState[] solids;
    private FloatBuffer data;
    private int size;
    private final LevelChunkSection[] sections = new LevelChunkSection[27];
    private final long[] generations = new long[27];
    private final BitSet dirty = new BitSet();
    private final BitSet rows = new BitSet();
    private int[] freeFaces;
    private int freeCount;
    private int nextFace;
    private int x0, y0, z0;
    private final RandomSource random = RandomSource.create();
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private int texture;
    private long tick = Long.MIN_VALUE;
    private BlockPos center;
    private java.lang.ref.WeakReference<net.minecraft.client.multiplayer.ClientLevel> world = new java.lang.ref.WeakReference<>(null);

    int atlas() {
        return Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId();
    }

    // Called with a private texture unit active. First two texels per cell hold
    // six pointers (Direction order) and occupancy. Only exposed faces need UVs.
    void bind(int size) {
        var mc = Minecraft.getInstance();
        var level = mc.level;
        var eye = mc.gameRenderer.getMainCamera().getBlockPosition();
        int width = size * size;
        int cells = width * size;
        int height = size * 10;
        boolean allocate = texture == 0 || this.size != size;
        if (allocate) {
            if (texture != 0) GL11.glDeleteTextures(texture);
            if (this.size != size) {
                this.size = size;
                solids = new BlockState[cells];
                freeFaces = new int[cells * 8 / 6];
                data = BufferUtils.createFloatBuffer(width * height * 4);
            }
            texture = GL11.glGenTextures();
            center = null;
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        long now = level.getGameTime();
        boolean reset = level != world.get() || center == null;
        if (!reset && tick == now && eye.equals(center)) return;
        int oldX = x0, oldY = y0, oldZ = z0;
        x0 = eye.getX() - size / 2;
        y0 = eye.getY() - size / 2;
        z0 = eye.getZ() - size / 2;
        boolean moved = reset || !eye.equals(center);
        dirty.clear();
        rows.clear();
        data.clear();
        if (reset) {
            Arrays.fill(sections, null);
            Arrays.fill(solids, null);
            nextFace = cells * 2;
            freeCount = 0;
            dirty.set(0, cells);
        }

        // At most three sections per axis. The modulo slots are unique
        // inside this window even when the camera crosses a chunk boundary.
        for (int sz = z0 >> 4; sz <= (z0 + size - 1) >> 4; sz++) {
            for (int sx = x0 >> 4; sx <= (x0 + size - 1) >> 4; sx++) {
                var chunk = level.getChunkSource().getChunkNow(sx, sz);
                for (int sy = y0 >> 4; sy <= (y0 + size - 1) >> 4; sy++) {
                    int slot = Math.floorMod(sx, 3) + 3 * Math.floorMod(sy, 3) + 9 * Math.floorMod(sz, 3);
                    int index = level.getSectionIndex(sy << 4);
                    LevelChunkSection section = chunk == null || index < 0 || index >= chunk.getSectionsCount()
                            ? null : chunk.getSection(index);
                    long generation = section == null ? 0 : ((SectionGenerationAccess) section).hbm$getGeneration();
                    boolean changed = sections[slot] != section || generations[slot] != generation;
                    if (!changed && !moved) continue;
                    sections[slot] = section;
                    generations[slot] = generation;
                    for (int z = Math.max(z0, sz * 16); z < Math.min(z0 + size, sz * 16 + 16); z++) {
                        for (int y = Math.max(y0, sy * 16); y < Math.min(y0 + size, sy * 16 + 16); y++) {
                            int first = Math.max(x0, sx * 16);
                            int end = Math.min(x0 + size, sx * 16 + 16);
                            if (!changed && !reset && y >= oldY && y < oldY + size && z >= oldZ && z < oldZ + size) {
                                if (x0 >= oldX) first = Math.max(first, oldX + size);
                                else end = Math.min(end, oldX);
                            }
                            for (int x = first; x < end; x++) {
                                pos.set(x, y, z);
                                BlockState state = section == null ? null : section.getBlockState(x & 15, y & 15, z & 15);
                                if (state != null && (!state.canOcclude() || !state.isSolidRender(level, pos))) state = null;
                                int cell = address(x, y, z);
                                if (!reset && state == solids[cell] && x >= oldX && x < oldX + size
                                        && y >= oldY && y < oldY + size && z >= oldZ && z < oldZ + size) continue;
                                solids[cell] = state;
                                if (!reset) {
                                    dirty.set(cell);
                                    for (Direction side : SIDES)
                                        dirty.set(address(x + side.getStepX(), y + side.getStepY(), z + side.getStepZ()));
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recycle fixed two-layer slots before assigning any new ones.
        for (int i = dirty.nextSetBit(0); i >= 0; i = dirty.nextSetBit(i + 1)) {
            for (int side = 0; side < 6; side++) {
                int pointer = (int) data.get(i * 8 + side);
                if (!reset && pointer != 0) freeFaces[freeCount++] = pointer;
                data.put(i * 8 + side, 0f);
            }
            data.put(i * 8 + 6, solids[i] == null ? 0f : 1f);
            rows.set(i * 2 / width);
        }
        for (int i = dirty.nextSetBit(0); i >= 0; i = dirty.nextSetBit(i + 1)) {
            BlockState state = solids[i];
            if (state == null) continue;
            int x = x0 + Math.floorMod(i % size - x0, size);
            int y = y0 + Math.floorMod(i / size % size - y0, size);
            int z = z0 + Math.floorMod(i / width - z0, size);
            pos.set(x, y, z);
            for (Direction side : SIDES) {
                int nx = x + side.getStepX(), ny = y + side.getStepY(), nz = z + side.getStepZ();
                if (nx < x0 || nx >= x0 + size || ny < y0 || ny >= y0 + size || nz < z0 || nz >= z0 + size
                        || solids[address(nx, ny, nz)] != null) continue;
                int pointer = freeCount > 0 ? freeFaces[freeCount - 1] : nextFace;
                if (pointer + 6 > width * height) continue;
                data.position(pointer * 4);
                random.setSeed(state.getSeed(pos));
                var model = mc.getBlockRenderer().getBlockModel(state);
                var faces = RenderHooks.getModelQuads(model, state, side, random, null);
                // Grass uses a biome-tinted top and a separate overlay on its sides.
                int layers = 0;
                for (var face : faces) {
                    if (face.getDirection() != side || !writeUV(face.getVertices(), side)) continue;
                    int tint = 0xffffff;
                    if (face.isTinted()) {
                        //? if >=26.1 {
                        /*tint = com.hbm_m.platform.legacy.client.LegacyBlockColors.colorInWorld(state, level, pos, face.getTintIndex());
                        *///?} else {
                        tint = mc.getBlockColors().getColor(state, level, pos, face.getTintIndex());
                        //?}
                    }
                    data.put(((tint >> 16) & 255) / 255f);
                    data.put(((tint >> 8) & 255) / 255f);
                    data.put((tint & 255) / 255f);
                    data.put(0f);
                    if (++layers == 2 || data.remaining() < 12) break;
                }
                if (layers > 0) {
                    if (freeCount > 0) freeCount--;
                    else nextFace += 6;
                    rows.set(pointer / width, (pointer + 5) / width + 1);
                    data.put(pointer * 4 + 11, layers);
                    data.put(i * 8 + side.get3DDataValue(), pointer);
                }
            }
        }
        if (!rows.isEmpty()) uploadRows(width, height, allocate);
        tick = now;
        center = eye.immutable();
        if (level != world.get()) world = new java.lang.ref.WeakReference<>(level);
    }

    private void uploadRows(int width, int height, boolean allocate) {
        // NativeImage sub-region uploads can leave a stride and skips in the GL
        // context. Our buffer position already points at the first changed row.
        int buffer = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
        int stride = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
        int skipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
        int skipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
        int swap = GL11.glGetInteger(GL11.GL_UNPACK_SWAP_BYTES);
        try {
            if (buffer != 0) GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
            if (stride != 0) GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
            if (skipRows != 0) GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
            if (skipPixels != 0) GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            if (swap != 0) GL11.glPixelStorei(GL11.GL_UNPACK_SWAP_BYTES, 0);
            // RGBA32F rows are multiples of 16 bytes for any unpack alignment.
            com.mojang.blaze3d.platform.GlStateManager._activeTexture(GL13.GL_TEXTURE2);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            if (allocate) {
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, width, height, 0,
                        GL11.GL_RGBA, GL11.GL_FLOAT, (FloatBuffer) null);
            }
            for (int start = rows.nextSetBit(0); start >= 0; ) {
                int end = rows.nextClearBit(start);
                data.limit(end * width * 4).position(start * width * 4);
                GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, start, width, end - start,
                        GL11.GL_RGBA, GL11.GL_FLOAT, data);
                start = rows.nextSetBit(end);
            }
        } finally {
            if (swap != 0) GL11.glPixelStorei(GL11.GL_UNPACK_SWAP_BYTES, swap);
            if (skipPixels != 0) GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, skipPixels);
            if (skipRows != 0) GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, skipRows);
            if (stride != 0) GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, stride);
            if (buffer != 0) GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, buffer);
        }
    }

    private int address(int x, int y, int z) {
        return Math.floorMod(x, size) + size * (Math.floorMod(y, size) + size * Math.floorMod(z, size));
    }

    void uploadOffset(int location) {
        org.lwjgl.opengl.GL20.glUniform3i(location, Math.floorMod(x0, size),
                Math.floorMod(y0, size), Math.floorMod(z0, size));
    }

    // Store UV at each corner in face-local XY, XZ or ZY order. This retains
    // rotated and mirrored variants selected by the block's position seed.
    private boolean writeUV(int[] v, Direction side) {
        if (v.length < 32 || v.length % 4 != 0) return false;
        int a = side.getStepX() != 0 ? 2 : 0;
        int b = side.getStepY() != 0 ? 2 : 1;
        int mask = 0;
        for (int k = 0; k < v.length; k += v.length / 4) {
            float x = Float.intBitsToFloat(v[k+a]), y = Float.intBitsToFloat(v[k+b]);
            // Rotated baked models can land a few ulps off the unit cube.
            if (Math.min(Math.abs(x), Math.abs(x - 1)) > 0.0001f
                    || Math.min(Math.abs(y), Math.abs(y - 1)) > 0.0001f) return false;
            int corner = Math.round(x) + 2 * Math.round(y);
            int index = data.position() + corner * 2;
            data.put(index, Float.intBitsToFloat(v[k+4]));
            data.put(index+1, Float.intBitsToFloat(v[k+5]));
            mask |= 1 << corner;
        }
        if (mask != 15) return false;
        data.position(data.position() + 8);
        return true;
    }

    void destroy() {
        if (texture != 0) GL11.glDeleteTextures(texture);
        texture = 0;
        world.clear();
        Arrays.fill(sections, null);
        if (solids != null) Arrays.fill(solids, null);
    }
}
