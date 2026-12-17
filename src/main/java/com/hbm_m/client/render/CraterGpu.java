package com.hbm_m.client.render;

import com.hbm_m.explosion.CraterCompute;
import com.hbm_m.explosion.CraterCompute.Batch;
import com.hbm_m.explosion.CraterCompute.Tier;
import com.hbm_m.main.MainRegistry;
import org.lwjgl.opengl.GL;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;
import static org.lwjgl.opengl.GL43C.*;
import static org.lwjgl.opengl.GL44C.GL_MAP_COHERENT_BIT;
import static org.lwjgl.opengl.GL44C.GL_MAP_PERSISTENT_BIT;
import static org.lwjgl.opengl.GL44C.GL_CLIENT_MAPPED_BUFFER_BARRIER_BIT;
import static org.lwjgl.opengl.GL44C.glBufferStorage;

/** Render-thread only. One in-flight packet, no server waits and no persistent world references. */
public final class CraterGpu {
    private static final String MODE = System.getProperty("hbm.mk5.compute", "cpu");
    private static final int TARGET = GL_SHADER_STORAGE_BUFFER;
    private static final String SOURCE = """
            #version 430 core
            layout(local_size_x=64) in;
            layout(std430,binding=0) readonly buffer InData { double data[]; };
            layout(std430,binding=1) writeonly buffer OutData { uint paths[]; };
            uniform uint count;
            void main(){
                uint id=gl_GlobalInvocationID.x;
                if(id>=count) return;
                uint i=id*6u;
                precise double x=data[i], y=data[i+1u], z=data[i+2u];
                uint path=0u;
                for(uint b=0u;b<32u;b+=2u){
                    if(x<y && x<z) x+=data[i+3u];
                    else if(y<z){path|=1u<<b; y+=data[i+4u];}
                    else {path|=2u<<b; z+=data[i+5u];}
                }
                paths[id]=path;
            }
            """;
    private static int program, in, out;
    private static long fence, dispatchedAt;
    private static ByteBuffer mapped;
    private static Batch pending;
    private static boolean disabled, tested;

    private record Binding(int index, int name, long start, long size) {
        Binding(int index) {
            this(index, glGetIntegeri(GL_SHADER_STORAGE_BUFFER_BINDING,index),
                    glGetInteger64i(GL_SHADER_STORAGE_BUFFER_START,index),
                    glGetInteger64i(GL_SHADER_STORAGE_BUFFER_SIZE,index));
        }
        void restore() {
            if (name == 0 || size == 0) glBindBufferBase(TARGET,index,name);
            else glBindBufferRange(TARGET,index,name,start,size);
        }
    }

    private static void init() {
        int shader = glCreateShader(GL_COMPUTE_SHADER);
        try {
            glShaderSource(shader,SOURCE);
            glCompileShader(shader);
            if (glGetShaderi(shader,GL_COMPILE_STATUS)==0) throw new IllegalStateException(glGetShaderInfoLog(shader));
            program = glCreateProgram();
            glAttachShader(program,shader);
            glLinkProgram(program);
            if (glGetProgrami(program,GL_LINK_STATUS)==0) throw new IllegalStateException(glGetProgramInfoLog(program));
        } finally { glDeleteShader(shader); }
        in = glGenBuffers();
        out = glGenBuffers();
        glBindBuffer(TARGET,in);
        glBufferData(TARGET,48L*CraterCompute.LIMIT,GL_STREAM_DRAW);
        if (glGetBufferParameteri(TARGET,GL_BUFFER_SIZE)!=48*CraterCompute.LIMIT)
            throw new IllegalStateException("MK5 input allocation");
        glBindBuffer(TARGET,out);
        var caps = GL.getCapabilities();
        int bytes = 4*CraterCompute.LIMIT;
        if ("auto".equals(MODE) && (caps.OpenGL44 || caps.GL_ARB_buffer_storage)
                && caps.glBufferStorage!=0 && caps.glMapBufferRange!=0) {
            int flags = GL_MAP_READ_BIT | GL_MAP_PERSISTENT_BIT | GL_MAP_COHERENT_BIT;
            glBufferStorage(TARGET,bytes,flags);
            mapped = glMapBufferRange(TARGET,0,bytes,flags);
            if (mapped != null) mapped.order(ByteOrder.nativeOrder());
            else {
                glDeleteBuffers(out);
                out = glGenBuffers();
                glBindBuffer(TARGET,out);
            }
        }
        if (mapped == null) glBufferData(TARGET,bytes,GL_STREAM_READ);
        if (glGetBufferParameteri(TARGET,GL_BUFFER_SIZE)!=bytes)
            throw new IllegalStateException("MK5 output allocation");
    }

