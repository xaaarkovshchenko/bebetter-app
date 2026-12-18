package de.bebetter.backend;

import de.bebetter.backend.telegram.NutritionClient;
import de.bebetter.backend.telegram.TelegramApi;
import de.bebetter.backend.telegram.TelegramBot;
import de.bebetter.backend.telegram.TelegramLinks;
import de.bebetter.backend.telegram.TelegramReminderJob;
import de.bebetter.backend.telegram.TelegramUpdate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Telegram-Bot: Konto verknüpfen, Befehle, Foto-Schätzung, Erinnerung, Trennen. Telegram selbst ist ersetzt. */
@TestPropertySource(properties = {
        "telegram.bot-token=123:test-token", "telegram.bot-username=bebetter_test_bot",
        "telegram.polling=false", "telegram.reminder-cron=-"})
class TelegramIntegrationTest extends Sprint5Support {

    static final long CHAT = 4242L;

    @MockitoBean TelegramApi api;
    @MockitoBean NutritionClient nutrition;
    @Autowired TelegramBot bot;
    @Autowired TelegramLinks links;
    @Autowired TelegramReminderJob reminders;

    long updateId = 1;

    TelegramUpdate text(String text) {
        return new TelegramUpdate(updateId++, CHAT, "private", "de", text, null, null, null);
    }

    String lastMessage() {
        var captor = ArgumentCaptor.forClass(String.class);
        verify(api, atLeastOnce()).send(eq(CHAT), captor.capture(), anyList());
        return captor.getValue();
    }

