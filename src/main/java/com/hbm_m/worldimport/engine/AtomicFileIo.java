package com.hbm_m.worldimport.engine;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/** Crash-safe atomic file read/write helpers with fsync before rename. */
public final class AtomicFileIo {

    private AtomicFileIo() {}

    public static void writeBytesAtomic(Path target, byte[] bytes) throws IOException {
        Path parent = target.getParent();
        if (parent != null) Files.createDirectories(parent);
        Path tmp = target.resolveSibling(target.getFileName().toString() + ".tmp");
        try (FileChannel ch = FileChannel.open(tmp,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE)) {
            ch.write(java.nio.ByteBuffer.wrap(bytes));
            ch.force(true);
        }
        moveReplacing(tmp, target);
    }

    public static void moveReplacing(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static void writeCompressedAtomic(Path target, CompoundTag tag) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(4096);
        ImportIoCompat.writeCompressed(tag, baos);
        writeBytesAtomic(target, baos.toByteArray());
    }

    public static @Nullable CompoundTag readCompressedOrNull(Path file) throws IOException {
        if (!Files.isRegularFile(file)) return null;
        return ImportIoCompat.readCompressed(file);
    }

    public static void writeUncompressedAtomic(Path target, CompoundTag tag) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(4096);
        try (DataOutputStream out = new DataOutputStream(baos)) {
            NbtIo.write(tag, out);
        }
        writeBytesAtomic(target, baos.toByteArray());
    }

    public static @Nullable CompoundTag readUncompressedOrNull(Path file) throws IOException {
        if (!Files.isRegularFile(file)) return null;
        try (DataInputStream in = new DataInputStream(Files.newInputStream(file))) {
            return NbtIo.read(in);
        }
    }
}
