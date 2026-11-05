package net.xploitlauncher.user.minecraft.strategy.pconv;

import net.xploitlauncher.user.minecraft.strategy.MinecraftAuthenticationException;

public class MinecraftProfileConversionException extends MinecraftAuthenticationException {
    public MinecraftProfileConversionException(Throwable cause) {
        super(cause);
    }

    @Override
    public String getShortKey() {
        return "minecraft_profile_conversion";
    }
}
