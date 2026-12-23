package com.hbm_m.platform.legacy.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;

/**
 * [26.x] Zeichnet Vertices aus altem Immediate-Mode-Code auf (Positionen und Normalen sind beim
 * Aufzeichnen bereits durch die PoseStack transformiert) und reicht sie pro {@link RenderType} als
 * {@code submitCustomGeometry} mit Identitäts-Pose an einen {@link SubmitNodeCollector} weiter.
 *
 * <p>Nur auf dem Render-Thread benutzen.
 */
public class RecordingBufferSource implements MultiBufferSource {

    /** Collector des gerade laufenden {@code submit}-Aufrufs (für {@code BufferSource.endBatch()}). */
    private static SubmitNodeCollector currentCollector;
    /** Zusätzliche Transformation beim Übergeben (Hand-Durchgang), sonst {@code null}. */
    private static Matrix4f flushTransform;

    private final Map<RenderType, Recorder> recorders = new IdentityHashMap<>();
    /** Recorder mit Inhalt (oder in dieser Runde angefragt), in der Reihenfolge der ersten Benutzung. */
    private final List<Recorder> order = new ArrayList<>();
    /** Läuft gerade ein Submit in die Welt, bei dem OBJ-Bauteile instanziert werden dürfen? */
    private boolean instanced;

    public static void setCurrentCollector(SubmitNodeCollector collector) {
        currentCollector = collector;
    }

    public static void setFlushTransform(Matrix4f transform) {
        flushTransform = transform;
    }

    public static SubmitNodeCollector currentCollector() {
        return currentCollector;
    }

    /** Ein freier Puffer für den nächsten BER-Submit (Render-Thread; verschachtelt bekommt eine neue Instanz). */
    private static RecordingBufferSource pooled;

    /** Zähler der BER-Submits (Mess-Hook). */
    public static long berSubmits;

    /** Puffer für einen Submit in {@code collector}; danach {@link #release}. */
    public static RecordingBufferSource acquire(SubmitNodeCollector collector) {
        RecordingBufferSource s = pooled;
        if (s != null) {
            pooled = null;
        } else {
            s = new RecordingBufferSource();
        }
        s.instanced = flushTransform == null
                && com.hbm_m.platform.legacy.client.nucleus.ObjInstancing26.accepts(collector);
        return s;
    }

    /** Zurück in den Pool; erst nach {@link #flushTo} aufrufen. */
    public static void release(RecordingBufferSource s) {
        s.reset();
        s.instanced = false;
        pooled = s;
    }

    /** Leert die Aufzeichnung, behält aber die Recorder samt Arrays (keine Neu-Allokation im nächsten Bild). */
    public void reset() {
        for (int i = 0; i < order.size(); i++) {
            Recorder r = order.get(i);
            r.size = 0;
            r.listed = false;
        }
        order.clear();
    }

    private void list(Recorder r) {
        if (r.listed) return;
        r.listed = true;
        order.add(r);
    }

    @Override
    public VertexConsumer getBuffer(RenderType renderType) {
        Recorder r = recorders.get(renderType);
        if (r == null) {
            r = new Recorder(this, renderType);
            recorders.put(renderType, r);
        }
        list(r);
        return r;
    }

    public boolean isEmpty() {
        for (int i = 0; i < order.size(); i++) {
            if (order.get(i).size > 0) return false;
        }
        return true;
    }

    /** Übergibt alles Aufgezeichnete an {@code collector} und leert den Puffer. */
    public void flushTo(SubmitNodeCollector collector) {
        if (collector == null) {
            clear();
            return;
        }
        Matrix4f transform = flushTransform;
        PoseStack identity = null;
        for (int i = 0; i < order.size(); i++) {
            Recorder r = order.get(i);
            if (r.size == 0) continue;
            final Recorder snapshot = r.copy();
            if (transform != null) snapshot.transform(transform);
            if (identity == null) identity = new PoseStack();
            collector.submitCustomGeometry(identity, r.type, (pose, vc) -> snapshot.replay(vc));
        }
        reset();
    }

    /**
     * Wie {@link #flushTo}, aber ohne Kopie: der Puffer darf erst wieder beschrieben werden, wenn das Bild gezeichnet
     * ist. Für grosse Aufzeichnungen, die jemand über das Bild hinaus behält (Partikel).
     */
    public void submitTo(SubmitNodeCollector collector) {
        PoseStack identity = new PoseStack();
        for (int i = 0; i < order.size(); i++) {
            Recorder r = order.get(i);
            if (r.size > 0) collector.submitCustomGeometry(identity, r.type, (pose, vc) -> r.replay(vc));
        }
    }

    protected void flushToCurrent() {
        flushTo(currentCollector);
    }

