package net.minecraft.core;
public interface Registry<T> {
    net.minecraft.resources.Identifier getKey(T value);
}
