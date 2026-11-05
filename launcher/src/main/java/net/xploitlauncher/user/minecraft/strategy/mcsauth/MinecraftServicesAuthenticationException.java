package net.xploitlauncher.user.minecraft.strategy.mcsauth;

import net.xploitlauncher.user.minecraft.strategy.MinecraftAuthenticationException;

public class MinecraftServicesAuthenticationException extends MinecraftAuthenticationException {
    public MinecraftServicesAuthenticationException(Throwable cause) {
        super(cause);
    }

    @Override
    public String getShortKey() {
        return "minecraft_services_auth";
    }
}