    /** Verschiebt alles Aufgezeichnete nach {@code other}. */
    public void handOver(RecordingBufferSource other) {
        for (int i = 0; i < order.size(); i++) {
            Recorder r = order.get(i);
            if (r.size == 0) continue;
            ((Recorder) other.getBuffer(r.type)).append(r);
        }
        clear();
    }

    public void clear() {
        recorders.clear();
        order.clear();
    }

    /** Flache Vertex-Aufzeichnung: x y z | argb | u v | overlay | light | nx ny nz | lineWidth. */
    public static final class Recorder implements VertexConsumer  {
        private static final int STRIDE = 12;
        public final RenderType type;
        /** Merkplatz von {@code ObjInstancing26} für {@link #type}. */
        public Object instanceGroup;
        private final RecordingBufferSource owner;
        private boolean listed;
        float[] data = new float[STRIDE * 64];
        int size;

        private Recorder(RecordingBufferSource owner, RenderType type) {
            this.owner = owner;
            this.type = type;
        }

        /** Landet das Aufgezeichnete unverändert in der Welt, so dass Bauteile auch instanziert werden dürfen? */
        public boolean instanced() {
            return owner.instanced;
        }

        private int base() {
            return (size - 1) * STRIDE;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (size == 0) owner.list(this); // auch wenn der Puffer seit getBuffer schon einmal übergeben wurde
            if ((size + 1) * STRIDE > data.length) {
                data = Arrays.copyOf(data, data.length * 2);
            }
            size++;
            int b = base();
            data[b] = x;
            data[b + 1] = y;
            data[b + 2] = z;
            data[b + 3] = Float.intBitsToFloat(0xFFFFFFFF);
            data[b + 4] = 0;
            data[b + 5] = 0;
            data[b + 6] = Float.intBitsToFloat(0);
            data[b + 7] = Float.intBitsToFloat(0x00F000F0);
            data[b + 8] = 0;
            data[b + 9] = 1;
            data[b + 10] = 0;
            data[b + 11] = 1;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return setColor((a & 0xFF) << 24 | (r & 0xFF) << 16 | (g & 0xFF) << 8 | (b & 0xFF));
        }

        @Override
        public VertexConsumer setColor(int argb) {
            if (size > 0) data[base() + 3] = Float.intBitsToFloat(argb);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            if (size > 0) {
                data[base() + 4] = u;
                data[base() + 5] = v;
            }
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            if (size > 0) data[base() + 6] = Float.intBitsToFloat((u & 0xFFFF) | (v & 0xFFFF) << 16);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            if (size > 0) data[base() + 7] = Float.intBitsToFloat((u & 0xFFFF) | (v & 0xFFFF) << 16);
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float nx, float ny, float nz) {
            if (size > 0) {
                data[base() + 8] = nx;
                data[base() + 9] = ny;
                data[base() + 10] = nz;
            }
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            if (size > 0) data[base() + 11] = width;
            return this;
        }

        void append(Recorder other) {
            int need = (size + other.size) * STRIDE;
            if (need > data.length) data = Arrays.copyOf(data, Math.max(need, data.length * 2));
            System.arraycopy(other.data, 0, data, size * STRIDE, other.size * STRIDE);
            size += other.size;
        }

        Recorder copy() {
            Recorder c = new Recorder(owner, type);
            c.data = Arrays.copyOf(data, Math.max(STRIDE, size * STRIDE));
            c.size = size;
            return c;
        }

        void transform(Matrix4f m) {
            Vector3f v = new Vector3f();
            for (int i = 0; i < size; i++) {
                int b = i * STRIDE;
                m.transformPosition(data[b], data[b + 1], data[b + 2], v);
                data[b] = v.x;
                data[b + 1] = v.y;
                data[b + 2] = v.z;
                m.transformDirection(data[b + 8], data[b + 9], data[b + 10], v);
                if (v.lengthSquared() > 0) v.normalize();
                data[b + 8] = v.x;
                data[b + 9] = v.y;
                data[b + 10] = v.z;
            }
        }

        void replay(VertexConsumer vc) {
            for (int i = 0; i < size; i++) {
                int b = i * STRIDE;
                int overlay = Float.floatToRawIntBits(data[b + 6]);
                int light = Float.floatToRawIntBits(data[b + 7]);
                vc.addVertex(data[b], data[b + 1], data[b + 2])
                        .setColor(Float.floatToRawIntBits(data[b + 3]))
                        .setUv(data[b + 4], data[b + 5])
                        .setUv1(overlay & 0xFFFF, overlay >>> 16)
                        .setUv2(light & 0xFFFF, light >>> 16)
                        .setNormal(data[b + 8], data[b + 9], data[b + 10])
                        .setLineWidth(data[b + 11]);
            }
        }
    }
}
