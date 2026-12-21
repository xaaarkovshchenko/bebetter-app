// Texte von Impressum, Datenschutzerklärung und Nutzungsbedingungen (Deutsch und Englisch).
// Rechtsverbindlich ist die deutsche Fassung; Englisch ist eine Übersetzung (auch für Russisch und Ukrainisch).
// Platzhalter [[…]] kommen aus operator.js. Vor dem Start von einer Anwältin/einem Anwalt prüfen lassen.
import { AUTHORITY, HOSTER, LOG_DAYS, OPERATOR as O } from './operator.js';

export const LEGAL_KINDS = ['imprint', 'privacy', 'terms'];

const address = [O.name, O.street, O.city, O.country];

const de = {
  imprint: {
    title: 'Impressum',
    sections: [
      { heading: 'Angaben gemäß § 5 DDG', lines: address },
      { heading: 'Kontakt', lines: [`E-Mail: ${O.email}`, `Telefon: ${O.phone}`] },
      { heading: 'Verantwortlich für den Inhalt nach § 18 Abs. 2 MStV', lines: address },
      {
        heading: 'Verbraucherstreitbeilegung',
        paragraphs: ['Wir sind nicht bereit und nicht verpflichtet, an Streitbeilegungsverfahren vor einer Verbraucherschlichtungsstelle teilzunehmen.'],
      },
      {
        heading: 'Bildnachweise',
        items: [
          'Übungsanimationen und Ausführungsanleitungen: ExerciseDB / AscendAPI (https://oss.exercisedb.dev), Quellenangabe im Fuß jeder Seite.',
          'Fotos von Gerichten: Openverse (https://openverse.org) unter Creative-Commons-Lizenzen und Pixabay; Urheber und Lizenz stehen direkt am jeweiligen Bild.',
          'Hintergrund- und Titelbilder der App: selbst mit KI erstellt.',
        ],
      },
    ],
  },

  privacy: {
    title: 'Datenschutzerklärung',
    sections: [
      {
        heading: '1. Verantwortlicher',
        lines: [...address, `E-Mail: ${O.email}`],
        paragraphs: ['Ein Datenschutzbeauftragter ist nicht benannt, weil dafür keine Pflicht besteht. Bei Fragen zum Datenschutz schreib an die oben genannte E-Mail-Adresse.'],
      },
      {
        heading: '2. Das Wichtigste in Kürze',
        items: [
          'BeBetter ist eine kostenlose Trainings- und Ernährungs-App. Wir verarbeiten deine Daten nur, um dir die App bereitzustellen.',
          'Viele Angaben in BeBetter sind Gesundheitsdaten (z. B. Gewicht, Körpermaße, Fortschrittsfotos, Training, Ernährung). Wir verarbeiten sie nur mit deiner ausdrücklichen Einwilligung.',
          'Es gibt keine Werbung, kein Tracking, keine Analyse-Dienste und keine Cookies zu Werbezwecken. Wir verkaufen keine Daten.',
          'Du kannst alle deine Daten jederzeit in den Einstellungen herunterladen und dein Konto mit allen Daten löschen.',
        ],
      },
      {
        heading: '3. Hosting und Zugriffsprotokolle',
        paragraphs: [
          `Die App läuft bei folgendem Anbieter: ${HOSTER}. Mit ihm besteht ein Vertrag zur Auftragsverarbeitung (Art. 28 DSGVO).`,
          `Beim Aufruf der App verarbeitet der Server technisch notwendig deine IP-Adresse, Datum und Uhrzeit, die aufgerufene Adresse, den Browsertyp und die übertragene Datenmenge. Das dient dem sicheren Betrieb und der Abwehr von Angriffen (z. B. Begrenzung von Anmeldeversuchen). Rechtsgrundlage ist unser berechtigtes Interesse an einem sicheren Betrieb (Art. 6 Abs. 1 lit. f DSGVO). Protokolle werden nach spätestens ${LOG_DAYS} Tagen gelöscht. Zähler für fehlgeschlagene Anmeldungen liegen nur im Arbeitsspeicher und verfallen nach höchstens einer Stunde.`,
        ],
      },
      {
        heading: '4. Konto',
        paragraphs: [
          'Für ein Konto speichern wir Name, E-Mail-Adresse, das Passwort nur als sicheren Hash (BCrypt, nie im Klartext), Rolle, Registrierungsdatum, Sprache, Design und deinen Avatar. Rechtsgrundlage ist die Erfüllung des Nutzungsvertrags (Art. 6 Abs. 1 lit. b DSGVO).',
          'Bei der Registrierung speichern wir außerdem, wann du welcher Fassung der Nutzungsbedingungen und der Einwilligung zugestimmt hast. Das ist unsere Nachweispflicht (Art. 7 Abs. 1 und Art. 6 Abs. 1 lit. c DSGVO).',
          'Administratoren sehen zur Verwaltung nur Name, E-Mail-Adresse, Rolle und Registrierungsdatum, nicht deine Körperdaten, Fotos oder Trainingsergebnisse.',
          'Optional kannst du den Telegram-Bot verknüpfen. Dann verarbeiten wir deine Telegram-Chat-ID und die Nachrichten und Fotos, die du dem Bot schickst, zur Erinnerung, Übersicht und zum Eintragen von Mahlzeiten (Rechtsgrundlage: Art. 6 Abs. 1 lit. a DSGVO). Telegram selbst verarbeitet diese Nachrichten nach den Bedingungen des Anbieters Telegram. Du kannst die Verknüpfung jederzeit in den Einstellungen lösen.',
        ],
      },
      {
        heading: '5. Gesundheits- und Körperdaten',
        paragraphs: [
          'Für deinen Trainings- und Ernährungsplan verarbeiten wir: Alter, Geschlecht, Größe, Gewicht, Zielgewicht, Gewichtsverlauf, Fortschrittsfotos, Ziel, Fitnesslevel, Trainingstage, Ausstattung, Trainingsergebnisse (Gewichte, Wiederholungen, Sätze), Lieblingsübungen sowie in der Ernährung deine Angaben zu Allergien, Abneigungen und Mahlzeiten (Ernährungstagebuch).',
          'Rechtsgrundlage ist deine ausdrückliche Einwilligung (Art. 9 Abs. 2 lit. a und Art. 6 Abs. 1 lit. a DSGVO), die du bei der Registrierung gibst. Ohne sie kann BeBetter keinen Plan erstellen.',
          'Fortschrittsfotos und dein Gewichtsverlauf sind nur für dich sichtbar. Einzelne Fotos und Gewichtseinträge kannst du jederzeit löschen.',
          'Du kannst die Einwilligung jederzeit mit Wirkung für die Zukunft widerrufen, indem du dein Konto löschst (Einstellungen → Konto löschen) oder uns schreibst. Die Rechtmäßigkeit der bis dahin erfolgten Verarbeitung bleibt unberührt.',
          'Dein Plan wird automatisch nach festen Regeln erstellt (z. B. Steigerung der Gewichte). Das ist keine automatisierte Entscheidung mit rechtlicher Wirkung im Sinne von Art. 22 DSGVO; du kannst jede Vorgabe ändern.',
        ],
      },
      {
        heading: '6. KI-Funktionen in der Ernährung',
        paragraphs: [
          'Die Kalorienschätzung aus Fotos und die Mahlzeitenideen nutzen künstliche Intelligenz. Diese Funktionen sind freiwillig und erst nach einer eigenen Einwilligung auf der Ernährungsseite aktiv (Art. 9 Abs. 2 lit. a und Art. 6 Abs. 1 lit. a DSGVO). Du kannst sie in den Einstellungen jederzeit widerrufen.',
          'Dafür senden wir dein Essensfoto bzw. deine Angaben (Alter, Geschlecht, Größe, Gewicht, Ziel, Trainingstage, Allergien, Abneigungen, Antworten aus dem Ernährungsassistenten) an folgende Anbieter. Name und E-Mail-Adresse werden nicht übermittelt.',
        ],
        items: [
          'Google Gemini API, Google LLC bzw. Google Ireland Limited, über ein kostenpflichtiges Google-Cloud-Projekt. Bei der kostenpflichtigen Nutzung verwendet Google die Daten nicht zum Training seiner Modelle; es gelten die Datenverarbeitungsbedingungen von Google (https://ai.google.dev/gemini-api/terms).',
          'Groq, Inc. (USA), nur als Ersatz, wenn Gemini nicht erreichbar ist, auf Grundlage eines Vertrags zur Auftragsverarbeitung.',
        ],
        after: [
          'Die Anbieter sitzen ganz oder teilweise in den USA. Die Übermittlung stützt sich auf den Angemessenheitsbeschluss der EU-Kommission zum EU-US Data Privacy Framework, soweit der Anbieter zertifiziert ist, sonst auf EU-Standardvertragsklauseln (Art. 45, 46 DSGVO). Zusätzlich beruht sie auf deiner ausdrücklichen Einwilligung (Art. 49 Abs. 1 lit. a DSGVO).',
          'BeBetter speichert deine Essensfotos nicht. Nur eine kleine Vorschau eines Fotos, das du ins Tagebuch übernimmst, wird gespeichert und mit dem Eintrag gelöscht. KI-Ergebnisse sind Schätzungen und können falsch sein.',
          'Ausführungsanleitungen zu Übungen werden ebenfalls mit Gemini übersetzt; dabei werden keine personenbezogenen Daten gesendet.',
        ],
      },
      {
        heading: '7. Bilder von Drittanbietern',
        paragraphs: [
          'Übungsanimationen kommen von ExerciseDB / AscendAPI. Dein Browser lädt sie direkt vom Server dieses Anbieters; dabei erhält der Anbieter technisch bedingt deine IP-Adresse und Browserangaben. Rechtsgrundlage ist unser berechtigtes Interesse an einer anschaulichen Übungsdarstellung (Art. 6 Abs. 1 lit. f DSGVO).',
          'Fotos von Gerichten lädt unser Server einmalig von Openverse und liefert sie selbst aus. Dabei wird nur der Name des Gerichts übermittelt, keine Daten über dich.',
        ],
      },
      {
        heading: '8. Speicher im Browser',
        paragraphs: [
          'BeBetter setzt keine Cookies. Im Speicher deines Browsers (Local Storage und Session Storage) legen wir nur ab, was für die App technisch nötig ist: deine Anmeldung (nur bis zum Schließen des Tabs), Sprache, Design, die Eingabeart für Sätze und einen Entwurf des Onboardings. Das ist ohne Einwilligung erlaubt, weil es für den von dir gewünschten Dienst unbedingt erforderlich ist (§ 25 Abs. 2 Nr. 2 TDDDG).',
        ],
      },
      {
        heading: '9. Wie lange wir Daten speichern',
        paragraphs: [
          'Wir speichern deine Daten, solange dein Konto besteht. Löschst du dein Konto, werden Konto-, Trainings-, Körper- und Ernährungsdaten sofort gelöscht. Was du vorher einzeln löschst (z. B. ein Foto), ist sofort weg. Zugriffsprotokolle siehe Punkt 3. Sicherungskopien beim Hoster werden spätestens nach [[Anzahl]] Tagen überschrieben.',
        ],
      },
      {
        heading: '10. Deine Rechte',
        items: [
          'Auskunft (Art. 15 DSGVO) und Datenübertragbarkeit (Art. 20 DSGVO): Einstellungen → Daten herunterladen liefert alle deine Daten als Datei.',
          'Berichtigung (Art. 16 DSGVO): Die meisten Angaben kannst du selbst im Profil ändern.',
          'Löschung (Art. 17 DSGVO): Einstellungen → Konto löschen.',
          'Einschränkung der Verarbeitung (Art. 18 DSGVO) und Widerspruch gegen Verarbeitungen auf Grundlage berechtigter Interessen (Art. 21 DSGVO).',
          'Widerruf erteilter Einwilligungen jederzeit mit Wirkung für die Zukunft (Art. 7 Abs. 3 DSGVO).',
          `Beschwerde bei einer Datenschutz-Aufsichtsbehörde (Art. 77 DSGVO), zum Beispiel: ${AUTHORITY}.`,
        ],
      },
      {
        heading: '11. Mindestalter',
        paragraphs: ['BeBetter richtet sich an Personen ab 16 Jahren. Jüngere dürfen die App nicht nutzen.'],
      },
      {
        heading: '12. Sicherheit',
        paragraphs: ['Die Verbindung ist verschlüsselt (HTTPS). Passwörter werden nur als Hash gespeichert, Anmeldeversuche sind begrenzt, und jeder Nutzer kann nur seine eigenen Daten abrufen.'],
      },
      {
        heading: '13. Änderungen',
        paragraphs: ['Wir passen diese Erklärung an, wenn sich die App oder die Rechtslage ändert. Bei wesentlichen Änderungen fragen wir deine Einwilligung erneut ab.'],
      },
    ],
  },

  terms: {
    title: 'Nutzungsbedingungen',
    sections: [
      {
        heading: '1. Geltungsbereich',
        paragraphs: [`Diese Bedingungen gelten für die Nutzung der App BeBetter, betrieben von ${O.name}, ${O.street}, ${O.city} (siehe Impressum).`],
      },
      {
        heading: '2. Leistung',
        paragraphs: [
          'BeBetter ist kostenlos. Die App erstellt Trainingspläne, speichert Trainingsergebnisse, Körperdaten und Fortschrittsfotos und bietet Ernährungsfunktionen, teils mit künstlicher Intelligenz.',
          'Es besteht kein Anspruch auf eine bestimmte Verfügbarkeit oder auf bestimmte Funktionen. Wir können Funktionen ändern, einschränken (z. B. Tageslimits für KI) oder einstellen.',
        ],
      },
      {
        heading: '3. Konto',
        items: [
          'Für die Nutzung brauchst du ein Konto. Du musst mindestens 16 Jahre alt sein.',
          'Deine Angaben müssen wahr sein. Halte dein Passwort geheim; pro Person ist ein Konto erlaubt.',
          'Du kannst dein Konto jederzeit in den Einstellungen löschen.',
        ],
      },
      {
        heading: '4. Kein medizinischer Rat',
        paragraphs: [
          'BeBetter ersetzt keine ärztliche, physiotherapeutische oder ernährungswissenschaftliche Beratung. Trainingspläne, Kalorienziele und Mahlzeitenideen sind allgemeine Vorschläge und berücksichtigen deine persönliche Gesundheit nicht.',
          'Sprich vor dem Training oder einer Ernährungsumstellung mit einer Ärztin oder einem Arzt, besonders bei Vorerkrankungen, Verletzungen, Schwangerschaft, Essstörungen oder Medikamenteneinnahme. Hör bei Schmerzen, Schwindel oder Unwohlsein sofort auf.',
          'Kalorien- und Nährwertschätzungen der KI sind Schätzungen und können deutlich danebenliegen. Prüfe sie, bevor du dich darauf verlässt.',
        ],
      },
      {
        heading: '5. Deine Pflichten',
        items: [
          'Lade nur Fotos hoch, an denen du die Rechte hast. Auf Fortschrittsfotos dürfen keine anderen Personen ohne deren Einverständnis zu sehen sein.',
          'Keine rechtswidrigen, beleidigenden oder anstößigen Inhalte.',
          'Keine Angriffe auf die App, kein automatisiertes Abrufen und kein Umgehen von Limits.',
        ],
      },
      {
        heading: '6. Deine Inhalte',
        paragraphs: ['Deine Fotos und Angaben bleiben deine. Du erlaubst uns nur, sie zu speichern und zu verarbeiten, soweit das für die App nötig ist. Diese Erlaubnis endet mit dem Löschen der Inhalte oder deines Kontos.'],
      },
      {
        heading: '7. Haftung',
        paragraphs: [
          'Wir haften unbeschränkt bei Vorsatz und grober Fahrlässigkeit, bei Verletzung von Leben, Körper oder Gesundheit sowie nach dem Produkthaftungsgesetz.',
          'Bei leichter Fahrlässigkeit haften wir nur für die Verletzung wesentlicher Vertragspflichten und begrenzt auf den typischen, vorhersehbaren Schaden. Im Übrigen ist die Haftung bei leichter Fahrlässigkeit ausgeschlossen, da die App unentgeltlich ist.',
        ],
      },
      {
        heading: '8. Sperrung und Kündigung',
        paragraphs: ['Du kannst den Vertrag jederzeit durch Löschen deines Kontos beenden. Wir können Konten bei Verstößen gegen diese Bedingungen sperren oder löschen und den Dienst mit angemessener Frist einstellen.'],
      },
      {
        heading: '9. Änderungen',
        paragraphs: ['Wir können diese Bedingungen ändern, wenn sich die App oder die Rechtslage ändert. Über wesentliche Änderungen informieren wir dich in der App; nutzt du die App danach weiter, gelten die neuen Bedingungen. Du kannst stattdessen dein Konto löschen.'],
      },
      {
        heading: '10. Recht',
        paragraphs: ['Es gilt deutsches Recht. Zwingende Verbraucherschutzvorschriften des Landes, in dem du lebst, bleiben unberührt.'],
      },
    ],
  },
};

