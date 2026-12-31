package com.hbm_m.platform;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

/**
 * Cross-loader lazy capability handle (Forge 1.20.1 + NeoForge 1.21.1/26.3).
 *
 * <p>Mirrors Forge's {@code LazyOptional} semantics everywhere so block entities implement
 * {@code getHbmCapability} / {@code invalidateHbmCaps} once without {@code //? if forge} duplication.
 * On Forge, {@link #toForge()} lazily caches and invalidates a paired {@code LazyOptional} for
 * {@code BlockEntity.getCapability}; on NeoForge, {@link HbmCaps#query} unwraps directly via
 * {@link #orElse(Object)}.</p>
 */
public final class LazyCap<T> {

    private static final LazyCap<Void> EMPTY;
    static {
        LazyCap<Void> e = new LazyCap<>((Supplier<Void>) null);
        e.isValid = false;
        EMPTY = e;
    }

    private @Nullable Supplier<? extends T> supplier;
    private @Nullable T resolved;
    private boolean isValid = true;
    private @Nullable java.util.List<Consumer<LazyCap<T>>> listeners;
    //? if forge {
    private @Nullable net.minecraftforge.common.util.LazyOptional<T> forgeCache;
    //?}

    private LazyCap(@Nullable Supplier<? extends T> supplier) {
        this.supplier = supplier;
    }

    private LazyCap(@Nullable T resolvedValue, boolean preResolved) {
        this.supplier = null;
        this.resolved = resolvedValue;
    }

    public static <T> LazyCap<T> of(@Nullable Supplier<? extends T> supplier) {
        return supplier == null ? empty() : new LazyCap<>(supplier);
    }

    /** Fixed value (null = empty). Also unwraps an already-wrapped {@code LazyCap} or Forge {@code LazyOptional}. */
    @SuppressWarnings("unchecked")
    public static <T> LazyCap<T> ofObj(@Nullable Object value) {
        if (value == null) return empty();
        if (value instanceof LazyCap<?> lc) return (LazyCap<T>) lc;
        //? if forge {
        if (value instanceof net.minecraftforge.common.util.LazyOptional<?> lo) {
            return fromForge((net.minecraftforge.common.util.LazyOptional<T>) lo);
        }
        //?}
        T v = (T) value;
        return new LazyCap<>(v, true);
    }

    @SuppressWarnings("unchecked")
    public static <T> LazyCap<T> empty() {
        return (LazyCap<T>) EMPTY;
    }

    //? if forge {
    /** Wraps a Forge {@code LazyOptional} into a {@code LazyCap}, forwarding invalidation. */
    public static <T> LazyCap<T> fromForge(@Nullable net.minecraftforge.common.util.LazyOptional<T> opt) {
        if (opt == null || !opt.isPresent()) return empty();
        LazyCap<T> cap = new LazyCap<>(() -> opt.orElse(null));
        cap.forgeCache = opt;
        opt.addListener(ignored -> cap.invalidate());
        return cap;
    }

    /** Returns a Forge {@code LazyOptional} backed by this {@code LazyCap} (cached and invalidated together). */
    public net.minecraftforge.common.util.LazyOptional<T> toForge() {
        if (!isValid || this == EMPTY) return net.minecraftforge.common.util.LazyOptional.empty();
        net.minecraftforge.common.util.LazyOptional<T> cached = this.forgeCache;
        if (cached != null && cached.isPresent()) return cached;
        T v = getValue();
        if (v == null) return net.minecraftforge.common.util.LazyOptional.empty();
        cached = net.minecraftforge.common.util.LazyOptional.of(() -> v);
        this.forgeCache = cached;
        return cached;
    }
    //?}

    @SuppressWarnings("unchecked")
    public <X> LazyCap<X> cast() {
        return (LazyCap<X>) this;
    }

    private @Nullable T getValue() {
        if (!isValid) return null;
        if (resolved != null) return resolved;
        if (supplier == null) return null;
        resolved = supplier.get();
        return resolved;
    }

    public boolean isPresent() {
        return getValue() != null;
    }

    public void ifPresent(Consumer<? super T> consumer) {
        T v = getValue();
        if (v != null) consumer.accept(v);
    }

    public T orElse(T other) {
        T v = getValue();
        return v != null ? v : other;
    }

    public T orElseGet(Supplier<? extends T> other) {
        T v = getValue();
        return v != null ? v : other.get();
    }

    public T orElseThrow() {
        T v = getValue();
        if (v == null) throw new IllegalStateException("LazyCap is empty");
        return v;
    }

    public <X extends Throwable> T orElseThrow(Supplier<? extends X> exceptionSupplier) throws X {
        T v = getValue();
        if (v == null) throw exceptionSupplier.get();
        return v;
    }

    public Optional<T> resolve() {
        return Optional.ofNullable(getValue());
    }

    public <U> Optional<U> map(Function<? super T, ? extends U> mapper) {
        T v = getValue();
        return v == null ? Optional.empty() : Optional.ofNullable(mapper.apply(v));
    }

    public <U> LazyCap<U> lazyMap(Function<? super T, ? extends U> mapper) {
        if (!isValid || (resolved == null && supplier == null)) return empty();
        return of(() -> {
            T v = getValue();
            return v == null ? null : mapper.apply(v);
        });
    }

    /** Listener called when {@link #invalidate()} is invoked. */
    public void addListener(Consumer<LazyCap<T>> listener) {
        if (listener != null) {
            if (!this.isValid) {
                listener.accept(this);
            } else {
                if (this.listeners == null) {
                    this.listeners = new java.util.concurrent.CopyOnWriteArrayList<>();
                }
                this.listeners.add(listener);
            }
        }
    }

    public void invalidate() {
        if (this == EMPTY || !this.isValid) return;
        this.isValid = false;
        this.resolved = null;
        //? if forge {
        net.minecraftforge.common.util.LazyOptional<T> fc = this.forgeCache;
        this.forgeCache = null;
        if (fc != null) {
            fc.invalidate();
        }
        //?}
        if (this.listeners != null) {
            for (Consumer<LazyCap<T>> listener : this.listeners) {
                listener.accept(this);
            }
            this.listeners = null;
        }
    }
}
