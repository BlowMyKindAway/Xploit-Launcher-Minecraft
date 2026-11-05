package net.xploitlauncher.user.minecraft.strategy.preq;

import net.xploitlauncher.user.minecraft.strategy.MinecraftAuthenticationException;

public class MinecraftProfileRequestException extends MinecraftAuthenticationException {
    public MinecraftProfileRequestException(Throwable cause) {
        super(cause);
    }

    @Override
    public String getShortKey() {
        return "minecraft_profile_request";
    }
}
