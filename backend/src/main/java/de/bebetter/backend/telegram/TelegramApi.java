package de.bebetter.backend.telegram;

import java.util.List;

/** Die wenigen Aufrufe der Telegram Bot API, die BeBetter nutzt (in Tests ersetzt). */
public interface TelegramApi {

    /** Knopf unter einer Nachricht; data kommt beim Drücken als callbackData zurück. */
    record Button(String text, String data) {}

    /** Long Polling: wartet bis zu timeoutSeconds auf neue Updates ab offset. */
    List<TelegramUpdate> updates(long offset, int timeoutSeconds);

    void send(long chatId, String text, List<Button> buttons);

    void answerCallback(String callbackId);

    /** Lädt eine Datei (Foto), die ein Nutzer an den Bot geschickt hat. */
    byte[] download(String fileId);

    /** Befehlsmenü in Telegram, languageCode null = Standard. */
    void setCommands(List<String[]> commands, String languageCode);
}
