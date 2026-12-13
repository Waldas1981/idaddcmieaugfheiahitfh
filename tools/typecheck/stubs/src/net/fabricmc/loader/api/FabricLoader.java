package net.fabricmc.loader.api;
public interface FabricLoader {
    static FabricLoader getInstance() { return new FabricLoader() {
        public java.nio.file.Path getGameDir() { return java.nio.file.Path.of("."); }
        public java.nio.file.Path getConfigDir() { return java.nio.file.Path.of("config"); }
        public boolean isModLoaded(String id) { return true; }
    }; }
    java.nio.file.Path getGameDir();
    java.nio.file.Path getConfigDir();
    boolean isModLoaded(String id);
}
