package de.bebetter.backend.telegram;

import java.util.List;

/** Die wenigen Aufrufe der Telegram Bot API, die BeBetter nutzt (in Tests ersetzt). */
public interface TelegramApi {

    /**
     * Knopf unter einer Nachricht. data kommt beim Drücken als callbackData zurück; webAppUrl (https) öffnet
     * stattdessen die Website direkt in Telegram. row: Knöpfe mit gleicher Zahl stehen in einer Zeile.
     */
    record Button(String text, String data, String webAppUrl, int row) {
        public Button(String text, String data) {
            this(text, data, null, 0);
        }

        public static Button webApp(String text, String url, int row) {
            return new Button(text, null, url, row);
        }

        public Button inRow(int newRow) {
            return new Button(text, data, webAppUrl, newRow);
        }
    }

    /** Long Polling: wartet bis zu timeoutSeconds auf neue Updates ab offset. */
    List<TelegramUpdate> updates(long offset, int timeoutSeconds);

    void send(long chatId, String text, List<Button> buttons);

    /** Ändert Text und Knöpfe einer früher gesendeten Nachricht. */
    void edit(long chatId, long messageId, String text, List<Button> buttons);

    /**
     * Merkt sich die Menü-Tasten dieses Chats. Jede normale Antwort ohne Inline-Knöpfe trägt sie dann mit,
     * damit die Tasten unten im Chat immer wieder erscheinen. Kein Aufruf bei Telegram.
     */
    void setMenuRows(long chatId, List<List<String>> rows);

    /** Nachricht mit Menü-Tasten unten im Chat (bleiben stehen); Tippen schickt den Tastentext als Nachricht. */
    void sendMenu(long chatId, String text, List<List<String>> rows);

    /** Schickt ein GIF (Adresse, die Telegram selbst abruft) mit Bildunterschrift. */
    void sendAnimation(long chatId, String url, String caption);

    void answerCallback(String callbackId);

    /** Lädt eine Datei (Foto), die ein Nutzer an den Bot geschickt hat. */
    byte[] download(String fileId);

    /** Befehlsmenü in Telegram, languageCode null = Standard. */
    void setCommands(List<String[]> commands, String languageCode);

    /** Menü-Knopf links neben dem Eingabefeld: öffnet die Website (https) in Telegram. */
    void setMenuButton(String text, String url);
}
