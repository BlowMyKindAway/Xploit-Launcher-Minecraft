package net.xploitlauncher.bootstrap.ui;

import lombok.extern.slf4j.Slf4j;
import net.xploitlauncher.bootstrap.pasta.Pasta;
import net.xploitlauncher.bootstrap.pasta.PastaException;
import net.xploitlauncher.bootstrap.pasta.PastaLink;
import net.xploitlauncher.bootstrap.ui.message.Button;
import net.xploitlauncher.bootstrap.ui.message.MessageHost;
import net.xploitlauncher.bootstrap.ui.message.ProcessMessage;
import net.xploitlauncher.bootstrap.ui.message.SingleButtonMessage;
import net.xploitlauncher.bootstrap.util.stream.OutputRedirectBuffer;

import java.util.ResourceBundle;

@Slf4j
class PastaAction implements Runnable {
    private final ResourceBundle b = UserInterface.getResourceBundle();

    private final MessageHost host;

    PastaAction(MessageHost host) {
        this.host = host;
    }

    @Override
    public void run() {
        host.showMessage(new ProcessMessage(
                b.getString("pasta.sending"),
                () -> {
                    try {
                        sendPasta();
                    } catch (PastaException e) {
                        log.error("Pasta submission failed", e);
                        sendPastaFailed();
                    }
                }
        ));
    }

    private void sendPasta() throws PastaException {
        Pasta pasta = new Pasta(getLogsContent());
        PastaLink link = pasta.send();
        host.showMessage(new SingleButtonMessage(
                b.getString("pasta.success.text"),
                Button.openLink(b.getString("pasta.success.button"), link.getUrl())
        ));
    }

    private void sendPastaFailed() {
        host.showMessage(new SingleButtonMessage(
                b.getString("pasta.fail.text"),
                new Button(b.getString("pasta.fail.button"), this::saveLogs)
        ));
    }

    private void saveLogs() {
        new SaveLogsAction(host).run();
    }

    private static String getLogsContent() {
        return OutputRedirectBuffer.getBuffer();
    }
}
