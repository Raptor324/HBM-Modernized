package com.hbm_m.api.tile;

/**
 * The lock interface from {@code TileEntityLockableBase} (1.7.10): pins, lock state, and
 * pick factor. Lockable block entities (crates, safe, mass storage, filing cabinet,
 * doors) implement it and hold the state in a shared {@link LockState};
 * {@code ItemLock} (padlock) sets it.
 */
public interface ILockableTile {

    /** The shared lock state (one base for all lockable block entities). */
    LockState getLockState();

    default boolean isLocked() { return getLockState().isLocked; }
    void lock();
    void unlock();
    void setPins(int pins);
    default int getPins() { return getLockState().lock; }
    void setMod(double mod);
    default double getMod() { return getLockState().lockMod; }

    /** Original TileEntityLockableBase.cheesable: the lock can be duplicated with key_kit. */
    default boolean isCheesable() { return getLockState().cheesable; }
    default void setCheesable(boolean cheesable) { getLockState().cheesable = cheesable; }
}