const en = {
  imprint: {
    title: 'Legal notice',
    sections: [
      { heading: 'Information according to § 5 DDG (German Digital Services Act)', lines: address },
      { heading: 'Contact', lines: [`Email: ${O.email}`, `Phone: ${O.phone}`] },
      { heading: 'Responsible for the content according to § 18 (2) MStV', lines: address },
      {
        heading: 'Consumer dispute resolution',
        paragraphs: ['We are neither willing nor obliged to take part in dispute resolution proceedings before a consumer arbitration board.'],
      },
      {
        heading: 'Image credits',
        items: [
          'Exercise animations and instructions: ExerciseDB / AscendAPI (https://oss.exercisedb.dev), credited at the bottom of every page.',
          'Food photos: Openverse (https://openverse.org) under Creative Commons licences and Pixabay; author and licence are shown next to each image.',
          'Background and title images of the app: created by us with AI.',
        ],
      },
    ],
  },

  privacy: {
    title: 'Privacy policy',
    sections: [
      {
        heading: '1. Controller',
        lines: [...address, `Email: ${O.email}`],
        paragraphs: ['No data protection officer has been appointed because there is no obligation to do so. For privacy questions, write to the email address above.'],
      },
      {
        heading: '2. Summary',
        items: [
          'BeBetter is a free training and nutrition app. We process your data only to provide the app to you.',
          'Much of what you enter is health data (e.g. weight, body measurements, progress photos, training, nutrition). We process it only with your explicit consent.',
          'There are no ads, no tracking, no analytics services and no advertising cookies. We do not sell data.',
          'You can download all your data and delete your account with all data at any time in the settings.',
        ],
      },
      {
        heading: '3. Hosting and access logs',
        paragraphs: [
          `The app is hosted by: ${HOSTER}. A data processing agreement is in place (Art. 28 GDPR).`,
          `When you open the app, the server necessarily processes your IP address, date and time, the requested address, browser type and amount of data transferred. This keeps the service secure and protects against attacks (e.g. limiting login attempts). The legal basis is our legitimate interest in secure operation (Art. 6(1)(f) GDPR). Logs are deleted after ${LOG_DAYS} days at the latest. Counters for failed logins are kept in memory only and expire after one hour at most.`,
        ],
      },
      {
        heading: '4. Account',
        paragraphs: [
          'For your account we store your name, email address, your password only as a secure hash (BCrypt, never in plain text), role, registration date, language, design and avatar. The legal basis is the performance of the user agreement (Art. 6(1)(b) GDPR).',
          'At registration we also store when you agreed to which version of the terms of use and the consent. This is our duty to keep proof (Art. 7(1) and Art. 6(1)(c) GDPR).',
          'Administrators only see name, email address, role and registration date, not your body data, photos or training results.',
          'Optionally you can link the BeBetter Telegram bot. We then process your Telegram chat ID and the messages and photos you send to the bot, for reminders, overviews and logging meals (legal basis: Art. 6(1)(a) GDPR). Telegram itself processes these messages under its own terms. You can end the link at any time in the settings.',
        ],
      },
      {
        heading: '5. Health and body data',
        paragraphs: [
          'For your training and nutrition plan we process: age, gender, height, weight, goal weight, weight history, progress photos, goal, fitness level, training days, equipment, training results (weights, reps, sets), favourite exercises and, in nutrition, your allergies, dislikes and meals (food diary).',
          'The legal basis is your explicit consent (Art. 9(2)(a) and Art. 6(1)(a) GDPR), given at registration. Without it BeBetter cannot create a plan.',
          'Progress photos and your weight history are visible only to you. You can delete single photos and weight entries at any time.',
          'You can withdraw your consent at any time with effect for the future by deleting your account (Settings → Delete account) or by writing to us. This does not affect the lawfulness of processing before the withdrawal.',
          'Your plan is created automatically by fixed rules (e.g. increasing weights). This is not an automated decision with legal effect within the meaning of Art. 22 GDPR; you can change every target.',
        ],
      },
      {
        heading: '6. AI features in nutrition',
        paragraphs: [
          'Calorie estimates from photos and meal ideas use artificial intelligence. These features are optional and only work after a separate consent on the nutrition page (Art. 9(2)(a) and Art. 6(1)(a) GDPR). You can withdraw it at any time in the settings.',
          'For this we send your food photo or your details (age, gender, height, weight, goal, training days, allergies, dislikes, answers in the nutrition assistant) to the following providers. Your name and email address are not sent.',
        ],
        items: [
          'Google Gemini API, Google LLC or Google Ireland Limited, via a paid Google Cloud project. With paid use, Google does not use the data to train its models; Google\'s data processing terms apply (https://ai.google.dev/gemini-api/terms).',
          'Groq, Inc. (USA), only as a fallback when Gemini is unavailable, under a data processing agreement.',
        ],
        after: [
          'The providers are wholly or partly based in the USA. The transfer is based on the EU Commission\'s adequacy decision for the EU-US Data Privacy Framework where the provider is certified, otherwise on EU standard contractual clauses (Art. 45, 46 GDPR), and additionally on your explicit consent (Art. 49(1)(a) GDPR).',
          'BeBetter does not store your food photos. Only a small preview of a photo you add to the diary is stored and deleted together with the entry. AI results are estimates and may be wrong.',
          'Exercise instructions are also translated with Gemini; no personal data is sent for that.',
        ],
      },
      {
        heading: '7. Images from third parties',
        paragraphs: [
          'Exercise animations come from ExerciseDB / AscendAPI. Your browser loads them directly from this provider\'s server, which technically receives your IP address and browser details. The legal basis is our legitimate interest in showing exercises clearly (Art. 6(1)(f) GDPR).',
          'Food photos are loaded once by our server from Openverse and served by us. Only the name of the dish is sent, no data about you.',
        ],
      },
      {
        heading: '8. Browser storage',
        paragraphs: [
          'BeBetter does not set cookies. In your browser storage (local storage and session storage) we keep only what the app technically needs: your login (only until you close the tab), language, design, the input mode for sets and a draft of the onboarding. This is allowed without consent because it is strictly necessary for the service you requested (§ 25(2) no. 2 TDDDG).',
        ],
      },
      {
        heading: '9. How long we keep data',
        paragraphs: [
          'We keep your data as long as your account exists. When you delete your account, account, training, body and nutrition data are deleted immediately. Anything you delete individually (e.g. a photo) is gone immediately. For access logs see section 3. Backups at the hosting provider are overwritten after [[number]] days at the latest.',
        ],
      },
      {
        heading: '10. Your rights',
        items: [
          'Access (Art. 15 GDPR) and data portability (Art. 20 GDPR): Settings → Download data gives you all your data as a file.',
          'Rectification (Art. 16 GDPR): you can change most details yourself in your profile.',
          'Erasure (Art. 17 GDPR): Settings → Delete account.',
          'Restriction of processing (Art. 18 GDPR) and objection to processing based on legitimate interests (Art. 21 GDPR).',
          'Withdrawal of any consent at any time with effect for the future (Art. 7(3) GDPR).',
          `Complaint to a data protection supervisory authority (Art. 77 GDPR), for example: ${AUTHORITY}.`,
        ],
      },
      {
        heading: '11. Minimum age',
        paragraphs: ['BeBetter is for people aged 16 and over. Younger people may not use the app.'],
      },
      {
        heading: '12. Security',
        paragraphs: ['The connection is encrypted (HTTPS). Passwords are stored only as a hash, login attempts are limited, and every user can only access their own data.'],
      },
      {
        heading: '13. Changes',
        paragraphs: ['We update this policy when the app or the law changes. For material changes we will ask for your consent again.'],
      },
    ],
  },

  terms: {
    title: 'Terms of use',
    sections: [
      {
        heading: '1. Scope',
        paragraphs: [`These terms apply to the use of the BeBetter app, operated by ${O.name}, ${O.street}, ${O.city} (see legal notice).`],
      },
      {
        heading: '2. Service',
        paragraphs: [
          'BeBetter is free of charge. The app creates training plans, stores training results, body data and progress photos and offers nutrition features, partly using artificial intelligence.',
          'There is no right to a particular availability or to particular features. We may change, limit (e.g. daily AI limits) or discontinue features.',
        ],
      },
      {
        heading: '3. Account',
        items: [
          'You need an account to use the app. You must be at least 16 years old.',
          'Your details must be true. Keep your password secret; one account per person.',
          'You can delete your account at any time in the settings.',
        ],
      },
      {
        heading: '4. No medical advice',
        paragraphs: [
          'BeBetter does not replace advice from a doctor, physiotherapist or nutritionist. Training plans, calorie targets and meal ideas are general suggestions and do not take your personal health into account.',
          'Talk to a doctor before training or changing your diet, especially with pre-existing conditions, injuries, pregnancy, eating disorders or medication. Stop immediately if you feel pain, dizziness or discomfort.',
          'Calorie and nutrient estimates by the AI are estimates and may be far off. Check them before relying on them.',
        ],
      },
      {
        heading: '5. Your obligations',
        items: [
          'Only upload photos you have the rights to. Progress photos must not show other people without their consent.',
          'No unlawful, offensive or indecent content.',
          'No attacks on the app, no automated access and no bypassing of limits.',
        ],
      },
      {
        heading: '6. Your content',
        paragraphs: ['Your photos and details remain yours. You only allow us to store and process them as far as the app needs it. This permission ends when you delete the content or your account.'],
      },
      {
        heading: '7. Liability',
        paragraphs: [
          'We are liable without limitation for intent and gross negligence, for injury to life, body or health and under the German Product Liability Act.',
          'For slight negligence we are only liable for breaches of essential contractual obligations, limited to the typical, foreseeable damage. Otherwise, liability for slight negligence is excluded because the app is free of charge.',
        ],
      },
      {
        heading: '8. Suspension and termination',
        paragraphs: ['You can end the agreement at any time by deleting your account. We may suspend or delete accounts that break these terms and may discontinue the service with reasonable notice.'],
      },
      {
        heading: '9. Changes',
        paragraphs: ['We may change these terms when the app or the law changes. We will inform you about material changes in the app; if you continue to use the app afterwards, the new terms apply. Alternatively, you can delete your account.'],
      },
      {
        heading: '10. Law',
        paragraphs: ['German law applies. Mandatory consumer protection rules of the country where you live remain unaffected.'],
      },
    ],
  },
};

/** Text einer Rechtsseite: Deutsch für de, sonst die englische Übersetzung. */
export function legalDocument(kind, language) {
  const docs = language === 'de' ? de : en;
  return docs[kind] ?? null;
}
