package net.xploitlauncher.managed;

public interface ManagedListener<T> {
    void changedSet(ManagedSet<T> set);
}
