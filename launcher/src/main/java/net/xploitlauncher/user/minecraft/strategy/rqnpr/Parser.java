package net.xploitlauncher.user.minecraft.strategy.rqnpr;

import net.xploitlauncher.exceptions.ParseException;
import org.slf4j.Logger;

@FunctionalInterface
public interface Parser<V extends Validatable> {
    V parseResponse(Logger logger, String response) throws ParseException;
}
