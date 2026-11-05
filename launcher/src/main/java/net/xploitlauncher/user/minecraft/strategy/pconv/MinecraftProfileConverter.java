package net.xploitlauncher.user.minecraft.strategy.pconv;

import net.xploitlauncher.user.MinecraftUser;
import net.xploitlauncher.user.minecraft.strategy.mcsauth.MinecraftServicesToken;
import net.xploitlauncher.user.minecraft.strategy.oatoken.MicrosoftOAuthToken;
import net.xploitlauncher.user.minecraft.strategy.preq.MinecraftOAuthProfile;

public class MinecraftProfileConverter {
    public MinecraftUser convertToMinecraftUser(MicrosoftOAuthToken microsoftToken,
                                                MinecraftServicesToken minecraftToken,
                                                MinecraftOAuthProfile profile)
            throws MinecraftProfileConversionException {
        try {
            return new MinecraftUser(
                    profile,
                    microsoftToken,
                    minecraftToken
            );
        } catch (RuntimeException rE) {
            throw new MinecraftProfileConversionException(rE);
        }
    }
}
