package net.xploitlauncher.user.minecraft.strategy.oatoken;

import lombok.extern.slf4j.Slf4j;
import net.xploitlauncher.user.minecraft.oauth.OAuthApplication;
import net.xploitlauncher.user.minecraft.strategy.oareq.MicrosoftOAuthCodeRequestException;
import net.xploitlauncher.user.minecraft.strategy.oareq.MicrosoftOAuthExchangeCode;
import net.xploitlauncher.user.minecraft.strategy.oareq.OAuthUrlParser;
import net.xploitlauncher.user.minecraft.strategy.oareq.embed.BrowserConfiguration;
import net.xploitlauncher.user.minecraft.strategy.oareq.embed.EmbeddedBrowserStrategy;
import net.xploitlauncher.user.minecraft.strategy.oareq.embed.EmbeddedBrowserUrlProducer;
import net.xploitlauncher.user.minecraft.strategy.oareq.embed.JavaFXBrowser;
import net.xploitlauncher.user.minecraft.strategy.oatoken.exchange.MicrosoftOAuthCodeExchangeException;
import net.xploitlauncher.user.minecraft.strategy.oatoken.exchange.MicrosoftOAuthCodeExchanger;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.TimeoutException;

@Slf4j
public class MicrosoftOAuthCodeExchangerTest {

    @Test
    @Disabled
    void test() throws InterruptedException, MicrosoftOAuthCodeRequestException, MicrosoftOAuthCodeExchangeException, IOException, TimeoutException {
        EmbeddedBrowserStrategy embeddedBrowserStrategy = new EmbeddedBrowserStrategy(
                new JavaFXBrowser(true),
                new EmbeddedBrowserUrlProducer(),
                new BrowserConfiguration("", Collections.emptyList()),
                new OAuthUrlParser()
        );
        MicrosoftOAuthExchangeCode microsoftOAuthExchangeCode =
                embeddedBrowserStrategy.requestMicrosoftOAuthCode();
        MicrosoftOAuthCodeExchanger exchangeStrategy =
                new MicrosoftOAuthCodeExchanger(OAuthApplication.OFFICIAL_LAUNCHER);
        MicrosoftOAuthToken microsoftOAuthToken =
                exchangeStrategy.exchangeMicrosoftOAuthCode(microsoftOAuthExchangeCode);
        log.info("{}", microsoftOAuthToken);
    }

}