    String connect() throws Exception {
        String body = call(post("/account/telegram/link"), token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresInMinutes").value(15))
                .andReturn().getResponse().getContentAsString();
        String url = json.readTree(body).path("url").asText();
        assertTrue(url.startsWith("https://t.me/bebetter_test_bot?start="), url);
        String code = url.substring(url.indexOf('=') + 1);
        bot.handle(text("/start " + code));
        return code;
    }

    @Test
    void linkWithOneTimeCode() throws Exception {
        call(get("/account/telegram"), token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.connected").value(false));
        String code = connect();
        assertTrue(lastMessage().startsWith("Fertig"));
        call(get("/account/telegram"), token, null)
                .andExpect(jsonPath("$.connected").value(true))
                .andExpect(jsonPath("$.reminderHour").value(18));
        // Nur der Hash liegt in der Datenbank, und der Code gilt nur einmal
        assertEquals(0, jdbc.queryForObject("select count(*) from telegram_code where nutzer_id = ?", Integer.class, user));
        bot.handle(new TelegramUpdate(updateId++, 99L, "private", "en", "/start " + code, null, null, null));
        verify(api).send(eq(99L), contains("expired"), anyList());
        assertTrue(links.byChat(99L).isEmpty());
        // Export enthält die Verknüpfung
        call(get("/account/export"), token, null).andExpect(jsonPath("$.telegram[0].chat_id").value(CHAT));
    }

    @Test
    void unknownChatGetsInstructions() {
        bot.handle(text("/today"));
        assertTrue(lastMessage().contains("Einstellungen → Telegram"));
    }

    @Test
    void todayWeekAndReminderCommands() throws Exception {
        connect();
        bot.handle(text("/today"));
        String today = lastMessage();
        assertTrue(today.contains("<b>Heute: A</b> · offen"), today);
        assertTrue(today.contains("3.5 kg"), today);
        bot.handle(text("/week"));
        assertTrue(lastMessage().contains("0 von 3 Trainings erledigt"));
        bot.handle(text("/reminder 7"));
        assertEquals(7, links.byUser(user).orElseThrow().reminderHour());
        bot.handle(text("/reminder off"));
        assertNull(links.byUser(user).orElseThrow().reminderHour());
        bot.handle(text("/reminder 25"));
        assertTrue(lastMessage().contains("0 bis 23"));
        day(monday.plusDays(1));
        bot.handle(text("/today"));
        assertTrue(lastMessage().contains("Ruhetag"));
    }

    @Test
    void reminderOnTrainingDayOnlyOnce() throws Exception {
        connect();
        clearInvocations(api);
        reminders.remind(monday.atTime(LocalTime.of(17, 0)));
        verify(api, never()).send(anyLong(), anyString(), anyList());
        reminders.remind(monday.atTime(LocalTime.of(18, 0)));
        reminders.remind(monday.atTime(LocalTime.of(18, 0)));
        verify(api, times(1)).send(eq(CHAT), contains("Heute steht A mit 5 Übungen"), anyList());
        // Ruhetag: keine Nachricht
        clearInvocations(api);
        day(monday.plusDays(1));
        reminders.remind(monday.plusDays(1).atTime(LocalTime.of(18, 0)));
        verify(api, never()).send(anyLong(), anyString(), anyList());
    }

    @Test
    void photoEstimateIsSavedAfterConfirmation() throws Exception {
        connect();
        when(api.download("file-1")).thenReturn(new byte[] {1, 2, 3});
        var estimate = new NutritionClient.Estimate("Pasta", 640, 22, 90, 18, "medium");
        when(nutrition.estimate(anyString(), any(), eq("de"))).thenReturn(estimate);
        bot.handle(new TelegramUpdate(updateId++, CHAT, "private", "de", null, "file-1", null, null));

        var buttons = ArgumentCaptor.forClass(List.class);
        verify(api).send(eq(CHAT), contains("<b>640 kcal</b>"), buttons.capture());
        @SuppressWarnings("unchecked")
        var save = (TelegramApi.Button) ((List<Object>) buttons.getValue()).get(0);
        bot.handle(new TelegramUpdate(updateId++, CHAT, "private", "de", null, null, "cb-1", save.data()));
        verify(nutrition).save(anyString(), eq(estimate), eq("de"));
        assertEquals("✅ Ins Ernährungstagebuch eingetragen.", lastMessage());
        // zweiter Druck auf denselben Knopf speichert nicht doppelt
        bot.handle(new TelegramUpdate(updateId++, CHAT, "private", "de", null, null, "cb-2", save.data()));
        verify(nutrition, times(1)).save(anyString(), any(), anyString());
    }

    @Test
    void photoWithGramsAndPortionButtons() throws Exception {
        connect();
        when(api.download("file-3")).thenReturn(new byte[] {1});
        var estimate = new NutritionClient.Estimate("Reis", 400, 10, 80, 4, "high");
        when(nutrition.estimate(anyString(), any(), eq("de"), eq(250))).thenReturn(estimate);
        bot.handle(new TelegramUpdate(updateId++, CHAT, "private", "de", "250 g", "file-3", null, null));
        var buttons = ArgumentCaptor.forClass(List.class);
        verify(api).send(eq(CHAT), contains("<b>400 kcal</b>"), buttons.capture());
        @SuppressWarnings("unchecked")
        var list = (List<TelegramApi.Button>) buttons.getValue();
        var half = list.stream().filter(b -> b.text().equals("½")).findFirst().orElseThrow();
        bot.handle(new TelegramUpdate(updateId++, CHAT, "private", "de", null, null, "cb-h", half.data(), 77L));
        verify(api).edit(eq(CHAT), eq(77L), contains("<b>200 kcal</b>"), anyList());
        var save = list.get(0);
        bot.handle(new TelegramUpdate(updateId++, CHAT, "private", "de", null, null, "cb-s", save.data()));
        verify(nutrition).save(anyString(), eq(new NutritionClient.Estimate("Reis", 200, 5, 40, 2, "high")), eq("de"));
    }

    @Test
    void menuButtonsActLikeCommands() throws Exception {
        connect();
        verify(api, atLeastOnce()).sendMenu(eq(CHAT), anyString(), anyList());
        bot.handle(text("🗓 Woche"));
        assertTrue(lastMessage().contains("<b>Diese Woche</b>"), lastMessage());
        bot.handle(text("📷 Essen-Foto"));
        assertTrue(lastMessage().startsWith("Schick mir einfach ein Foto"), lastMessage());
    }

    @Test
    void gramsButtonReestimatesWithTypedAmount() throws Exception {
        connect();
        when(api.download("file-4")).thenReturn(new byte[] {1});
        var first = new NutritionClient.Estimate("Suppe", 300, 10, 30, 10, "medium");
        var second = new NutritionClient.Estimate("Suppe", 450, 15, 45, 15, "medium");
        when(nutrition.estimate(anyString(), any(), eq("de"))).thenReturn(first);
        when(nutrition.estimate(anyString(), any(), eq("de"), eq(400))).thenReturn(second);
        bot.handle(new TelegramUpdate(updateId++, CHAT, "private", "de", null, "file-4", null, null));
        var buttons = ArgumentCaptor.forClass(List.class);
        verify(api).send(eq(CHAT), contains("<b>300 kcal</b>"), buttons.capture());
        @SuppressWarnings("unchecked")
        var list = (List<TelegramApi.Button>) buttons.getValue();
        var grams = list.stream().filter(b -> b.text().contains("Gramm")).findFirst().orElseThrow();
        bot.handle(new TelegramUpdate(updateId++, CHAT, "private", "de", null, null, "cb-g", grams.data()));
        assertTrue(lastMessage().startsWith("Schreib die Menge"), lastMessage());
        bot.handle(text("viel"));
        assertTrue(lastMessage().startsWith("Bitte schick nur eine Zahl"), lastMessage());
        bot.handle(text("400"));
        verify(api).send(eq(CHAT), contains("<b>450 kcal</b>"), anyList());
    }

    @Test
    void todaySendsExerciseGifsWithCaption() throws Exception {
        connect();
        bot.handle(text("/today"));
        verify(api, atLeast(0)).sendAnimation(eq(CHAT), anyString(), contains("<b>"));
    }

    @Test
    void weeklyReportGoesToConnectedChats() throws Exception {
        connect();
        clearInvocations(api);
        reminders.weeklyReport();
        verify(api).send(eq(CHAT), contains("Deine Woche im Rückblick"), anyList());
    }

    @Test
    void photoErrorFromNutritionServiceIsShown() throws Exception {
        connect();
        when(api.download(anyString())).thenReturn(new byte[] {1});
        when(nutrition.estimate(anyString(), any(), anyString()))
                .thenThrow(new NutritionClient.NutritionException("Please allow the AI first."));
        bot.handle(new TelegramUpdate(updateId++, CHAT, "private", "de", null, "file-2", null, null));
        assertTrue(lastMessage().endsWith("Please allow the AI first."));
    }

    @Test
    void disconnectFromAppAndFromBot() throws Exception {
        connect();
        call(put("/account/telegram/reminder"), token, json.readTree("{\"hour\":30}")).andExpect(status().isBadRequest());
        call(put("/account/telegram/reminder"), token, json.readTree("{\"hour\":6}"))
                .andExpect(jsonPath("$.reminderHour").value(6));
        call(delete("/account/telegram"), token, null).andExpect(status().isOk());
        assertTrue(links.byUser(user).isEmpty());
        assertTrue(lastMessage().startsWith("Telegram ist von deinem BeBetter-Konto getrennt"));

        connect();
        bot.handle(text("/stop"));
        assertTrue(links.byUser(user).isEmpty());
    }

    @Test
    @SuppressWarnings("unchecked")
    void languageFromTelegramThenChosenInBotAppliesToAppAndReminders() throws Exception {
        connect();
        // Beim Verbinden: Sprache von Telegram (de) und die Sprachwahl als Tasten
        var buttons = ArgumentCaptor.forClass(List.class);
        verify(api).send(eq(CHAT), contains("Sprache: <b>Deutsch</b>"), buttons.capture());
        var choice = (List<TelegramApi.Button>) buttons.getValue();
        assertEquals(List.of("lang:en", "lang:de", "lang:ru", "lang:uk"), choice.stream().map(TelegramApi.Button::data).toList());
        assertEquals(List.of(0, 0, 1, 1), choice.stream().map(TelegramApi.Button::row).toList());
        assertEquals("✓ Deutsch", choice.get(1).text());
        call(get("/account"), token, null).andExpect(jsonPath("$.language").doesNotExist());

        // Wahl im Bot gilt im Konto, auch wenn Telegram weiter "de" meldet
        bot.handle(new TelegramUpdate(updateId++, CHAT, "private", "de", null, null, "cb-1", "lang:uk"));
        assertTrue(lastMessage().contains("українською"), lastMessage());
        verify(api, atLeastOnce()).sendMenu(eq(CHAT), contains("Меню"), anyList());
        call(get("/account"), token, null).andExpect(jsonPath("$.language").value("uk"));
        bot.handle(text("/week"));
        assertTrue(lastMessage().contains("із 3"), lastMessage());
        clearInvocations(api);
        reminders.weeklyReport();
        verify(api).send(eq(CHAT), argThat(m -> !m.contains("Deine Woche")), anyList());

        // Wahl in den Settings der App gilt sofort auch im Bot
        call(put("/account/settings"), token, java.util.Map.of("language", "en")).andExpect(status().isOk());
        bot.handle(text("/week"));
        assertTrue(lastMessage().contains("of 3"), lastMessage());
        assertEquals("en", links.byChat(CHAT).orElseThrow().language());
        bot.handle(text("/language"));
        assertTrue(lastMessage().contains("Language: <b>English</b>"), lastMessage());

        // unbekannte Wahl wird ignoriert
        bot.handle(new TelegramUpdate(updateId++, CHAT, "private", "de", null, null, "cb-2", "lang:fr"));
        call(get("/account"), token, null).andExpect(jsonPath("$.language").value("en"));
    }

    @Test
    void unknownTelegramLanguageFallsBackToEnglish() {
        bot.handle(new TelegramUpdate(updateId++, CHAT, "private", "pt-br", "/today", null, null, null));
        assertTrue(lastMessage().startsWith("Hi!"), lastMessage());
    }

    @Test
    void groupChatsAreIgnored() {
        bot.handle(new TelegramUpdate(updateId++, -100L, "group", "de", "/today", null, null, null));
        verify(api).send(eq(-100L), contains("privaten Chat"), anyList());
    }
}
