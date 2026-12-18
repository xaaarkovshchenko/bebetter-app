package de.bebetter.backend.telegram;

/**
 * Das, was der Bot aus einem Telegram-Update braucht.
 * text: Nachricht oder Bildunterschrift; photoFileId: größtes Foto; callbackId/callbackData: Knopfdruck;
 * messageId: Nachricht, unter der der gedrückte Knopf saß (0 ohne Knopfdruck).
 */
public record TelegramUpdate(long updateId, long chatId, String chatType, String languageCode, String text,
                             String photoFileId, String callbackId, String callbackData, long messageId) {

    public TelegramUpdate(long updateId, long chatId, String chatType, String languageCode, String text,
                          String photoFileId, String callbackId, String callbackData) {
        this(updateId, chatId, chatType, languageCode, text, photoFileId, callbackId, callbackData, 0L);
    }

    public boolean privateChat() {
        return "private".equals(chatType);
    }
}
