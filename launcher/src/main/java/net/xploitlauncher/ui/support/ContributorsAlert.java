package net.xploitlauncher.ui.support;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import lombok.extern.slf4j.Slf4j;
import net.xploitlauncher.XploitLauncher;
import net.xploitlauncher.configuration.Configuration;
import net.xploitlauncher.configuration.LangConfiguration;
import net.xploitlauncher.configuration.SimpleConfiguration;
import net.xploitlauncher.ui.alert.Alert;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Slf4j
public final class ContributorsAlert {
    private static JsonObject contributors;
    private static SimpleConfiguration proofreaders;

    private static void showIt() throws Exception {
        if (XploitLauncher.getInstance() == null) {
            return;
        }
        if (contributors == null) {
            try (InputStream is = ContributorsAlert.class.getResourceAsStream("/lang/_contrib.json")) {
                if (is != null) {
                    InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8);
                    contributors = new GsonBuilder().create().fromJson(reader, JsonObject.class);
                } else {
                    contributors = new JsonObject();
                }
            }
        }
        if (proofreaders == null) {
            java.net.URL proofUrl = ContributorsAlert.class.getResource("/lang/_proofr.properties");
            if (proofUrl != null) {
                proofreaders = new SimpleConfiguration(proofUrl);
            } else {
                proofreaders = new SimpleConfiguration();
            }
        }

        Configuration settings = XploitLauncher.getInstance().getSettings();
        Locale locale = settings.getLocale();

        boolean hasUpgraded = XploitLauncher.getVersion().isHigherThanOrEquivalentTo(settings.getVersion("update.asked")),
                contributorsHaveBeenShownBefore = locale.toString().equals(settings.get("contributors"));

        settings.set("contributors", locale.toString());
        settings.set("update.asked", XploitLauncher.getVersion());

        if (hasUpgraded && !contributorsHaveBeenShownBefore) {
            Locale ruLocale = LangConfiguration.ru_RU;
            boolean isUssr = ruLocale != null && settings.isLikelyRussianSpeakingLocale();

            List<String> contributorList = new ArrayList<>();
            int others = 0;

            JsonArray contribArray = contributors.getAsJsonArray(locale.toString());

            if (contribArray == null) {
                return;
            }

            for (JsonElement elem : contribArray.getAsJsonArray()) {
                if (elem.getAsJsonPrimitive().isNumber()) {
                    others = elem.getAsInt();
                    break;
                }
                contributorList.add(elem.getAsString());
            }

            if (contributorList.isEmpty()) {
                return;
            }

            StringBuilder b = new StringBuilder();

            b.append("<b>XploitLauncher</b> ");
            b.append(isUssr ? "переведён на" : "is translated to");
            b.append(" <b>");
            b.append(locale.getDisplayName(locale));
            b.append("</b> ");
            b.append(isUssr ? "благодаря" : "thanks to");
            b.append(" ");

            if (contributorList.size() > 1) {
                b.append(isUssr ? "этим людям" : "these people");
                b.append(":\n");
                for (String contributor : contributorList) {
                    b.append("\n• <b>").append(contributor).append("</b>");
                }
                if (others > 0) {
                    b.append("\n ... and ").append(others).append(" others");
                }
            } else {
                b.append("<b>").append(contributorList.get(0)).append("</b>!");
            }

            String proofreader = proofreaders.get(locale.toString());

            if (proofreader != null) {
                b.append("\n\n");
                b.append(isUssr ? "Перед выпуском перевод проверил товарищ" : "Translation proofreading is done by");
                b.append(" <b>");
                b.append(proofreader);
                b.append("</b>");
            }

            Alert.showMessage(isUssr ? "Перевод" : "Translation", b.toString());
        }
    }

    public static void showAlert() {
        try {
            showIt();
        } catch (Exception e) {
            log.error("Couldn't show window", e);
        }
    }

    private ContributorsAlert() {
    }
}
