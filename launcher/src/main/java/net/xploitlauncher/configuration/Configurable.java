package net.xploitlauncher.configuration;

public interface Configurable {
    void load(AbstractConfiguration configuration);

    void save(AbstractConfiguration configuration);
}
