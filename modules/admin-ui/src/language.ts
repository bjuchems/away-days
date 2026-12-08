import { DOCUMENT, computed, effect, inject, Injectable, signal } from '@angular/core';

type Language = 'de' | 'en';

const german = {
  admin: 'Verwaltung',
  account: 'Mein Konto',
  signOut: 'Abmelden',
  profile: 'Profil',
  username: 'Benutzername',
  email: 'E-Mail-Adresse',
  firstName: 'Vorname',
  lastName: 'Nachname',
  jobTitle: 'Berufsbezeichnung',
  notes: 'Notizen',
  access: 'Zugriff',
  tenant: 'Mandant',
  administrator: 'Systemadministrator',
  save: 'Speichern',
  changePassword: 'Passwort ändern',
  status: {
    opening: 'Ihr Konto wird geöffnet …',
    signInFailed: 'Die Anmeldung ist derzeit nicht möglich. Laden Sie die Seite neu und versuchen Sie es erneut.',
    loading: 'Ihr Konto wird geladen …',
    loadFailed: 'Ihr Konto konnte nicht geladen werden. Laden Sie die Seite neu und versuchen Sie es erneut.',
    saving: 'Änderungen werden gespeichert …',
    saved: 'Änderungen gespeichert.',
    savedWithoutAccess: 'Änderungen gespeichert. Um fortzufahren, benötigen Sie Administratorrechte.',
    forbidden: 'Sie benötigen Administratorrechte.',
    saveFailed: 'Speichern fehlgeschlagen. Prüfen Sie den Benutzernamen, die E-Mail-Adresse, die Rolle und den Mandanten. Versuchen Sie es dann erneut.',
  },
};

const english: typeof german = {
  admin: 'Admin',
  account: 'My account',
  signOut: 'Sign out',
  profile: 'Profile',
  username: 'Username',
  email: 'Email',
  firstName: 'First name',
  lastName: 'Last name',
  jobTitle: 'Job title',
  notes: 'Notes',
  access: 'Access',
  tenant: 'Tenant',
  administrator: 'System administrator',
  save: 'Save',
  changePassword: 'Change password',
  status: {
    opening: 'Opening your account…',
    signInFailed: 'Sign-in is unavailable. Reload the page to try again.',
    loading: 'Loading account…',
    loadFailed: 'Could not load your account. Reload to try again.',
    saving: 'Saving…',
    saved: 'Changes saved.',
    savedWithoutAccess: 'Changes saved. Administrator access is required to continue.',
    forbidden: 'Administrator access is required.',
    saveFailed: 'Could not save. Check the username, email, role and tenant, then try again.',
  },
};

export type AccountStatus = keyof typeof german.status;
const preferenceKey = 'away-days.admin.language';

function supportedLanguage(tag: unknown): Language | undefined {
  const language = typeof tag === 'string' ? tag.split('-')[0].toLowerCase() : undefined;
  return language === 'de' || language === 'en' ? language : undefined;
}

function savedLanguage(): Language | undefined {
  try {
    return supportedLanguage(localStorage.getItem(preferenceKey));
  } catch {
    return undefined;
  }
}

function browserLanguage(): Language {
  for (const tag of navigator.languages?.length ? navigator.languages : [navigator.language]) {
    const language = supportedLanguage(tag);
    if (language) return language;
  }
  return 'de';
}

@Injectable({ providedIn: 'root' })
export class LanguageService {
  private readonly document = inject(DOCUMENT);
  private readonly preference = signal(savedLanguage());
  private readonly detected = signal(browserLanguage());
  readonly current = computed(() => this.preference() ?? this.detected());
  readonly text = computed(() => this.current() === 'de' ? german : english);
  readonly alternative = computed(() => this.current() === 'de'
    ? { code: 'en', name: 'English' } as const
    : { code: 'de', name: 'Deutsch' } as const);

  constructor() {
    effect(() => {
      this.document.documentElement.lang = this.current();
      this.document.title = this.text().account + ' · Away Days';
    });
  }

  useLoginLanguage(tag: unknown, completedPasswordChange: boolean): void {
    const language = supportedLanguage(tag);
    if (!language) return;
    this.detected.set(language);
    if (completedPasswordChange && this.preference()) this.remember(language);
  }

  switchLanguage(): void {
    this.remember(this.alternative().code);
  }

  private remember(language: Language): void {
    this.preference.set(language);
    try {
      localStorage.setItem(preferenceKey, language);
    } catch {
      return;
    }
  }
}