    private static void dispatch(Batch batch) {
        pending = batch;
        int n = batch.input().length/6;
        glUseProgram(program);
        glBindBufferBase(TARGET,1,out);
        glBindBufferBase(TARGET,0,in);
        glBufferSubData(TARGET,0,batch.input());
        glUniform1ui(glGetUniformLocation(program,"count"),n);
        glDispatchCompute((n+63)/64,1,1);
        glMemoryBarrier(mapped==null ? GL_BUFFER_UPDATE_BARRIER_BIT : GL_CLIENT_MAPPED_BUFFER_BARRIER_BIT);
        fence = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE,0);
        dispatchedAt = System.nanoTime();
        if (fence==0) throw new IllegalStateException("MK5 fence");
    }

    private static void poll() {
        int status = glClientWaitSync(fence,0,0L);
        if (status==GL_TIMEOUT_EXPIRED) {
            if (System.nanoTime()-dispatchedAt > 250_000_000L)
                throw new IllegalStateException("MK5 fence timeout");
            return;
        }
        if (status==GL_WAIT_FAILED) throw new IllegalStateException("MK5 wait failed");
        glDeleteSync(fence);
        fence = 0;
        double[] input = pending.input();
        int[] paths = new int[input.length/6];
        if (mapped!=null) mapped.asIntBuffer().get(paths);
        else {
            glBindBuffer(TARGET,out);
            glGetBufferSubData(TARGET,0,paths);
        }
        for (int i=0;i<paths.length;i++)
            if (CraterCompute.reference(input,i*6)!=paths[i]) throw new IllegalStateException("MK5 DDA mismatch");
        if (!pending.result().complete(paths))
            throw new IllegalStateException("MK5 missed the server deadline");
        pending = null;
        if (!tested) {
            tested = true;
            CraterCompute.tier = mapped==null ? Tier.COMPUTE : Tier.PERSISTENT;
            MainRegistry.LOGGER.info("[MK5] Verified DDA tier {}",CraterCompute.tier);
        }
    }

    private static void release() {
        CraterCompute.tier = Tier.CPU;
        if (pending!=null) pending.result().complete(null);
        pending = null;
        Batch queued = CraterCompute.claim();
        if (queued!=null) queued.result().complete(null);
        if (fence!=0) glDeleteSync(fence);
        if (in!=0) glDeleteBuffers(in);
        if (out!=0) glDeleteBuffers(out);
        if (program!=0) glDeleteProgram(program);
        fence = 0;
        program = in = out = 0;
        mapped = null;
        tested = false;
    }

    public static void tick(boolean integrated) {
        if (disabled || !("auto".equals(MODE) || "compute".equals(MODE))) return;
        try {
            if (!integrated) {
                if (program!=0) release();
                return;
            }
            if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
            if (program==0) {
                var c = GL.getCapabilities();
                if (!c.OpenGL43 || c.glDispatchCompute==0 || c.glMemoryBarrier==0
                        || c.glFenceSync==0 || c.glClientWaitSync==0 || c.glBindBufferBase==0
                        || glGetInteger(GL_MAX_COMPUTE_SHADER_STORAGE_BLOCKS)<2
                        || glGetInteger(GL_MAX_SHADER_STORAGE_BUFFER_BINDINGS)<2
                        || glGetInteger64(GL_MAX_SHADER_STORAGE_BLOCK_SIZE)<48L*CraterCompute.LIMIT
                        || glGetInteger(GL_MAX_COMPUTE_WORK_GROUP_INVOCATIONS)<64
                        || glGetIntegeri(GL_MAX_COMPUTE_WORK_GROUP_SIZE,0)<64
                        || glGetIntegeri(GL_MAX_COMPUTE_WORK_GROUP_COUNT,0)<CraterCompute.LIMIT/64)
                    throw new IllegalStateException("Insufficient GL compute capabilities");
            }
            Batch next = tested && pending==null ? CraterCompute.claim() : null;
            if (tested && pending==null && (next==null || next.result().isDone())) return;
            int previous = glGetInteger(GL_CURRENT_PROGRAM);
            int buffer = glGetInteger(GL_SHADER_STORAGE_BUFFER_BINDING);
            Binding a = new Binding(0), b = new Binding(1);
            try {
                if (program==0) {
                    init();
                    dispatch(new Batch(new double[]{1,1,1,1,1,1, 0,3,7,2,4,0.5,
                            Double.POSITIVE_INFINITY,1,2,Double.POSITIVE_INFINITY,1,2},new CompletableFuture<>()));
                } else if (pending!=null) poll();
                else dispatch(next);
            } finally {
                a.restore();
                b.restore();
                glBindBuffer(TARGET,buffer);
                glUseProgram(previous);
            }
        } catch (RuntimeException | LinkageError failure) {
            disabled = true;
            CraterCompute.tier = Tier.CPU;
            MainRegistry.LOGGER.warn("[MK5] Falling back to CPU",failure);
            release();
        }
    }
}
