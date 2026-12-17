package de.bebetter.backend.telegram;

/**
 * Das, was der Bot aus einem Telegram-Update braucht.
 * text: Nachricht oder Bildunterschrift; photoFileId: größtes Foto; callbackId/callbackData: Knopfdruck.
 */
public record TelegramUpdate(long updateId, long chatId, String chatType, String languageCode, String text,
                             String photoFileId, String callbackId, String callbackData) {

    public boolean privateChat() {
        return "private".equals(chatType);
    }
}
