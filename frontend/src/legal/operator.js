// Angaben des Betreibers für Impressum, Datenschutzerklärung und Nutzungsbedingungen.
// Alles in [[doppelten eckigen Klammern]] ist ein Platzhalter: vor dem Start ausfüllen.
// Platzhalter erscheinen auf den Seiten gelb markiert, damit keiner übersehen wird.
// Eine Adresse muss „ladungsfähig“ sein (kein Postfach). Wer die Privatadresse nicht zeigen will,
// kann eine Impressums- bzw. Geschäftsadresse mit Zustellservice nutzen.
export const OPERATOR = {
  name: '[[Vor- und Nachname]]',
  street: '[[Straße und Hausnummer]]',
  city: '[[PLZ und Ort]]',
  country: 'Deutschland',
  email: '[[E-Mail-Adresse]]',
  // Zweiter schneller Kontaktweg neben der E-Mail (Telefon oder Kontaktformular), § 5 Abs. 1 Nr. 2 DDG
  phone: '[[Telefonnummer]]',
};

// Hoster mit Sitz und Serverstandort (mit dem Hoster einen Auftragsverarbeitungsvertrag abschließen)
export const HOSTER = '[[Name und Anschrift des Hosters, Serverstandort in der EU]]';

// Zuständige Datenschutz-Aufsichtsbehörde (Bundesland des Betreibers)
export const AUTHORITY = '[[Datenschutz-Aufsichtsbehörde deines Bundeslandes, z. B. Landesbeauftragter für den Datenschutz und die Informationsfreiheit Baden-Württemberg, https://www.baden-wuerttemberg.datenschutz.de]]';

// Wie lange der Hoster bzw. Server Zugriffsprotokolle (IP-Adressen) aufbewahrt
export const LOG_DAYS = '[[14]]';

// Fassung der Texte. Bei wesentlichen Änderungen erhöhen, ebenso LegalConsents.VERSION im Backend.
export const LEGAL_VERSION = 1;
export const LEGAL_DATE = '2026-12-15';

/** true, wenn ein Text noch einen [[Platzhalter]] enthält. */
export function hasPlaceholder(text) {
  return /\[\[[^\]]+\]\]/.test(String(text));
}
